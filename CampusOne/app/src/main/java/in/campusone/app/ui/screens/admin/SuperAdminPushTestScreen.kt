package \`in\`.campusone.app.ui.screens.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import \`in\`.campusone.app.R
import \`in\`.campusone.app.ui.theme.C1Spacing
import \`in\`.campusone.app.ui.viewmodel.AdminViewModel
import \`in\`.campusone.app.ui.viewmodel.SuperAdminPushTestViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SuperAdminPushTestScreen(
    adminState: AdminViewModel.AdminUiState,
    onBack: () -> Unit,
    viewModel: SuperAdminPushTestViewModel = hiltViewModel()
) {
    val testState by viewModel.uiState.collectAsStateWithLifecycle()
    var showConfirmation by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.push_test_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.push_test_back))
                    }
                }
            )
        }
    ) { padding ->
        when {
            !adminState.identityLoaded -> {
                Column(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator()
                }
            }
            !adminState.identity.isSuperAdmin -> {
                Column(
                    modifier = Modifier.fillMaxSize().padding(padding).padding(C1Spacing.lg),
                    verticalArrangement = Arrangement.spacedBy(C1Spacing.md)
                ) {
                    Text(
                        text = stringResource(R.string.push_test_owner_required),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyLarge
                    )
                    TextButton(onClick = onBack) { Text(stringResource(R.string.push_test_back)) }
                }
            }
            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = C1Spacing.lg, vertical = C1Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(C1Spacing.md)
                ) {
                    Text(
                        text = stringResource(R.string.push_test_intro),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    ElevatedCard(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.elevatedCardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        )
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(C1Spacing.lg),
                            verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)
                        ) {
                            Text(
                                text = stringResource(R.string.push_test_recipient),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = stringResource(R.string.push_test_recipient_value),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(C1Spacing.xs))
                            Text(
                                text = stringResource(R.string.push_test_schedule),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = stringResource(R.string.push_test_cooldown),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Button(
                        onClick = { showConfirmation = true },
                        enabled = !testState.isSending,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.push_test_send))
                    }

                    if (testState.isSending) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text(
                            text = stringResource(R.string.push_test_sending),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    testState.error?.let { message ->
                        ElevatedCard(
                            colors = CardDefaults.elevatedCardColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer
                            )
                        ) {
                            Text(
                                text = stringResource(R.string.push_test_error_detail, message),
                                modifier = Modifier.padding(C1Spacing.md),
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }

                    testState.result?.let { result ->
                        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(C1Spacing.lg),
                                verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)
                            ) {
                                Text(
                                    text = stringResource(R.string.push_test_result_title),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = stringResource(R.string.push_test_device_name, result.deviceName),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = stringResource(R.string.push_test_accepted_count, result.accepted),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = stringResource(R.string.push_test_failed_count, result.failed),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (result.failed == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                )
                                Spacer(modifier = Modifier.height(C1Spacing.xs))
                                result.results.forEach { item ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)
                                    ) {
                                        Icon(
                                            imageVector = if (item.accepted) Icons.Default.CheckCircle else Icons.Default.Error,
                                            contentDescription = null,
                                            tint = if (item.accepted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                        )
                                        Text(
                                            text = if (item.accepted) {
                                                stringResource(R.string.push_test_result_accepted, item.sequence)
                                            } else {
                                                stringResource(
                                                    R.string.push_test_result_rejected,
                                                    item.sequence,
                                                    item.error ?: "FCM_ERROR"
                                                )
                                            },
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                                Text(
                                    text = stringResource(R.string.push_test_fcm_note),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showConfirmation) {
        AlertDialog(
            onDismissRequest = { showConfirmation = false },
            title = { Text(stringResource(R.string.push_test_confirmation_title)) },
            text = { Text(stringResource(R.string.push_test_confirmation_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmation = false
                        viewModel.sendTestNotifications()
                    }
                ) {
                    Text(stringResource(R.string.push_test_confirm_send))
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmation = false }) {
                    Text(stringResource(R.string.push_test_cancel))
                }
            }
        )
    }
}
