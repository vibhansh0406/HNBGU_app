package `in`.campusone.app.data.attendance

import java.time.LocalDate
import java.util.Base64

/**
 * Lossless 2-bit-per-session attendance bitmap codec matching PostgreSQL's
 * `public.attendance_bitmaps` BYTEA layout (32..256 bytes = 128..1,024 sessions
 * per student × subject × semester).
 *
 * State encoding (identical in Kotlin and SQL):
 *   00 (0) = UNMARKED / nonexistent session
 *   01 (1) = ABSENT
 *   10 (2) = PRESENT
 *   11 (3) = CANCELLED
 */
object BinaryAttendanceCodec {
    const val DEFAULT_BYTE_LENGTH = 32
    const val MAX_BYTE_LENGTH = 256
    const val MAX_SLOTS = MAX_BYTE_LENGTH * 4 // 1,024 two-bit sessions per row
    const val DEFAULT_BASE_EPOCH_DAY = 20454L // 2026-01-01

    const val STATE_UNMARKED = 0
    const val STATE_ABSENT = 1
    const val STATE_PRESENT = 2
    const val STATE_CANCELLED = 3

    data class Counts(val present: Int, val absent: Int, val cancelled: Int) {
        val total: Int get() = present + absent
        val percentage: Double get() = if (total == 0) 0.0 else (present * 100.0) / total
    }

    data class DecodedSession(
        val slotIdx: Int,
        val dateEpochDay: Long,
        val dateIso: String,
        val slotId: String,
        val status: String,
        val note: String
    )

    fun emptyBitmap(byteLength: Int = DEFAULT_BYTE_LENGTH): ByteArray = ByteArray(byteLength)

    /** Ensures the bitmap is large enough to hold [slotIdx] (grows in 32-byte chunks up to 256 bytes). */
    fun ensureCapacity(bitmap: ByteArray, slotIdx: Int): ByteArray {
        require(slotIdx in 0 until MAX_SLOTS) { "slotIdx out of range: $slotIdx" }
        val byteIdx = slotIdx ushr 2
        if (byteIdx < bitmap.size) return bitmap
        val neededBytes = (((byteIdx / DEFAULT_BYTE_LENGTH) + 1) * DEFAULT_BYTE_LENGTH)
            .coerceAtMost(MAX_BYTE_LENGTH)
        return bitmap.copyOf(neededBytes)
    }

    fun getState(bitmap: ByteArray, slotIdx: Int): Int {
        require(slotIdx in 0 until bitmap.size * 4) { "slotIdx out of range: $slotIdx" }
        val byteIdx = slotIdx ushr 2
        val shift = (slotIdx and 3) shl 1
        return (bitmap[byteIdx].toInt() ushr shift) and 0b11
    }

    fun setState(bitmap: ByteArray, slotIdx: Int, newState: Int): ByteArray {
        require(slotIdx in 0 until MAX_SLOTS) { "slotIdx out of range: $slotIdx" }
        require(newState in STATE_UNMARKED..STATE_CANCELLED) { "invalid state: $newState" }
        val copy = ensureCapacity(bitmap, slotIdx).let { if (it === bitmap) bitmap.copyOf() else it }
        val byteIdx = slotIdx ushr 2
        val shift = (slotIdx and 3) shl 1
        val mask = (0b11 shl shift).inv() and 0xFF
        val current = copy[byteIdx].toInt() and 0xFF
        copy[byteIdx] = ((current and mask) or ((newState and 0b11) shl shift)).toByte()
        return copy
    }

    fun countStates(bitmap: ByteArray): Counts {
        var present = 0
        var absent = 0
        var cancelled = 0
        val totalSlots = bitmap.size * 4
        for (slot in 0 until totalSlots) {
            when (getState(bitmap, slot)) {
                STATE_PRESENT -> present++
                STATE_ABSENT -> absent++
                STATE_CANCELLED -> cancelled++
            }
        }
        return Counts(present = present, absent = absent, cancelled = cancelled)
    }

    /**
     * Reconstructs exact per-session attendance entries (dates, multiple classes/day,
     * status, and notes) from a compact server bitmap row.
     */
    fun decodeSessions(
        bitmap: ByteArray,
        baseEpochDay: Long,
        slotDayOffsets: List<Int>,
        slotKeys: List<String>,
        notesBySlot: Map<Int, String> = emptyMap()
    ): List<DecodedSession> {
        val count = minOf(slotDayOffsets.size, slotKeys.size, bitmap.size * 4)
        val sessions = ArrayList<DecodedSession>(count)
        for (idx in 0 until count) {
            val status = decodeStatus(getState(bitmap, idx)) ?: continue
            val epochDay = baseEpochDay + slotDayOffsets[idx].toLong()
            val dateIso = LocalDate.ofEpochDay(epochDay).toString()
            sessions.add(
                DecodedSession(
                    slotIdx = idx,
                    dateEpochDay = epochDay,
                    dateIso = dateIso,
                    slotId = slotKeys[idx].ifBlank { "default" },
                    status = status,
                    note = notesBySlot[idx].orEmpty()
                )
            )
        }
        return sessions
    }

    fun toBase64(bitmap: ByteArray): String = Base64.getEncoder().encodeToString(bitmap)

    fun fromBase64(encoded: String): ByteArray {
        val raw = Base64.getDecoder().decode(encoded.replace("\n", "").trim())
        require(raw.size in DEFAULT_BYTE_LENGTH..MAX_BYTE_LENGTH) {
            "Unexpected bitmap byte length: ${raw.size}"
        }
        return raw
    }

    fun encodeStatus(status: String): Int = when (status.trim().uppercase()) {
        "PRESENT" -> STATE_PRESENT
        "ABSENT" -> STATE_ABSENT
        "CANCELLED", "CANCELED" -> STATE_CANCELLED
        else -> STATE_UNMARKED
    }

    fun decodeStatus(state: Int): String? = when (state) {
        STATE_PRESENT -> "PRESENT"
        STATE_ABSENT -> "ABSENT"
        STATE_CANCELLED -> "CANCELLED"
        else -> null
    }
}
