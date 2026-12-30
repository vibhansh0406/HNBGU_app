package `in`.campusone.app.util

import org.junit.Assert.*
import org.junit.Test

class TimetableCsvParserTest {
    @Test fun multipleSubjectsUseServerFields() {
        val result = TimetableCsvParser.parse(TimetableCsvParser.template())
        assertTrue(result.errors.isEmpty())
        assertEquals(3, result.rows.size)
        assertEquals(1, result.rows.first().toRemoteMap()["day"])
        assertEquals("CS Block - Room 104", result.rows.first().toRemoteMap()["room"])
    }
    @Test fun headerOnlyAndDuplicateTimeAreRejected() {
        val header = "subject_code,subject_name,room,day,start,end"
        assertTrue(TimetableCsvParser.parse(header).errors.isNotEmpty())
        assertTrue(TimetableCsvParser.parse(header + "\nA,Alpha,R,1,09:00,10:00\nB,Beta,R,1,09:00,10:00").errors.isNotEmpty())
    }
}
