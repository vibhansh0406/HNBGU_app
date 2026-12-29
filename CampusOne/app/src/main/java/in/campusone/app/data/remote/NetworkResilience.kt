package `in`.campusone.app.data.remote

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.min
import kotlin.random.Random

/**
 * Deduplicates concurrent identical in-flight network requests (request coalescing).
 * If two screens or workers request the same key simultaneously, only one network
 * roundtrip executes and both callers await the same result.
 */
class InFlightCoalescer<K : Any, V> {
    private val mutex = Mutex()
    private val active = HashMap<K, CompletableDeferred<Result<V>>>()

    suspend fun coalesce(key: K, block: suspend () -> V): V {
        val (deferred, isOwner) = mutex.withLock {
            val existing = active[key]
            if (existing != null) {
                existing to false
            } else {
                val created = CompletableDeferred<Result<V>>()
                active[key] = created
                created to true
            }
        }
        if (!isOwner) {
            return deferred.await().getOrThrow()
        }
        val outcome = try {
            Result.success(block())
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            mutex.withLock { active.remove(key) }
        }
        deferred.complete(outcome)
        return outcome.getOrThrow()
    }

    suspend fun clear() {
        mutex.withLock { active.clear() }
    }
}

/**
 * Lightweight lock-free circuit breaker for edge caches and optional RPCs.
 * Opens after [failureThreshold] consecutive failures for [openDurationMs],
 * allowing immediate fallback to origin without waiting on repeated timeouts.
 */
class CircuitBreaker(
    private val failureThreshold: Int = 3,
    private val openDurationMs: Long = 60_000L,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val consecutiveFailures = AtomicInteger(0)
    private val openUntilMs = AtomicLong(0L)

    fun allowRequest(): Boolean {
        val until = openUntilMs.get()
        if (until == 0L) return true
        return clockMs() >= until
    }

    fun recordSuccess() {
        consecutiveFailures.set(0)
        openUntilMs.set(0L)
    }

    fun recordFailure() {
        val count = consecutiveFailures.incrementAndGet()
        if (count >= failureThreshold) {
            openUntilMs.set(clockMs() + openDurationMs)
        }
    }

    fun reset() {
        consecutiveFailures.set(0)
        openUntilMs.set(0L)
    }

    fun isOpen(): Boolean = !allowRequest()
}

/**
 * Bounded concurrency + jittered exponential backoff utility for background sync.
 */
class BoundedNetworkExecutor(maxConcurrent: Int = 6) {
    private val semaphore = Semaphore(maxConcurrent)

    suspend fun <T> runBounded(block: suspend () -> T): T =
        semaphore.withPermit { block() }

    suspend fun <T> withRetry(
        maxAttempts: Int = 3,
        baseDelayMs: Long = 350L,
        maxDelayMs: Long = 8_000L,
        shouldRetry: (Throwable) -> Boolean = { it is Exception && isRetryableSyncError(it) },
        block: suspend () -> T
    ): T {
        var lastError: Throwable? = null
        for (attempt in 0 until maxAttempts) {
            try {
                return runBounded(block)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (t: Throwable) {
                lastError = t
                if (attempt == maxAttempts - 1 || !shouldRetry(t)) throw t
                val exp = min(maxDelayMs, baseDelayMs shl attempt)
                val jitter = Random.nextLong(0L, (exp / 2L).coerceAtLeast(1L))
                delay(exp + jitter)
            }
        }
        throw lastError ?: IllegalStateException("Retry loop exited without result")
    }
}
