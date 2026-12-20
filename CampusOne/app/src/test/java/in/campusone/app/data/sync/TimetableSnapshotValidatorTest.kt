package `in`.campusone.app.data.sync

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TimetableSnapshotValidatorTest {
    private val row = mapOf<String, Any>(
        "id" to "slot-1", "subject_name" to "Geology", "day_of_week" to 1,
        "start_time" to "09:00", "end_time" to "10:00"
    )

    @Test fun validPublishedClassDoesNotRequireOptionalRoom() {
        assertTrue(TimetableSnapshotValidator.isValid(row))
    }

    @Test fun missingRequiredFieldsNeverInventClass() {
        for (key in row.keys) assertFalse(TimetableSnapshotValidator.isValid(row - key))
    }

    @Test fun invalidDayTimeAndRangeAreRejected() {
        assertFalse(TimetableSnapshotValidator.isValid(row + ("day_of_week" to 8)))
        assertFalse(TimetableSnapshotValidator.isValid(row + ("day_of_week" to 1.5)))
        assertFalse(TimetableSnapshotValidator.isValid(row + ("start_time" to "25:00")))
        assertFalse(TimetableSnapshotValidator.isValid(row + ("end_time" to "08:00")))
    }
}
