package `in`.campusone.app.ui.screens

import `in`.campusone.app.domain.model.AttachmentType
import `in`.campusone.app.domain.model.ClassStatus
import `in`.campusone.app.domain.model.ClassStatusKind
import `in`.campusone.app.domain.model.TimetableSlot
import `in`.campusone.app.domain.usecase.EvaluatedSlot
import `in`.campusone.app.domain.usecase.SlotLiveState
import `in`.campusone.app.ui.navigation.MoreSubScreen
import `in`.campusone.app.ui.theme.C1WindowSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DaybookLayoutTest {
    @Test fun examRangeUsesTheCampusStartEvenOnAnotherDeviceTimezone() {
        fun utc(iso: String) = java.time.Instant.parse(iso).toEpochMilli()
        val date = "2027-01-02"
        assertEquals(utc("2027-01-02T04:30:00Z"), examStartMillis(date, "10:00 AM – 01:00 PM"))
        assertEquals(utc("2027-01-02T09:00:00Z"), examStartMillis(date, "14:30-16:30"))
        assertEquals(utc("2027-01-02T06:30:00Z"), examStartMillis(date, "12 pm"))
        assertEquals(utc("2027-01-01T18:30:00Z"), examStartMillis(date, "12:00 am"))
        assertEquals(utc("2027-01-01T18:30:00Z"), examStartMillis(date, ""))
        assertEquals(null, examStartMillis(date, "24:10"))
        assertEquals(null, examStartMillis(date, "09:70"))
        assertEquals(null, examStartMillis("2027-02-29", "09:40"))
    }

    @Test fun examDayUsesTheEnteredDateBeforeLegacyTimestamps() {
        val beforeMidnightUtc = java.time.Instant.parse("2026-12-30T19:00:00Z").toEpochMilli()
        assertEquals(java.time.LocalDate.of(2026, 12, 31), examDay("", beforeMidnightUtc))
        assertEquals(java.time.LocalDate.of(2027, 1, 4), examDay(" 2027-01-04 ", beforeMidnightUtc))
        assertEquals(null, examDay("unknown", 0L))
    }

    @Test fun sectionSwitchRevealsOnlyTheMissingEdge() {
        assertEquals(30, sectionScrollTarget(60, 160, 200, 140, 30, false))
        assertEquals(0, sectionScrollTarget(0, 60, 200, 140, 30, false))
        assertEquals(140, sectionScrollTarget(240, 340, 200, 140, 30, false))
        assertEquals(90, sectionScrollTarget(100, 290, 200, 140, 30, false))
    }

    @Test fun sectionSwitchSupportsMirroredAndOversizedLabels() {
        assertEquals(140, sectionScrollTarget(0, 100, 200, 140, 0, true))
        assertEquals(0, sectionScrollTarget(280, 340, 200, 140, 120, true))
        assertEquals(40, sectionScrollTarget(40, 260, 200, 140, 10, false))
        assertEquals(0, sectionScrollTarget(40, 90, 200, Int.MAX_VALUE, 0, true))
    }

    @Test fun timetableUsesRemainingWidthAndFontScale() {
        assertEquals(1, scheduleColumns(288f, 1f))
        assertEquals(2, scheduleColumns(328f, 1f))
        assertEquals(1, scheduleColumns(328f, 1.3f))
        assertEquals(2, scheduleColumns(624f, 1.3f))
        assertEquals(3, scheduleColumns(840f, 1.3f))
        assertEquals(2, scheduleColumns(840f, 2f))
    }

    @Test fun noticePanesNeedEnoughSpaceForBothTheIndexAndReader() {
        assertFalse(showNoticePanes(C1WindowSize.MEDIUM, 752f, 1f))
        assertFalse(showNoticePanes(C1WindowSize.LARGE, 735f, 1f))
        assertTrue(showNoticePanes(C1WindowSize.LARGE, 736f, 1.3f))
        assertFalse(showNoticePanes(C1WindowSize.EXPANDED, 1120f, 1.5f))
        assertTrue(showNoticePanes(C1WindowSize.EXPANDED, 1120f, 1f))
    }

    @Test fun restoredStaffPagesDoNotFlashForStudentsOrWhileOwnerIsLoading() {
        for (page in MoreSubScreen.entries.filter { it.isAdminSection || it.isSuperAdminSection }) {
            assertFalse(page.canDrawPortal(identityLoaded = true, owner = false, staff = false))
            assertFalse(page.canDrawPortal(identityLoaded = false, owner = true, staff = false))
            assertTrue(page.canDrawPortal(identityLoaded = true, owner = true, staff = false))
            assertEquals(page.isAdminSection, page.canDrawPortal(identityLoaded = true, owner = false, staff = true))
        }
    }

    @Test fun reviewLinksRedirectAndPublicPagesDoNotWaitForStaffIdentity() {
        assertFalse(MoreSubScreen.ACADEMIC_REVIEW_TASKS.canDrawPortal(true, true, true))
        assertTrue(MoreSubScreen.NOTES_PYQ.canDrawPortal(false, false, false))
        assertTrue(MoreSubScreen.NOTIFICATIONS.canDrawPortal(false, false, false))
    }

    @Test fun homePairsOnlyWhenBothColumnsAreReadable() {
        assertFalse(showHomeColumns(C1WindowSize.COMPACT, 700f, 1f))
        assertFalse(showHomeColumns(C1WindowSize.MEDIUM, 623f, 1f))
        assertTrue(showHomeColumns(C1WindowSize.MEDIUM, 624f, 1.3f))
        assertFalse(showHomeColumns(C1WindowSize.EXPANDED, 1120f, 1.5f))
    }

    @Test fun feedAndReaderSharePdfDetection() {
        assertTrue(isNoticePdf("notices/exam.PDF?token=sample#page=2", AttachmentType.LINK))
        assertTrue(isNoticePdf("notices/document", AttachmentType.PDF))
        assertFalse(isNoticePdf(" ", AttachmentType.PDF))
        assertFalse(isNoticePdf("image.jpg?redirect=notice.pdf", AttachmentType.IMAGE))
        assertFalse(isNoticePdf("https://example.invalid/#notice.pdf", AttachmentType.LINK))
    }

    @Test fun stripDoesNotMarkChangedTimesAsCompleted() {
        val slot = TimetableSlot("a", "geology", "Petrology", "G1", "", "12", 1, "09:00", "10:00")
        val first = EvaluatedSlot(slot, SlotLiveState.COMPLETED)
        val second = EvaluatedSlot(slot.copy(id = "b", startTime = "11:00", endTime = "12:00"), SlotLiveState.UP_NEXT)
        val rows = listOf(first, second)
        fun strip(kind: ClassStatusKind, id: String = "a") = dayStripSchedule(rows, mapOf(
            id to ClassStatus(slotId = id, dateIso = "2026-12-28", kind = kind, createdAtMillis = 0L)
        ))
        assertEquals(listOf(second), strip(ClassStatusKind.CANCELLED))
        assertTrue(strip(ClassStatusKind.DELAYED).isEmpty())
        assertEquals(rows, strip(ClassStatusKind.ROOM_CHANGED))
        assertEquals(rows, strip(ClassStatusKind.DELAYED, "other"))
    }
}
