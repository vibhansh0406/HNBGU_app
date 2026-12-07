package `in`.campusone.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import `in`.campusone.app.ui.theme.C1Border
import `in`.campusone.app.ui.theme.C1Height
import `in`.campusone.app.ui.theme.C1Radius
import `in`.campusone.app.ui.theme.C1Spacing

enum class C1ColumnAlign { Start, Center, End }

/**
 * One table column. [weight] shares spare width; [minWidth] is the narrowest the column may get.
 * When the minimum widths do not fit the screen, the table scrolls sideways instead of squeezing text.
 */
@Immutable
data class C1Column(
    val title: String,
    val weight: Float = 1f,
    val align: C1ColumnAlign = C1ColumnAlign.Start,
    val minWidth: Dp = 72.dp
)

/** Column widths for [available] space: minimum widths first, spare space split by weight. Unit-tested. */
internal fun c1ColumnWidths(available: Dp, columns: List<C1Column>): List<Dp> {
    if (columns.isEmpty()) return emptyList()
    val minTotal = columns.fold(0.dp) { acc, column -> acc + column.minWidth }
    if (available <= 0.dp || minTotal >= available) return columns.map { it.minWidth }
    val totalWeight = columns.fold(0f) { acc, column -> acc + column.weight.coerceAtLeast(0f) }
        .coerceAtLeast(0.0001f)
    val spare = available - minTotal
    return columns.map { column ->
        column.minWidth + spare * (column.weight.coerceAtLeast(0f) / totalWeight)
    }
}

private fun C1ColumnAlign.toTextAlign(): TextAlign = when (this) {
    C1ColumnAlign.Start -> TextAlign.Start
    C1ColumnAlign.Center -> TextAlign.Center
    C1ColumnAlign.End -> TextAlign.End
}

private fun C1ColumnAlign.toAlignment(): Alignment = when (this) {
    C1ColumnAlign.Start -> Alignment.CenterStart
    C1ColumnAlign.Center -> Alignment.Center
    C1ColumnAlign.End -> Alignment.CenterEnd
}

/**
 * The app's table: header row, optional zebra rows, hairline dividers, tappable rows, empty text, and
 * sideways scrolling when the columns cannot fit. Use it for attendance logs, exam lists, admin import
 * history, GPA rows: anything that is genuinely tabular. For a list of things, use [C1ListRow].
 *
 * It is not lazy: keep it to a few dozen rows, or page the data.
 * [cell] lets one column draw something richer than text (a status chip, an icon); everything else is plain text.
 * TalkBack reads each row as "Column: value, Column: value" and announces row/column counts.
 */
@Composable
fun C1DataTable(
    columns: List<C1Column>,
    rows: List<List<String>>,
    modifier: Modifier = Modifier,
    onRowClick: ((rowIndex: Int) -> Unit)? = null,
    zebra: Boolean = true,
    emptyText: String? = null,
    cell: (@Composable (rowIndex: Int, columnIndex: Int, text: String) -> Unit)? = null
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val availableWidth = maxWidth
        val widths = c1ColumnWidths(availableWidth, columns)
        val tableWidth = widths.fold(0.dp) { acc, w -> acc + w }
        val needsScroll = tableWidth > availableWidth
        val scrollState = rememberScrollState()
        val outline = MaterialTheme.colorScheme.outlineVariant

        Surface(
            shape = C1Radius.card,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(C1Border.hairline, outline)
        ) {
            Box(modifier = if (needsScroll) Modifier.horizontalScroll(scrollState) else Modifier) {
                Column(
                    modifier = Modifier
                        .width(if (needsScroll) tableWidth else availableWidth)
                        .semantics {
                            collectionInfo = CollectionInfo(
                                rowCount = rows.size + 1,
                                columnCount = columns.size
                            )
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                            .padding(vertical = C1Spacing.sm)
                            .semantics(mergeDescendants = true) { heading() },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        columns.forEachIndexed { index, column ->
                            Text(
                                text = column.title,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = column.align.toTextAlign(),
                                modifier = Modifier
                                    .width(widths[index])
                                    .padding(horizontal = C1Spacing.md)
                            )
                        }
                    }

                    if (rows.isEmpty() && !emptyText.isNullOrBlank()) {
                        Text(
                            text = emptyText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(C1Spacing.lg)
                        )
                    }

                    rows.forEachIndexed { rowIndex, values ->
                        val spoken = columns.indices.joinToString(", ") { i ->
                            "${columns[i].title}: ${values.getOrElse(i) { "" }}"
                        }
                        val background = if (zebra && rowIndex % 2 == 1) {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f)
                        } else {
                            Color.Transparent
                        }
                        val rowModifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = C1Height.listRowCompact)
                            .background(background)
                            .let { base ->
                                if (onRowClick != null) {
                                    base.c1Clickable(role = Role.Button) { onRowClick(rowIndex) }
                                } else {
                                    base
                                }
                            }
                            .semantics(mergeDescendants = true) {
                                contentDescription = spoken
                                collectionItemInfo = CollectionItemInfo(
                                    rowIndex = rowIndex + 1,
                                    rowSpan = 1,
                                    columnIndex = 0,
                                    columnSpan = columns.size
                                )
                            }
                            .padding(vertical = C1Spacing.sm)

                        Row(modifier = rowModifier, verticalAlignment = Alignment.CenterVertically) {
                            columns.forEachIndexed { colIndex, column ->
                                val text = values.getOrElse(colIndex) { "" }
                                Box(
                                    modifier = Modifier
                                        .width(widths[colIndex])
                                        .padding(horizontal = C1Spacing.md),
                                    contentAlignment = column.align.toAlignment()
                                ) {
                                    if (cell != null) {
                                        cell(rowIndex, colIndex, text)
                                    } else {
                                        Text(
                                            text = text,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = column.align.toTextAlign()
                                        )
                                    }
                                }
                            }
                        }
                        if (rowIndex < rows.lastIndex) {
                            HorizontalDivider(
                                thickness = C1Border.hairline,
                                color = outline.copy(alpha = 0.6f)
                            )
                        }
                    }
                }
            }
        }
    }
}
