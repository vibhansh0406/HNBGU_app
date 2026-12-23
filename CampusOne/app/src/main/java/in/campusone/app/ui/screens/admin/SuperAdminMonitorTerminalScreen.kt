package `in`.campusone.app.ui.screens.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import `in`.campusone.app.R
import `in`.campusone.app.ui.viewmodel.AdminViewModel
import `in`.campusone.app.ui.components.CampusVideoPlayer
import `in`.campusone.app.ui.components.campusVideoEmbedUrl
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SuperAdminMonitorTerminalScreen(
    state: AdminViewModel.AdminUiState,
    viewModel: AdminViewModel,
    onBack: () -> Unit
) {
    var selectedRunId by rememberSaveable { mutableStateOf("") }
    var itemFilter by rememberSaveable { mutableStateOf("ALL") }
    var reviewExpanded by rememberSaveable { mutableStateOf(false) }

    val selectedId = selectedRunId.ifBlank { state.monitorSelectedRunId }
    val selectedRun = state.monitorRuns.firstOrNull { it["id"]?.toString() == selectedId }
        ?: state.monitorRuns.firstOrNull()
    val filteredItems = remember(state.monitorItems, itemFilter) {
        when (itemFilter) {
            "NEW" -> state.monitorItems.filter { it.text("decision") == "NEW" }
            "UPDATED" -> state.monitorItems.filter { it.text("decision") == "UPDATED" }
            "UNCHANGED" -> state.monitorItems.filter { it.text("decision") == "UNCHANGED" }
            "ERROR" -> state.monitorItems.filter { it.text("decision") == "ERROR" }
            else -> state.monitorItems
        }
    }
    val reviewPage = state.ownerReviewPage
    LaunchedEffect(Unit) { viewModel.refreshOwnerAcademicReviews() }

    LaunchedEffect(selectedRunId) {
        viewModel.refreshMonitorTerminal(selectedRunId.takeIf { it.isNotBlank() })
        while (isActive) {
            delay(30_000)
            viewModel.refreshMonitorTerminal(selectedRunId.takeIf { it.isNotBlank() })
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("HNBGU Monitor", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Execution terminal · auto-refresh every 30 seconds",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = {
                    // A manual refresh always follows the newest run.
                    if (selectedRunId.isNotBlank()) selectedRunId = ""
                    else viewModel.refreshMonitorTerminal()
                    viewModel.refreshOwnerAcademicReviews()
                }) {
                    Text("Refresh")
                }
            }
        }

        if (state.monitorLoading && state.monitorRuns.isEmpty()) {
            item { Text("Connecting to monitor telemetry…", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        state.monitorError?.let { error ->
            item {
                ElevatedCard(
                    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                ) {
                    Text(
                        if (error.startsWith("Details unavailable:")) "Some monitor details could not load: ${error.removePrefix("Details unavailable: ")}" else "Monitor telemetry unavailable: $error",
                        modifier = Modifier.padding(14.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }

        item {
            RunnerStatusCard(
                run = selectedRun,
                isLatest = selectedRun != null && selectedRun.text("id") == state.monitorRuns.firstOrNull()?.text("id"),
                refreshAt = state.monitorLastRefreshAt
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.monitor_review_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (state.ownerReviewError) {
                    Text(stringResource(R.string.monitor_review_unavailable),
                        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                if (reviewPage != null) {
                    Text(stringResource(R.string.review_page_summary, reviewPage.rows.size, reviewPage.counts.total),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ReviewQueueMetric(stringResource(R.string.monitor_review_unassigned), reviewPage.counts.unassigned, MaterialTheme.colorScheme.errorContainer, Modifier.weight(1f))
                        ReviewQueueMetric(stringResource(R.string.monitor_review_assigned), reviewPage.counts.inProgress, MaterialTheme.colorScheme.secondaryContainer, Modifier.weight(1f))
                        ReviewQueueMetric(stringResource(R.string.monitor_review_submitted), reviewPage.counts.submitted, MaterialTheme.colorScheme.tertiaryContainer, Modifier.weight(1f))
                    }
                    if (reviewPage.rows.isNotEmpty()) TextButton(onClick = { reviewExpanded = !reviewExpanded }) {
                        Text(stringResource(if (reviewExpanded) R.string.monitor_review_hide else R.string.monitor_review_show))
                    } else if (reviewPage.counts.total == 0) {
                        Text(stringResource(R.string.monitor_review_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else if (!state.ownerReviewError) {
                    Text(stringResource(R.string.monitor_review_loading), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = { viewModel.refreshOwnerAcademicReviews() }, enabled = !state.ownerReviewLoading) {
                    Text(stringResource(if (state.ownerReviewLoading) R.string.monitor_review_loading else R.string.review_refresh))
                }
            }
        }
        if (reviewExpanded) {
            items(state.academicReviewQueue, key = { it.text("id") }) { proposal ->
                AcademicReviewCard(
                    item = proposal,
                    moderators = state.academicReviewModerators,
                    onAssign = viewModel::assignAcademicReview,
                    onResolve = { id, feedback -> viewModel.resolveAcademicReview(id, feedback) },
                    onDismiss = { viewModel.dismissAcademicReview(proposal.text("id")) }
                )
            }
            if (reviewPage?.next != null) item {
                TextButton(onClick = { viewModel.refreshOwnerAcademicReviews(loadMore = true) }, enabled = !state.ownerReviewLoading,
                    modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(if (state.ownerReviewLoading) R.string.monitor_review_loading else R.string.review_load_more))
                }
            }
        }

        selectedRun?.let { run ->
            item {
                Text("THIS RUN", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                MetricRows(run)
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Run history", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    state.monitorRuns.take(12).forEach { history ->
                        val id = history.text("id")
                        ElevatedCard(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                selectedRunId = id
                                viewModel.refreshMonitorTerminal(id)
                            },
                            colors = CardDefaults.elevatedCardColors(
                                containerColor = if (id == selectedId) MaterialTheme.colorScheme.secondaryContainer
                                else MaterialTheme.colorScheme.surface
                            )
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "${history.text("status")} · ${history.text("trigger_type")}",
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        formatMonitorTime(history.long("started_at")),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        history.text("summary").ifBlank { "No summary recorded" },
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    "${history.int("notices_new")} new",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Execution timeline", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    if (state.monitorEvents.isEmpty()) {
                        Text("No event logs were recorded for this run.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        state.monitorEvents.forEach { event ->
                            TerminalLine(
                                time = formatMonitorTime(event.long("created_at")),
                                stage = event.text("stage"),
                                level = event.text("level"),
                                message = event.text("message"),
                                details = event["details"]?.toString().orEmpty()
                            )
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Document intelligence trace", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Each source item shows the parser decision, importance, notification rule and audience routing.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("ALL", "NEW", "UPDATED", "UNCHANGED", "ERROR").forEach { filter ->
                        FilterChip(
                            selected = itemFilter == filter,
                            onClick = { itemFilter = filter },
                            label = { Text(filter) }
                        )
                    }
                }
            }

            if (filteredItems.isEmpty()) {
                item {
                    Text(
                        if (state.monitorItems.isEmpty()) "No document-level traces were stored for this run."
                        else "No items match this filter.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(filteredItems, key = { it.text("id").ifBlank { it.text("source_key") + it.text("decision") } }) { item ->
                    DocumentTraceCard(item)
                }
            }
        } ?: run {
            item {
                ElevatedCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("No monitor runs recorded yet", fontWeight = FontWeight.SemiBold)
                        Text(
                            "The terminal will show data after the diagnostic or scheduled runner writes its first heartbeat. " +
                                "A configured 20-minute schedule is not proof that a run completed.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item {
            Text(
                "Schedule target: every 20 minutes. GitHub Actions may start late; this screen reads persisted run records, not a permanent 24/7 process.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(onClick = onBack) { Text("Back to Super Admin") }
        }
    }
}

@Composable
private fun RunnerStatusCard(run: Map<String, Any>?, isLatest: Boolean, refreshAt: Long) {
    val uriHandler = LocalUriHandler.current
    if (run == null) {
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Runner status · UNKNOWN", fontWeight = FontWeight.SemiBold)
                Text("No heartbeat has been recorded yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        return
    }
    val status = run.text("status")
    val heartbeat = run.long("heartbeat_at")
    val freshness = monitorFreshness(
        status = status,
        isLatest = isLatest,
        startedAt = run.long("started_at"),
        finishedAt = run.long("finished_at"),
        heartbeatAt = heartbeat,
        now = System.currentTimeMillis()
    )
    val freshnessLabel = when (freshness) {
        MonitorFreshness.HISTORICAL -> stringResource(R.string.monitor_historical_run)
        MonitorFreshness.STALE_HEARTBEAT -> stringResource(R.string.monitor_stale_heartbeat)
        MonitorFreshness.LATE -> stringResource(R.string.monitor_no_recent_run)
        MonitorFreshness.UNKNOWN -> stringResource(R.string.monitor_unknown_freshness)
        MonitorFreshness.RUNNING, MonitorFreshness.RECENT -> null
    }
    val trigger = run.text("trigger_type").uppercase()
    val aiProviders = (run["ai_providers_configured"] as? List<*>)
        ?.mapNotNull { it?.toString()?.takeIf { value -> value.isNotBlank() } }.orEmpty()
    val aiModels = (run["ai_models_used"] as? List<*>)
        ?.mapNotNull { it?.toString()?.takeIf { value -> value.isNotBlank() } }.orEmpty()
    val validationRun = trigger in setOf("PUSH", "PULL_REQUEST")
    val providersLabel = when {
        aiProviders.isNotEmpty() -> aiProviders.joinToString()
        validationRun -> "Not injected for this validation run"
        else -> "None detected for this run"
    }
    val modelsLabel = aiModels.takeIf { it.isNotEmpty() }?.joinToString()
        ?: "No AI model invoked in this run"
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("RUNNER STATUS  /  ${status.ifBlank { "UNKNOWN" }}", fontWeight = FontWeight.SemiBold, letterSpacing = 0.5.sp)
            freshnessLabel?.let {
                Text(
                    it,
                    color = if (freshness == MonitorFreshness.HISTORICAL) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text("Started: ${formatMonitorTime(run.long("started_at"))}", style = MaterialTheme.typography.bodySmall)
            Text("Last heartbeat: ${formatMonitorTime(heartbeat)}", style = MaterialTheme.typography.bodySmall)
            if (run.long("finished_at") > 0) {
                Text("Finished: ${formatMonitorTime(run.long("finished_at"))}", style = MaterialTheme.typography.bodySmall)
            }
            Text("Trigger: ${run.text("trigger_type")}  ·  Workflow #${run.int("workflow_run_number")}", style = MaterialTheme.typography.bodySmall)
            Text("AI providers: $providersLabel", style = MaterialTheme.typography.bodySmall)
            Text("AI models used: $modelsLabel", style = MaterialTheme.typography.bodySmall)
            if (run.text("workflow_url").startsWith("https://github.com/")) {
                TextButton(onClick = { uriHandler.openUri(run.text("workflow_url")) }) {
                    Text("Open GitHub Actions run")
                }
            } else {
                Text("GitHub Actions run link unavailable", style = MaterialTheme.typography.bodySmall)
            }
            Text(
                run.text("summary").ifBlank { run.text("last_error").ifBlank { "Run has not completed yet." } },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                "Dashboard refreshed: ${formatMonitorTime(refreshAt)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (run.text("last_error").isNotBlank()) {
                Text("Last error: ${run.text("last_error")}", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun MetricRows(run: Map<String, Any>) {
    val rows = listOf(
        listOf("Sources" to run.int("sources_total"), "Pages OK" to run.int("pages_ok")),
        listOf("Pages failed" to run.int("pages_failed"), "Records found" to run.int("records_discovered")),
        listOf("New" to run.int("notices_new"), "Updated" to run.int("notices_updated")),
        listOf("Unchanged" to run.int("notices_unchanged"), "PDFs downloaded" to run.int("pdfs_downloaded")),
        listOf("PDF failures" to run.int("pdfs_failed"), "Calendar events" to run.int("academic_events")),
        listOf("Push queued" to run.int("notifications_queued"), "Push sent / failed" to run.int("notifications_sent") + run.int("notifications_failed")),
        listOf("Errors" to run.int("errors_count"), "Calendar scans" to run.int("academic_scans"))
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (label, value) ->
                    ElevatedCard(modifier = Modifier.weight(1f)) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(value.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TerminalLine(time: String, stage: String, level: String, message: String, details: String) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                "$time  [$level]  $stage",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (level == "ERROR") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            )
            Text(message, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
            if (details.isNotBlank() && details != "{}") {
                Text(details.take(900), fontFamily = FontFamily.Monospace, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun DocumentTraceCard(item: Map<String, Any>) {
    val decision = item.text("decision")
    val sourceUrl = item.text("source_url").ifBlank { item.text("document_url") }
    val videoUrl = remember(sourceUrl) { sourceUrl.takeIf { campusVideoEmbedUrl(it) != null } }
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(item.text("title").ifBlank { "Untitled source item" }, fontWeight = FontWeight.SemiBold)
                    Text(
                        "$decision  ·  ${item.text("category")}  ·  ${item.text("importance")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    if (item.bool("notify_students")) "PUSH YES" else "PUSH NO",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
            TraceField("Published date", item.text("published_at_text"))
            TraceField("Audience target", item.text("audience_scope"))
            TraceField("Routing reason", item.text("routing_reason"))
            TraceField("Importance reason", item.text("importance_reason"))
            TraceField("Push decision", item.text("notify_reason"))
            TraceField("Audience JSON", item["audience"]?.toString().orEmpty())
            TraceField("Source page", item.text("source_page_url"))
            if (sourceUrl.isNotBlank()) TraceField(if (videoUrl != null) "Video source" else "Document URL", sourceUrl)
            if (videoUrl != null) {
                Text("VIDEO PREVIEW", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                CampusVideoPlayer(sourceUrl = videoUrl)
            }
            if (item.int("pdf_bytes") > 0) TraceField("PDF", "${item.int("pdf_bytes")} bytes · ${item.text("source_hash").take(18)}")
            HorizontalDivider()
            Text("ACADEMIC CALENDAR / AI TRACE", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            TraceField("AI status", item.text("ai_status").ifBlank { "Not recorded" })
            TraceField("Provider / model", listOf(item.text("ai_provider"), item.text("ai_model")).filter { it.isNotBlank() }.joinToString(" / ").ifBlank { "AI not called" })
            if (item["ai_attempts"]?.toString()?.let { it.isNotBlank() && it != "[]" } == true) {
                TraceField("Provider / model fallback attempts", item["ai_attempts"]?.toString().orEmpty().take(1800))
            }
            if (item.text("result_reason").isNotBlank()) TraceField("Decision", item.text("result_reason"))
            if (item.text("error").isNotBlank()) TraceField("Error", item.text("error"), isError = true)
        }
    }
}

@Composable
private fun ReviewQueueMetric(
    label: String,
    count: Int,
    containerColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    ElevatedCard(
        modifier = modifier,
        colors = CardDefaults.elevatedCardColors(containerColor = containerColor)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(count.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun AcademicReviewCard(
    item: Map<String, Any>,
    moderators: List<Map<String, Any>>,
    onAssign: (reviewId: String, moderatorId: String) -> Unit,
    onResolve: (reviewId: String, feedback: String) -> Unit,
    onDismiss: () -> Unit
) {
    val uriHandler = LocalUriHandler.current
    var moderatorMenuExpanded by remember(item.text("id")) { mutableStateOf(false) }
    var ownerFeedback by remember(item.text("id")) {
        mutableStateOf(item.text("owner_feedback"))
    }
    val payload = item["extracted_payload"] as? Map<*, *> ?: emptyMap<Any, Any>()
    val title = payload["document_title"]?.toString()
        ?.takeIf { it.isNotBlank() }
        ?: item.text("proposed_category").ifBlank { "Academic document needs review" }
    val assignedId = item.text("assigned_to")
    val assignedModerator = moderators.firstOrNull { it["id"]?.toString() == assignedId }
    val taskStatus = item.text("task_status").ifBlank { "UNASSIGNED" }

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        "${item.text("proposed_category")} · ${taskStatus.replace('_', ' ')}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                TraceField("Confidence", item.text("confidence"))
            }
            TraceField("AI / review reason", item.text("reason"))
            TraceField("Original source", item.text("source_url"))
            TraceField("Extraction status", payload["extraction_status"]?.toString().orEmpty())
            TraceField(
                "AI provider / model",
                listOf(payload["ai_provider"]?.toString().orEmpty(), payload["ai_model"]?.toString().orEmpty())
                    .filter { it.isNotBlank() }.joinToString(" / ")
            )
            TraceField("Extraction failure", payload["failure_reason"]?.toString().orEmpty())
            val attempts = payload["ai_attempts"]?.toString().orEmpty()
            if (attempts.isNotBlank() && attempts != "[]") TraceField("AI fallback attempts", attempts.take(1200))
            val preview = payload["pdf_text_preview"]?.toString().orEmpty()
            if (preview.isNotBlank()) {
                TraceField("Extracted document text", preview.take(2600))
                if (preview.length > 2600) {
                    Text("Preview shortened. Open the official source for the complete document.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            val aiResponse = payload["ai_response"]?.toString().orEmpty()
            if (aiResponse.isNotBlank()) TraceField("AI response preview", aiResponse.take(1400))
            val response = item["moderator_response"]?.toString().orEmpty()
            if (response.isNotBlank() && response != "{}") {
                TraceField("Moderator verification data", response.take(1600))
            }
            TraceField("Moderator findings", item.text("moderator_note"))
            TraceField("Super Admin follow-up", item.text("owner_feedback"))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (item.text("source_url").startsWith("https://")) {
                    TextButton(onClick = { runCatching { uriHandler.openUri(item.text("source_url")) } }) {
                        Text("Open source")
                    }
                }
                Box {
                    TextButton(onClick = { moderatorMenuExpanded = true }) {
                        Text(if (assignedId.isBlank()) "Assign moderator" else "Reassign")
                    }
                    DropdownMenu(
                        expanded = moderatorMenuExpanded,
                        onDismissRequest = { moderatorMenuExpanded = false }
                    ) {
                        moderators.forEach { moderator ->
                            val id = moderator["id"]?.toString().orEmpty()
                            val name = moderator["full_name"]?.toString().orEmpty().ifBlank { "Moderator" }
                            val scope = moderator["course_name"]?.toString()
                                ?.ifBlank { moderator["moderator_scope"]?.toString().orEmpty() }
                                .orEmpty()
                            DropdownMenuItem(
                                text = {
                                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                        Text(name, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            scope.ifBlank { moderator["email"]?.toString().orEmpty() },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                },
                                onClick = {
                                    moderatorMenuExpanded = false
                                    if (id.isNotBlank()) onAssign(item.text("id"), id)
                                },
                                enabled = id.isNotBlank()
                            )
                        }
                    }
                }
            }
            if (assignedModerator != null) {
                Text(
                    "Assigned to ${assignedModerator["full_name"]?.toString().orEmpty()} · ${assignedModerator["course_name"]?.toString().orEmpty()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (assignedId.isNotBlank()) {
                Text("Assigned moderator ID: $assignedId", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text("Not assigned. This item is visible only to Super Admin until routed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            HorizontalDivider()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) { Text("Dismiss") }
            }
            if (taskStatus == "SUBMITTED") {
                OutlinedTextField(
                    value = ownerFeedback,
                    onValueChange = { ownerFeedback = it.take(1800) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Action taken / feedback for Moderator (optional)") },
                    minLines = 2,
                    maxLines = 4
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { onResolve(item.text("id"), ownerFeedback.trim()) }) {
                        Text("Close task and notify Moderator")
                    }
                }
            }
        }
    }
}

@Composable
private fun TraceField(label: String, value: String, isError: Boolean = false) {
    if (value.isBlank()) return
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
        )
    }
}

private fun Map<String, Any>.text(key: String): String = this[key]?.toString().orEmpty()
private fun Map<String, Any>.long(key: String): Long = (this[key] as? Number)?.toLong() ?: this[key]?.toString()?.toLongOrNull() ?: 0L
private fun Map<String, Any>.int(key: String): Int = long(key).toInt()
private fun Map<String, Any>.bool(key: String): Boolean = this[key] as? Boolean ?: (this[key]?.toString()?.toBooleanStrictOrNull() ?: false)

private fun formatMonitorTime(epochMillis: Long): String {
    if (epochMillis <= 0L) return "—"
    return SimpleDateFormat("dd MMM yyyy, HH:mm:ss", Locale.getDefault()).format(Date(epochMillis))
}
