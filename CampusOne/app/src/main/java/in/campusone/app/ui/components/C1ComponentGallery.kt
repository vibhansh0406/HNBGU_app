package `in`.campusone.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import `in`.campusone.app.ui.theme.CampusOneTheme

/**
 * Living reference for the design system. If a component here looks wrong or does not compile, the whole
 * app is affected, so check these previews before touching any screen.
 */
@Preview(name = "Buttons", showBackground = true, widthDp = 360)
@Composable
private fun C1ButtonsPreview() {
    CampusOneTheme {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            C1ButtonIntent.entries.forEach { intent ->
                C1Button(text = intent.name, onClick = {}, intent = intent, fullWidth = true)
            }
            C1Button(text = "Saving", onClick = {}, loading = true, fullWidth = true)
            C1Button(text = "Disabled", onClick = {}, enabled = false, fullWidth = true)
            C1ButtonRow(
                primary = C1Action("Save", {}),
                secondary = C1Action("Cancel", {})
            )
        }
    }
}

@Preview(name = "Rows", showBackground = true, widthDp = 360)
@Composable
private fun C1RowsPreview() {
    CampusOneTheme {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            C1ListRow(title = "Mid-semester exam schedule", subtitle = "Published by Examination Cell", metadata = "2 hours ago", showChevron = true, onClick = {})
            C1ListRow(title = "Selected row", subtitle = "Selection tint", selected = true, onClick = {})
            C1ListRow(title = "A very long notice title that must stay on two lines and then end with an ellipsis instead of growing forever", showChevron = true, onClick = {})
        }
    }
}

@Preview(name = "Table", showBackground = true, widthDp = 360)
@Composable
private fun C1TablePreview() {
    CampusOneTheme {
        Column(Modifier.padding(16.dp)) {
            C1DataTable(
                columns = listOf(
                    C1Column("Subject", weight = 2f, minWidth = 120.dp),
                    C1Column("Present", align = C1ColumnAlign.End, minWidth = 64.dp),
                    C1Column("Total", align = C1ColumnAlign.End, minWidth = 56.dp),
                    C1Column("%", align = C1ColumnAlign.End, minWidth = 48.dp)
                ),
                rows = listOf(
                    listOf("Mathematics", "24", "28", "86"),
                    listOf("Physics", "19", "26", "73"),
                    listOf("Chemistry", "21", "25", "84")
                ),
                onRowClick = {}
            )
        }
    }
}

@Preview(name = "Action bar and FAB", showBackground = true, widthDp = 360, heightDp = 320)
@Composable
private fun C1ActionBarPreview() {
    CampusOneTheme {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            C1Fab(onClick = {}, icon = Icons.Filled.Add, contentDescription = "New notice", label = "New notice", modifier = Modifier.padding(16.dp))
            C1ActionBar(
                primary = C1Action("Publish", {}),
                secondary = C1Action("Save draft", {}),
                supportingText = "Visible to all of Semester 3, Section A"
            )
        }
    }
}
