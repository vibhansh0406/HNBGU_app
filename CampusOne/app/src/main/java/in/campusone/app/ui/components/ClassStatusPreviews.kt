package `in`.campusone.app.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import `in`.campusone.app.domain.model.ClassStatus
import `in`.campusone.app.domain.model.ClassStatusKind
import `in`.campusone.app.domain.model.ClassStatusPublishOutcome
import `in`.campusone.app.domain.model.TimetableSlot
import `in`.campusone.app.ui.screens.TimetableSlotCard
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.theme.CampusOneTheme

private val previewSlot = TimetableSlot(
    id = "slot-1",
    subjectId = "sub-1",
    subjectName = "Operating Systems",
    subjectCode = "CS301",
    teacherName = "Dr. Test",
    roomNumber = "101",
    dayOfWeek = 4,
    startTime = "09:00",
    endTime = "10:00"
)

private fun previewStatus(kind: ClassStatusKind) = ClassStatus(
    id = "status-${kind.name}",
    sectionKey = "hnbgu_bsc_cs_sem3_secA",
    slotId = "slot-1",
    dateIso = "2026-12-24",
    kind = kind,
    newRoom = if (kind == ClassStatusKind.ROOM_CHANGED) "Lab 2" else null,
    newStartTime = if (kind == ClassStatusKind.DELAYED) "10:30" else null,
    createdBy = "preview-publisher",
    createdByName = "A. Rawat",
    createdAtMillis = 1L
)

@Composable
private fun ClassStatusRowsPreviewBody() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(C1Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(C1Spacing.md)
    ) {
        ClassStatusKind.entries.forEach { kind ->
            TimetableSlotCard(
                slot = previewSlot,
                evaluated = null,
                status = previewStatus(kind)
            )
        }
    }
}

@Composable
private fun ClassStatusSheetPreviewBody() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(top = C1Spacing.lg)
    ) {
        ClassStatusSheetContent(
            status = previewStatus(ClassStatusKind.DELAYED),
            onSelect = { _, _, _, _ -> ClassStatusPublishOutcome.PUBLISHED },
            onDismiss = {}
        )
    }
}

@Preview(name = "Class statuses light", showBackground = true, widthDp = 360)
@Composable
private fun ClassStatusRowsLightPreview() {
    CampusOneTheme { ClassStatusRowsPreviewBody() }
}

@Preview(
    name = "Class statuses dark",
    showBackground = true,
    widthDp = 360,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun ClassStatusRowsDarkPreview() {
    CampusOneTheme(dark = true) { ClassStatusRowsPreviewBody() }
}

@Preview(name = "Class status sheet light", showBackground = true, widthDp = 360)
@Composable
private fun ClassStatusSheetLightPreview() {
    CampusOneTheme { ClassStatusSheetPreviewBody() }
}

@Preview(
    name = "Class status sheet dark",
    showBackground = true,
    widthDp = 360,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun ClassStatusSheetDarkPreview() {
    CampusOneTheme(dark = true) { ClassStatusSheetPreviewBody() }
}
