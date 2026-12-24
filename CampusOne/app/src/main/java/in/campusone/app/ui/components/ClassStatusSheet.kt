package `in`.campusone.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import `in`.campusone.app.R
import `in`.campusone.app.domain.model.ClassStatus
import `in`.campusone.app.domain.model.ClassStatusKind
import `in`.campusone.app.domain.model.ClassStatusPublishOutcome
import `in`.campusone.app.domain.usecase.TimetableEngine
import `in`.campusone.app.ui.theme.C1Spacing
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Status chips for one class instance. Shared by timetable rows, the home
 * next-class card and the CR sheet so every surface uses the same words and
 * tones: cancelled = danger, room change = success, delayed = warning.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClassStatusChips(
    status: ClassStatus,
    modifier: Modifier = Modifier,
    fallbackRoom: String = "",
    fallbackTime: String = "",
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(C1Spacing.xs),
        verticalArrangement = Arrangement.spacedBy(C1Spacing.xs),
    ) {
        when (status.kind) {
            ClassStatusKind.CANCELLED -> C1StatusChip(
                text = stringResource(R.string.class_status_cancelled),
                tone = C1Tone.DANGER,
            )
            ClassStatusKind.ROOM_CHANGED -> C1StatusChip(
                text = stringResource(
                    R.string.class_status_room_changed,
                    status.newRoom?.takeIf { it.isNotBlank() } ?: fallbackRoom.ifBlank { "—" },
                ),
                tone = C1Tone.SUCCESS,
            )
            ClassStatusKind.DELAYED -> C1StatusChip(
                text = stringResource(
                    R.string.class_status_delayed,
                    status.newStartTime?.takeIf { it.isNotBlank() } ?: fallbackTime.ifBlank { "—" },
                ),
                tone = C1Tone.WARNING,
            )
        }
        if (status.pendingSync) {
            C1StatusChip(
                text = stringResource(R.string.class_status_pending_sync),
                tone = C1Tone.NEUTRAL,
            )
        }
    }
}

/**
 * CR action sheet for one class instance on today's campus date. Three
 * options, an optional new room or start time depending on the option, and an
 * optional note capped at 200 characters.
 *
 * [onSelect] publishes the choice and returns whether it reached the server,
 * was queued locally for later sync, or failed without being queued.
 * [changedByLabel] is the display name for the current publisher when it is
 * the signed-in user; otherwise the generic class-representative label is
 * used so a raw auth id is never shown.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClassStatusSheet(
    status: ClassStatus?,
    onSelect: suspend (ClassStatusKind, String?, String?, String?) -> ClassStatusPublishOutcome,
    onDismiss: () -> Unit,
    changedByLabel: String? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var publishing by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = { if (!publishing) onDismiss() },
        sheetState = sheetState,
    ) {
        ClassStatusSheetContent(
            status = status,
            onSelect = onSelect,
            onDismiss = onDismiss,
            changedByLabel = changedByLabel,
            onPublishingChange = { publishing = it },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ClassStatusSheetContent(
    status: ClassStatus?,
    onSelect: suspend (ClassStatusKind, String?, String?, String?) -> ClassStatusPublishOutcome,
    onDismiss: () -> Unit,
    changedByLabel: String? = null,
    onPublishingChange: (Boolean) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    var kind by remember { mutableStateOf<ClassStatusKind?>(null) }
    var newRoom by remember { mutableStateOf("") }
    var newStartTime by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var publishing by remember { mutableStateOf(false) }
    var outcome by remember { mutableStateOf<ClassStatusPublishOutcome?>(null) }

    val normalizedTime = normalizeStatusTime(newStartTime)
    val timeInvalid = kind == ClassStatusKind.DELAYED && newStartTime.isNotBlank() && normalizedTime == null
    val justQueued = outcome == ClassStatusPublishOutcome.QUEUED
    val showPendingHint = justQueued || status?.pendingSync == true
    val canConfirm = !publishing && !justQueued && when (kind) {
        ClassStatusKind.CANCELLED -> true
        ClassStatusKind.ROOM_CHANGED -> newRoom.isNotBlank()
        ClassStatusKind.DELAYED -> normalizedTime != null
        null -> false
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = C1Spacing.lg)
            .padding(bottom = C1Spacing.lg)
            .navigationBarsPadding()
            .imePadding(),
        verticalArrangement = Arrangement.spacedBy(C1Spacing.md),
    ) {
        Text(
            text = stringResource(R.string.class_status_pick_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
        )

        if (status != null) {
            Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                ClassStatusChips(status = status)
                val existingNote = status.note.orEmpty()
                if (existingNote.isNotBlank()) {
                    Text(
                        text = existingNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (status.createdBy.isNotBlank()) {
                    Text(
                        text = stringResource(
                            R.string.class_status_changed_by,
                            changedByLabel ?: stringResource(R.string.class_status_changed_by_cr),
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (showPendingHint) {
            C1Banner(
                text = stringResource(R.string.class_status_pending_sync),
                tone = C1Tone.WARNING,
            )
        }
        if (outcome == ClassStatusPublishOutcome.FAILED) {
            C1Banner(
                text = stringResource(R.string.class_status_publish_failed),
                tone = C1Tone.DANGER,
            )
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(C1Spacing.xs),
        ) {
            ClassStatusKind.entries.forEach { option ->
                C1FilterChip(
                    label = statusOptionLabel(option),
                    selected = kind == option,
                    onClick = {
                        kind = option
                        outcome = null
                    },
                )
            }
        }

        if (kind == ClassStatusKind.ROOM_CHANGED) {
            C1TextField(
                value = newRoom,
                onValueChange = {
                    newRoom = it
                    outcome = null
                },
                label = stringResource(R.string.class_status_new_room_label),
                supportingText = if (newRoom.isBlank()) {
                    stringResource(R.string.class_status_room_required)
                } else null,
            )
        }

        if (kind == ClassStatusKind.DELAYED) {
            C1TextField(
                value = newStartTime,
                onValueChange = {
                    newStartTime = it
                    outcome = null
                },
                label = stringResource(R.string.class_status_new_time_label),
                isError = timeInvalid,
                supportingText = if (timeInvalid) {
                    stringResource(R.string.class_status_invalid_time)
                } else null,
            )
        }

        C1TextField(
            value = note,
            onValueChange = { value ->
                if (value.length <= CLASS_STATUS_NOTE_MAX) {
                    note = value
                    outcome = null
                }
            },
            label = stringResource(R.string.class_status_note_label),
            singleLine = false,
            supportingText = stringResource(R.string.class_status_note_count, note.length),
        )

        C1Button(
            text = stringResource(R.string.class_status_confirm),
            onClick = {
                val selected = kind
                if (selected != null && canConfirm) {
                    publishing = true
                    onPublishingChange(true)
                    scope.launch {
                        val result = try {
                            onSelect(
                                selected,
                                if (selected == ClassStatusKind.ROOM_CHANGED) newRoom.trim() else null,
                                if (selected == ClassStatusKind.DELAYED) normalizedTime else null,
                                note.trim().takeIf { it.isNotEmpty() },
                            )
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            ClassStatusPublishOutcome.FAILED
                        }
                        publishing = false
                        onPublishingChange(false)
                        outcome = result
                        if (result == ClassStatusPublishOutcome.PUBLISHED) onDismiss()
                    }
                }
            },
            intent = if (kind == ClassStatusKind.CANCELLED) C1ButtonIntent.DANGER else C1ButtonIntent.PRIMARY,
            enabled = canConfirm,
            loading = publishing,
            fullWidth = true,
        )

        if (justQueued) {
            C1Button(
                text = stringResource(R.string.class_status_close),
                onClick = onDismiss,
                intent = C1ButtonIntent.GHOST,
                fullWidth = true,
            )
        }
    }
}

private const val CLASS_STATUS_NOTE_MAX = 200

@Composable
private fun statusOptionLabel(kind: ClassStatusKind): String = stringResource(
    when (kind) {
        ClassStatusKind.CANCELLED -> R.string.class_status_cancelled
        ClassStatusKind.ROOM_CHANGED -> R.string.class_status_room_changed_option
        ClassStatusKind.DELAYED -> R.string.class_status_delayed_option
    }
)

private fun normalizeStatusTime(raw: String): String? {
    val parsed = TimetableEngine.parseTimeOrNull(raw) ?: return null
    return String.format(Locale.US, "%02d:%02d", parsed.hour, parsed.minute)
}
