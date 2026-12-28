package `in`.campusone.app.ui.screens

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import `in`.campusone.app.R
import `in`.campusone.app.ui.components.C1TextField
import java.time.Instant
import java.time.ZoneOffset

@Composable
internal fun ExamTimeField(date: String, value: String, onChange: (String) -> Unit) {
    val invalid = value.isNotBlank() && examDay(date, 0L) != null && examStartMillis(date, value) == null
    C1TextField(
        value = value,
        onValueChange = onChange,
        label = stringResource(R.string.study_field_time_slot),
        isError = invalid,
        supportingText = if (invalid) stringResource(R.string.river_exam_clock) else null
    )
}

/** Calendar values are midnight UTC, independent of the student's device time zone. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ExamDateField(value: String, onChange: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val day = remember(value) { examDay(value, 0L) }
    val invalid = value.isNotBlank() && day == null
    C1TextField(
        value = value,
        onValueChange = onChange,
        label = stringResource(R.string.river_exam_date),
        isError = invalid,
        supportingText = if (invalid) stringResource(R.string.river_exam_invalid) else null,
        trailingIcon = { Icon(Icons.Filled.CalendarMonth, stringResource(R.string.day_calendar)) },
        onTrailingIconClick = { open = true }
    )
    if (!open) return
    val picker = rememberDatePickerState(initialSelectedDateMillis = day?.takeIf { it.year in 1900..2100 }
        ?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli())
    DatePickerDialog(
        onDismissRequest = { open = false },
        confirmButton = {
            TextButton(enabled = picker.selectedDateMillis != null, onClick = {
                picker.selectedDateMillis?.let { millis ->
                    onChange(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toString())
                }
                open = false
            }) { Text(stringResource(R.string.home_slot_done)) }
        },
        dismissButton = {
            TextButton(onClick = { open = false }) { Text(stringResource(R.string.action_cancel)) }
        }
    ) {
        DatePicker(state = picker, modifier = Modifier.verticalScroll(rememberScrollState()))
    }
}
