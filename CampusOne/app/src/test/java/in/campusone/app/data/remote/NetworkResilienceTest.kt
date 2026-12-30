package `in`.campusone.app.data.remote

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class NetworkResilienceTest {

    @Test
    fun `in-flight coalescer deduplicates concurrent identical requests`() = runBlocking {
        val coalescer = InFlightCoalescer<String, String>()
        val invocations = AtomicInteger(0)

        val results = (1..8).map {
            async {
                coalescer.coalesce("public_calendar") {
                    invocations.incrementAndGet()
                    delay(40)
                    "calendar_v1"
                }
            }
        }.awaitAll()

        assertEquals(1, invocations.get())
        assertTrue(results.all { it == "calendar_v1" })
    }

    @Test
    fun `circuit breaker opens after threshold and recovers after cooldown`() {
        var now = 1_000L
        val breaker = CircuitBreaker(failureThreshold = 3, openDurationMs = 60_000L, clockMs = { now })

        assertTrue(breaker.allowRequest())
        breaker.recordFailure()
        breaker.recordFailure()
        assertTrue(breaker.allowRequest())

        breaker.recordFailure()
        assertTrue(breaker.isOpen())
        assertFalse(breaker.allowRequest())

        now += 60_001L
        assertTrue(breaker.allowRequest())
        breaker.recordSuccess()
        assertFalse(breaker.isOpen())
    }
}
