package `in`.campusone.app.ui.screens.admin
import androidx.compose.ui.res.stringResource
import `in`.campusone.app.R

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import `in`.campusone.app.data.local.entity.LostFoundEntity
import `in`.campusone.app.ui.components.C1AppBar
import `in`.campusone.app.ui.components.C1Button
import `in`.campusone.app.ui.components.C1ButtonIntent
import `in`.campusone.app.ui.components.C1Dialog
import `in`.campusone.app.ui.components.C1IconButton
import `in`.campusone.app.ui.components.C1SurfaceCard
import `in`.campusone.app.ui.components.C1Tone
import `in`.campusone.app.ui.components.C1Fab
import `in`.campusone.app.ui.components.rememberIsScrollingUp
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.theme.extendedColors
import `in`.campusone.app.ui.viewmodel.AdminViewModel
import `in`.campusone.app.ui.viewmodel.AdminViewModel.AdminUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminLostFoundScreen(
    uiState: AdminUiState,
    viewModel: AdminViewModel,
    onBack: () -> Unit
) {
    var pendingDelete by remember { mutableStateOf<LostFoundEntity?>(null) }
    val listState = rememberLazyListState()

    Scaffold(
        topBar = {
            C1AppBar(
                title = stringResource(R.string.campus_lf_title),
                onBack = onBack
            )
        },
        floatingActionButton = {
            C1Fab(
                onClick = { },
                icon = Icons.Default.Add,
                contentDescription = "Add Item",
                visible = listState.rememberIsScrollingUp()
            )
        }
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = C1Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(C1Spacing.md)
        ) {
            items(uiState.lostFound, key = { it.id }) { item ->
                C1SurfaceCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { }
                ) {
                    Column(modifier = Modifier.padding(C1Spacing.lg)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column {
                                Text(text = item.itemTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(text = "${item.type} • ${item.category}", style = MaterialTheme.typography.bodyMedium, color = extendedColors.brandForeground)
                                Text(text = item.location, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(text = item.dateFormatted, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                                if (!item.isResolved) {
                                    C1Button(
                                        text = stringResource(R.string.admin_resolve),
                                        onClick = { viewModel.resolveLostFound(item.id) },
                                        intent = C1ButtonIntent.PRIMARY
                                    )
                                } else {
                                    Icon(Icons.Default.CheckCircle, contentDescription = "Resolved", tint = extendedColors.brandForeground)
                                }
                                C1IconButton(
                                    onClick = { pendingDelete = item },
                                    content = {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete")
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (pendingDelete != null) {
        C1Dialog(
            title = stringResource(R.string.admin_delete_lf_title),
            onDismiss = { pendingDelete = null },
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = {
                pendingDelete?.let { viewModel.deleteLostFound(it.id) }
                pendingDelete = null
            },
            confirmIntent = C1ButtonIntent.DANGER,
            content = {
                Text(
                    "\"${pendingDelete?.itemTitle.orEmpty()}\" will be removed permanently.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        )
    }
}
