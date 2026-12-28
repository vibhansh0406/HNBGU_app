package `in`.campusone.app.ui.screens.admin

import androidx.compose.foundation.text.selection.SelectionContainer
import `in`.campusone.app.ui.theme.C1Spacing
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import `in`.campusone.app.ui.viewmodel.AdminViewModel
import `in`.campusone.app.ui.viewmodel.AdminViewModel.AdminUiState
import `in`.campusone.app.ui.theme.extendedColors

@Composable
fun AdminDirectoryScreen(
    uiState: AdminUiState,
    viewModel: AdminViewModel,
    onBack: () -> Unit
) {
    Scaffold(
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0)
    ) { padding ->
        StaffList(padding, uiState.directory.size, uiState.remoteLoading) {
            items(uiState.directory, key = { it.id }) { contact ->
                StaffRecord(modifier = Modifier.fillMaxWidth()) {
                    SelectionContainer {
                        Column(Modifier.padding(vertical = C1Spacing.md),
                            verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                            Text(contact.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            val role = listOf(contact.designation, contact.department)
                                .filter(String::isNotBlank).joinToString(" · ")
                            if (role.isNotEmpty()) Text(role, style = MaterialTheme.typography.bodyMedium)
                            if (contact.officeLocation.isNotBlank()) Text(contact.officeLocation,
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (contact.phone.isNotBlank()) Text(contact.phone,
                                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                color = extendedColors.brandForeground)
                            if (contact.email.isNotBlank()) Text(contact.email, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}
