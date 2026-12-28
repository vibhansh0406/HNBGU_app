package `in`.campusone.app.ui.components

import `in`.campusone.app.R
import androidx.compose.material.icons.filled.Close
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import `in`.campusone.app.ui.motion.c1PopupOrigin
import `in`.campusone.app.ui.motion.LocalReducedMotion
import `in`.campusone.app.ui.motion.rememberC1Haptics
import `in`.campusone.app.ui.theme.C1Border
import `in`.campusone.app.ui.theme.C1Radius
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.theme.c1Depth

/** Non-null when a command palette is available. Screens read this; they never own the palette. */
val LocalOpenCommandPalette = staticCompositionLocalOf<(() -> Unit)?> { null }

@Immutable
data class C1Command(
    val id: String,
    val title: String,
    val group: String,
    val icon: ImageVector,
    /** Extra search terms (English synonyms keep Hindi UI searchable). */
    val keywords: String = "",
    val shortcut: String? = null,
    val run: () -> Unit
)

private fun filterCommands(all: List<C1Command>, query: String): List<C1Command> {
    val tokens = query.trim().lowercase().split(' ').filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return all
    return all.mapNotNull { c ->
        val title = c.title.lowercase()
        val hay = title + " " + c.group.lowercase() + " " + c.keywords.lowercase()
        if (!tokens.all { hay.contains(it) }) null
        else c to (if (title.startsWith(tokens[0])) 0 else if (title.contains(tokens[0])) 1 else 2)
    }.sortedBy { it.second }.map { it.first }
}

/**
 * Quick-jump palette. Phone: tap the search icon in the header. Tablet/keyboard: Ctrl+K.
 * Arrow keys move, Enter runs, Esc closes.
 */
@Composable
fun C1CommandPalette(
    commands: List<C1Command>,
    placeholder: String,
    emptyText: String,
    onDismiss: () -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    var selected by remember { mutableIntStateOf(0) }
    val compact = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 600
    val reduced = LocalReducedMotion.current
    val results = remember(query, commands) { filterCommands(commands, query) }
    val listState = rememberLazyListState()
    val focus = remember { FocusRequester() }
    val haptics = rememberC1Haptics()

    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    LaunchedEffect(query) { selected = 0 }
    LaunchedEffect(selected, results.size) {
        if (results.isNotEmpty()) {
            val target = selected.coerceIn(0, results.lastIndex)
            if (reduced || target == 0) listState.scrollToItem(target) else listState.animateScrollToItem(target)
        }
    }

    fun runCommand(command: C1Command) {
        haptics.confirm()
        onDismiss()
        command.run()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .statusBarsPadding().navigationBarsPadding().imePadding()
                .padding(if (compact) 0.dp else C1Spacing.xl),
            contentAlignment = Alignment.TopCenter
        ) {
            Surface(
                modifier = Modifier
                    .widthIn(max = 620.dp)
                    .then(if (compact) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
                    .semantics { paneTitle = placeholder }
                    .then(if (compact || reduced) Modifier else Modifier.c1PopupOrigin(origin = TransformOrigin(0.5f, 0f), startScale = 0.96f)),
                shape = if (compact) androidx.compose.ui.graphics.RectangleShape else C1Radius.xl,
                color = MaterialTheme.colorScheme.surface,
                border = if (compact) null else BorderStroke(C1Border.thin, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column {
                    TextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = placeholder }
                            .focusRequester(focus)
                            .onPreviewKeyEvent { e ->
                                if (e.type != KeyEventType.KeyDown) {
                                    false
                                } else when (e.key) {
                                    Key.DirectionDown -> {
                                        selected = (selected + 1).coerceAtMost((results.size - 1).coerceAtLeast(0))
                                        true
                                    }
                                    Key.DirectionUp -> {
                                        selected = (selected - 1).coerceAtLeast(0)
                                        true
                                    }
                                    Key.Enter, Key.NumPadEnter -> {
                                        results.getOrNull(selected)?.let { runCommand(it) }
                                        true
                                    }
                                    Key.Escape -> {
                                        onDismiss()
                                        true
                                    }
                                    else -> false
                                }
                            },
                        singleLine = true,
                        placeholder = { Text(placeholder, style = MaterialTheme.typography.bodyLarge) },
                        leadingIcon = {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        trailingIcon = {
                            androidx.compose.material3.IconButton(onClick = {
                                if (query.isEmpty()) onDismiss() else query = ""
                            }) {
                                Icon(Icons.Default.Close,
                                    androidx.compose.ui.res.stringResource(if (query.isEmpty()) R.string.action_cancel else R.string.action_clear))
                            }
                        },
                        textStyle = MaterialTheme.typography.bodyLarge,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = {
                            results.getOrNull(selected)?.let { runCommand(it) }
                        }),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent
                        )
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    if (results.isEmpty()) {
                        Text(
                            text = emptyText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(C1Spacing.xl)
                        )
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = if (compact) Modifier.weight(1f) else Modifier.heightIn(max = 460.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(C1Spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            itemsIndexed(results, key = { _, c -> c.id }) { index, command ->
                                CommandRow(
                                    command = command,
                                    selected = index == selected,
                                    onClick = { runCommand(command) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommandRow(command: C1Command, selected: Boolean, onClick: () -> Unit) {
    val reducedMotion = LocalReducedMotion.current
    val rowColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f) else Color.Transparent,
        animationSpec = if (reducedMotion) androidx.compose.animation.core.snap() else tween(120),
        label = "commandRow"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(C1Radius.sm)
            .background(rowColor)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 52.dp)
            .padding(horizontal = C1Spacing.md, vertical = C1Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = command.icon,
            contentDescription = null,
            tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(C1Spacing.md))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(command.title, style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface)
            Text(command.group, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        command.shortcut?.let {
            Text(it, style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * Hardware-keyboard shortcuts for tablets: Ctrl+K or Ctrl+/ opens the palette,
 * Ctrl+1..5 switches bottom tabs. Touch-only devices are unaffected.
 */
@Composable
fun Modifier.c1GlobalShortcuts(
    onPalette: () -> Unit,
    onTab: (Int) -> Unit,
    tabCount: Int = 5
): Modifier {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }
    val digits = remember { listOf(Key.One, Key.Two, Key.Three, Key.Four, Key.Five) }
    return this
        .focusRequester(focusRequester)
        .focusable()
        .onPreviewKeyEvent { e ->
            if (e.type != KeyEventType.KeyDown || !e.isCtrlPressed) {
                false
            } else if (e.key == Key.K || e.key == Key.Slash) {
                onPalette()
                true
            } else {
                val index = digits.indexOf(e.key)
                if (index in 0 until tabCount) {
                    onTab(index)
                    true
                } else {
                    false
                }
            }
        }
}
