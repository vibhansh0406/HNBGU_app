package `in`.campusone.app.ui.screens.admin

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import `in`.campusone.app.R
import `in`.campusone.app.data.remote.DeliveryDashboard
import `in`.campusone.app.ui.components.C1ErrorState
import `in`.campusone.app.ui.components.C1SkeletonRows
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.viewmodel.AdminViewModel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private fun actionLabel(action: String) = when (action) {
    "PAUSE" -> R.string.delivery_pause
    "RESUME" -> R.string.delivery_resume
    "STOP_DRAFTS" -> R.string.delivery_stop
    "START_DRAFTS" -> R.string.delivery_start
    "RETRY" -> R.string.delivery_retry
    "REQUEST_DRAFT" -> R.string.delivery_request
    "DISMISS_DRAFT" -> R.string.delivery_dismiss
    "RETRY_DRAFT" -> R.string.delivery_regenerate
    "REVIEWED" -> R.string.delivery_reviewed
    "REJECTED" -> R.string.delivery_reject
    else -> R.string.delivery_title
}

private data class PendingAction(val name: String, val id: String? = null, val target: String = "")

@Composable
internal fun OwnerDeliveryControls(viewModel: AdminViewModel) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    var data by remember { mutableStateOf<DeliveryDashboard?>(null) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var actionFailed by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<PendingAction?>(null) }
    var selected by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    var url by rememberSaveable { mutableStateOf("") }
    var topic by rememberSaveable { mutableStateOf("") }
    var form by rememberSaveable { mutableStateOf(false) }
    var feedback by remember { mutableIntStateOf(0) }
    val uri = LocalUriHandler.current
    LaunchedEffect(expanded, refresh) {
        if (expanded) {
            loading = true
            failed = false
            try {
                data = viewModel.deliveryDashboard()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failed = true
                data = null
            } finally {
                loading = false
            }
        }
    }

    StaffRecord {
        Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
            TextButton(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(if (expanded) R.string.delivery_hide else R.string.delivery_title),
                    style = MaterialTheme.typography.titleMedium)
            }
            if (expanded) {
                if (loading || busy) C1SkeletonRows(rows = 2)
                if (failed) C1ErrorState(title = stringResource(R.string.delivery_error),
                    message = stringResource(R.string.owner_retry),
                    retryLabel = stringResource(R.string.home_retry), onRetry = { refresh++ })
                if (actionFailed) Text(stringResource(R.string.delivery_error),
                    color = MaterialTheme.colorScheme.error)
                data?.let { current ->
                    val enabled = !busy && !loading
                    Text(stringResource(R.string.delivery_summary, current.pending, current.failed,
                        current.accepted, current.inboxOnly), style = MaterialTheme.typography.bodyLarge)
                    Text(stringResource(R.string.delivery_note), style = MaterialTheme.typography.bodySmall)
                    val push = if (current.paused) "RESUME" else "PAUSE"
                    OutlinedButton(enabled = enabled, onClick = { confirm = PendingAction(push) }) {
                        Text(stringResource(actionLabel(push)))
                    }
                    current.failures.forEach { item ->
                        Text(item.title.ifBlank { item.id }, style = MaterialTheme.typography.titleSmall)
                        TextButton(enabled = enabled, onClick = {
                            confirm = PendingAction("RETRY", item.id, item.title)
                        }) { Text(stringResource(R.string.delivery_attempts, item.attempts)) }
                    }
                    HorizontalDivider()
                    Text(stringResource(R.string.delivery_drafts, current.waiting),
                        style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.delivery_disclaimer), style = MaterialTheme.typography.bodySmall)
                    val generation = if (current.draftsPaused) "START_DRAFTS" else "STOP_DRAFTS"
                    OutlinedButton(enabled = enabled, onClick = { confirm = PendingAction(generation) }) {
                        Text(stringResource(actionLabel(generation)))
                    }
                    TextButton(enabled = enabled, onClick = { form = !form; feedback = 0 }) {
                        Text(stringResource(if (form) R.string.action_cancel else R.string.delivery_import))
                    }
                    if (feedback != 0) Text(stringResource(feedback))
                    if (form) {
                        Text(stringResource(R.string.delivery_help), style = MaterialTheme.typography.bodySmall)
                        OutlinedTextField(value = url, onValueChange = { url = it.trim().take(1500) },
                            singleLine = true, modifier = Modifier.fillMaxWidth(),
                            label = { Text(stringResource(R.string.delivery_url)) })
                        OutlinedTextField(value = topic, onValueChange = { topic = it.take(160) },
                            singleLine = true, modifier = Modifier.fillMaxWidth(),
                            label = { Text(stringResource(R.string.delivery_topic)) })
                        Button(enabled = enabled && topic.trim().length >= 5 && url.isNotBlank(),
                            onClick = { confirm = PendingAction("REQUEST_DRAFT", url, topic.trim()) }) {
                            Text(stringResource(R.string.delivery_request))
                        }
                    }
                    if (current.drafts.isEmpty()) Text(stringResource(R.string.delivery_empty))
                    current.drafts.forEach { draft ->
                        TextButton(onClick = { selected = if (selected == draft.id) null else draft.id }) {
                            Text(draft.subject)
                        }
                        if (selected == draft.id) {
                            if (!draft.manual) Text(stringResource(R.string.delivery_scope, draft.scope))
                            if (draft.failed) Text(stringResource(R.string.delivery_failed_draft),
                                color = MaterialTheme.colorScheme.error)
                            if (draft.model.isNotBlank()) Text(listOf(draft.provider, draft.model).joinToString(" / "),
                                style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = {
                                actionFailed = runCatching { uri.openUri(draft.source) }.isFailure
                            }) { Text(stringResource(R.string.delivery_source)) }
                            if (!draft.failed) SelectionContainer { Text(draft.body) }
                            val actions = if (draft.failed) listOf("RETRY_DRAFT", "DISMISS_DRAFT") else listOf("REVIEWED", "REJECTED")
                            actions.forEach { name ->
                                OutlinedButton(enabled = enabled, onClick = {
                                    confirm = PendingAction(name, draft.id, draft.subject)
                                }) { Text(stringResource(actionLabel(name))) }
                            }
                        }
                    }
                    if (current.history.isNotEmpty()) {
                        HorizontalDivider()
                        Text(stringResource(R.string.delivery_history), style = MaterialTheme.typography.titleSmall)
                        current.history.forEach { (name, date) ->
                            val time = runCatching {
                                Instant.parse(date).atZone(ZoneId.of("Asia/Kolkata"))
                                    .format(DateTimeFormatter.ofPattern("d MMM, HH:mm"))
                            }.getOrDefault(date)
                            Text(listOf(time, stringResource(actionLabel(name))).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    TextButton(enabled = enabled, onClick = { actionFailed = false; refresh++ }) {
                        Text(stringResource(R.string.owner_refresh))
                    }
                }
            }
        }
    }
    confirm?.let { action ->
        AlertDialog(onDismissRequest = { confirm = null },
            title = { Text(stringResource(actionLabel(action.name))) },
            text = {
                Column {
                    if (action.target.isNotBlank()) Text(action.target)
                    Text(stringResource(when (action.name) {
                        "REQUEST_DRAFT" -> R.string.delivery_help
                        "REVIEWED", "REJECTED" -> R.string.delivery_disclaimer
                        "RETRY" -> R.string.delivery_retry_warning
                        else -> R.string.delivery_warning
                    }))
                }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text(stringResource(R.string.action_cancel)) } },
            confirmButton = {
                Button(onClick = {
                    confirm = null
                    busy = true
                    actionFailed = false
                    scope.launch {
                        try {
                            feedback = 0
                            if (action.name == "REQUEST_DRAFT") {
                                val added = viewModel.requestStudyDraft(requireNotNull(action.id), action.target)
                                feedback = if (added) R.string.delivery_queued else R.string.delivery_duplicate
                                if (added) {
                                    url = ""
                                    topic = ""
                                    form = false
                                }
                            } else actionFailed = !viewModel.deliveryAction(action.name, action.id)
                            refresh++
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            if (action.name == "REQUEST_DRAFT") feedback = R.string.delivery_invalid
                            else actionFailed = true
                        } finally {
                            busy = false
                        }
                    }
                }) { Text(stringResource(actionLabel(action.name))) }
            })
    }
}
