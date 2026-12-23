package `in`.campusone.app.ui.screens.admin

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import `in`.campusone.app.R
import `in`.campusone.app.data.remote.OwnerSecurityAlert
import `in`.campusone.app.ui.viewmodel.AdminViewModel
import `in`.campusone.app.ui.viewmodel.AdminViewModel.AdminUiState
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun OwnerSecurityInboxScreen(state: AdminUiState, viewModel: AdminViewModel) {
    if (!state.ownerAccess) {
        Text(stringResource(R.string.owner_owner_only), Modifier.padding(16.dp))
        return
    }
    key(state.profile.uid) {
        SecurityInboxContent(viewModel)
    }
}

@Composable
private fun SecurityInboxContent(viewModel: AdminViewModel) {
    var rows by remember { mutableStateOf<List<OwnerSecurityAlert>>(emptyList()) }
    var more by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(refresh) {
        busy = true
        failed = false
        try {
            val page = viewModel.loadOwnerSecurityPage()
            rows = page.rows
            more = page.more
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
        } finally {
            busy = false
        }
    }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text(stringResource(R.string.owner_security_inbox), style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.owner_security_description), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = { refresh++ }, enabled = !busy) { Text(stringResource(R.string.home_retry)) }
        }
        if (busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        if (failed) item { Text(stringResource(R.string.owner_security_error), color = MaterialTheme.colorScheme.error) }
        if (!busy && !failed && rows.isEmpty()) item { Text(stringResource(R.string.owner_security_empty)) }
        items(rows, key = { it.id }) { alert ->
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(alert.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(alert.detail, style = MaterialTheme.typography.bodyMedium)
                    Text(DateFormat.getDateTimeInstance().format(Date(alert.createdAt)),
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (alert.readAt == null) TextButton(enabled = !busy, onClick = {
                        scope.launch {
                            busy = true
                            failed = false
                            try {
                                if (viewModel.markOwnerSecurityRead(alert.id)) {
                                    rows = rows.map { if (it.id == alert.id) it.copy(readAt = System.currentTimeMillis()) else it }
                                } else failed = true
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                failed = true
                            } finally { busy = false }
                        }
                    }) { Text(stringResource(R.string.owner_security_mark_read)) }
                }
            }
        }
        if (more && rows.isNotEmpty()) item {
            TextButton(enabled = !busy, onClick = {
                val last = rows.last()
                scope.launch {
                    busy = true
                    failed = false
                    try {
                        val page = viewModel.loadOwnerSecurityPage(last.createdAt, last.id)
                        rows = (rows + page.rows).distinctBy { it.id }
                        more = page.more
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        failed = true
                    } finally { busy = false }
                }
            }) { Text(stringResource(R.string.review_load_more)) }
        }
    }
}
