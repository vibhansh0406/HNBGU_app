package `in`.campusone.app.ui.screens.admin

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
import androidx.compose.ui.res.stringResource
import `in`.campusone.app.R
import `in`.campusone.app.ui.theme.extendedColors

@Composable
fun AdminClubsScreen(
    uiState: AdminUiState,
    viewModel: AdminViewModel,
    onBack: () -> Unit
) {
    Scaffold(
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0)
    ) { padding ->
        StaffList(padding, uiState.clubs.size, uiState.remoteLoading) {
            items(uiState.clubs, key = { it.id }) { club ->
                StaffRecord(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(vertical = C1Spacing.md),
                        verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                        Text(club.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(club.category, style = MaterialTheme.typography.bodyMedium, color = extendedColors.brandForeground)
                        Text(stringResource(R.string.adm_club_meta, club.memberCount, club.adminName),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (club.description.isNotBlank()) {
                            Text(club.description, style = MaterialTheme.typography.bodyMedium)
                        }
                        PublicationApproval(club.isApproved) { viewModel.approveClub(club.id) }
                    }
                }
            }
        }
    }
}
