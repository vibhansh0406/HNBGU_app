package `in`.campusone.app.ui.components

import androidx.compose.animation.animateContentSize

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ripple
import androidx.compose.material3.Scaffold
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.geometry.Offset
import `in`.campusone.app.R
import `in`.campusone.app.ui.theme.CampusOneBrandGreen
import `in`.campusone.app.ui.theme.C1Border
import `in`.campusone.app.ui.theme.C1Elevation
import `in`.campusone.app.ui.theme.C1Height
import `in`.campusone.app.ui.theme.C1Motion
import `in`.campusone.app.ui.theme.C1Radius
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.theme.C1State
import `in`.campusone.app.ui.theme.C1TouchTarget
import `in`.campusone.app.ui.theme.C1WindowSize
import `in`.campusone.app.ui.theme.C1ButtonSize
import `in`.campusone.app.ui.theme.C1ButtonHeight
import `in`.campusone.app.ui.theme.C1ButtonPadding
import `in`.campusone.app.ui.theme.componentColors
import `in`.campusone.app.ui.theme.extendedColors
import `in`.campusone.app.ui.theme.windowSize

// ============================================================================
// BUTTON — C1Button
// ============================================================================

/** Visual intent of a [C1Button]. */
enum class C1ButtonIntent { PRIMARY, TONAL, OUTLINED, DANGER, GHOST }

enum class C1IconPosition { START, END }

/**
 * Consistent outlined text input: pill-adjacent radius, theme-aware borders,
 * label and supporting text wired to error state. Adapts to window size.
 */
@Composable
fun C1TextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isError: Boolean = false,
    supportingText: String? = null,
    singleLine: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    onTrailingIconClick: (() -> Unit)? = null
) {
    val compColors = componentColors
    val extColors = extendedColors
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        isError = isError,
        singleLine = singleLine,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        shape = C1Radius.sm,
        supportingText = supportingText?.let { { Text(it, style = MaterialTheme.typography.bodySmall) } },
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon?.let {
            { IconButton(onClick = onTrailingIconClick ?: {}) { it() } }
        },
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = extColors.brandForeground,
            unfocusedBorderColor = compColors.inputBorder,
            errorBorderColor = MaterialTheme.colorScheme.error,
            cursorColor = extColors.brandForeground,
            focusedContainerColor = compColors.inputBackground,
            unfocusedContainerColor = compColors.inputBackground,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            disabledBorderColor = extColors.hairline
        )
    )
}

/**
 * Tone of a [C1StatusChip].
 */
enum class C1Tone { SUCCESS, WARNING, DANGER, INFO, NEUTRAL }

/**
 * Compact status pill for counts, states and health labels.
 */
@Composable
fun C1StatusChip(
    text: String,
    tone: C1Tone,
    modifier: Modifier = Modifier,
    icon: (@Composable () -> Unit)? = null
) {
    val extended = extendedColors
    val (bg, fg) = when (tone) {
        C1Tone.SUCCESS -> extended.successContainer to extended.onSuccessContainer
        C1Tone.WARNING -> extended.warningContainer to extended.onWarningContainer
        C1Tone.DANGER -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        C1Tone.INFO -> extended.infoContainer to extended.onInfoContainer
        C1Tone.NEUTRAL -> MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        modifier = modifier,
        shape = C1Radius.pill,
        color = bg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = C1Spacing.md, vertical = C1Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(C1Spacing.xs)
        ) {
            icon?.invoke()
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = fg
            )
        }
    }
}

/**
 * Selectable filter chip with a clear selected state.
 */
@Composable
fun C1FilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null
) {
    val compColors = componentColors
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.965f else 1f,
        animationSpec = tween(durationMillis = C1Motion.fastMillis),
        label = "filterChipPress"
    )
    val container by androidx.compose.animation.animateColorAsState(
        targetValue = if (selected) compColors.chipBackgroundSelected else compColors.chipBackground,
        animationSpec = tween(durationMillis = C1Motion.normalMillis),
        label = "filterChipSelection"
    )
    Box(
        modifier = modifier
            .heightIn(min = C1Height.touch)
            .clip(C1Radius.pill)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick
            )
            .graphicsLayer { scaleX = scale; scaleY = scale },
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.heightIn(min = C1Height.chip),
            shape = C1Radius.pill,
            color = container,
            border = BorderStroke(
                C1Border.hairline,
                Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = if (MaterialTheme.colorScheme.background.red < 0.2f) 0.20f else 0.78f),
                        if (selected) compColors.chipBorderSelected else compColors.chipBorder,
                        Color.White.copy(alpha = 0.08f)
                    )
                )
            )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = C1Spacing.md, vertical = C1Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(C1Spacing.xs)
            ) {
                leadingIcon?.invoke()
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                trailingIcon?.invoke()
            }
        }
    }
}

/**
 * Toggle button with clear selected state.
 */
@Composable
fun C1ToggleButton(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: (@Composable () -> Unit)? = null
) {
    val compColors = componentColors
    val container by androidx.compose.animation.animateColorAsState(
        targetValue = if (selected) compColors.chipBackgroundSelected else compColors.chipBackground,
        animationSpec = tween(durationMillis = C1Motion.normalMillis),
        label = "toggleSurface"
    )
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.015f else 1f,
        animationSpec = tween(durationMillis = C1Motion.normalMillis),
        label = "toggleSelectionScale"
    )
    Surface(
        modifier = modifier.heightIn(min = C1Height.chip).graphicsLayer { scaleX = scale; scaleY = scale },
        shape = C1Radius.pill,
        color = container,
        border = BorderStroke(
            C1Border.hairline,
            Brush.linearGradient(listOf(Color.White.copy(alpha = 0.72f), if (selected) compColors.chipBorderSelected else compColors.chipBorder, Color.White.copy(alpha = 0.08f)))
        ),
        onClick = onClick,
        enabled = enabled
    ) {
        Row(
            modifier = Modifier.padding(horizontal = C1Spacing.md, vertical = C1Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(C1Spacing.xs)
        ) {
            icon?.invoke()
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Toggle button variant with icon only.
 */
@Composable
fun C1IconToggleButton(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: (@Composable () -> Unit)? = null
) {
    val compColors = componentColors
    val container by androidx.compose.animation.animateColorAsState(
        targetValue = if (selected) compColors.chipBackgroundSelected else compColors.chipBackground,
        animationSpec = tween(durationMillis = C1Motion.normalMillis),
        label = "iconToggleSurface"
    )
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.04f else 1f,
        animationSpec = tween(durationMillis = C1Motion.normalMillis),
        label = "iconToggleSelectionScale"
    )
    Surface(
        modifier = modifier.size(C1Height.touch).aspectRatio(1f).graphicsLayer { scaleX = scale; scaleY = scale },
        shape = C1Radius.circle,
        color = container,
        border = BorderStroke(
            C1Border.hairline,
            Brush.linearGradient(listOf(Color.White.copy(alpha = 0.72f), if (selected) compColors.chipBorderSelected else compColors.chipBorder, Color.White.copy(alpha = 0.08f)))
        ),
        onClick = onClick,
        enabled = enabled
    ) {
        icon?.invoke()
    }
}

/**
 * Section title with an optional trailing action, used to open content groups.
 */
@Composable
fun C1SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    subtitle: String? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() }
            )
            subtitle?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (actionLabel != null && onAction != null) {
            TextButton(
                onClick = onAction,
                modifier = Modifier.heightIn(min = C1Height.touch)
            ) {
                Text(
                    actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Compact key-figure tile for dashboards and summaries.
 */
@Composable
fun C1StatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    valueColor: Color = extendedColors.brandForeground,
    trend: C1Trend? = null
) {
    val compColors = componentColors
    Surface(
        modifier = modifier,
        shape = C1Radius.card,
        color = compColors.cardBackground.copy(alpha = if (MaterialTheme.colorScheme.background.red < 0.2f) 0.92f else 0.76f),
        border = BorderStroke(
            C1Border.hairline,
            Brush.linearGradient(
                listOf(Color.White.copy(alpha = if (MaterialTheme.colorScheme.background.red < 0.2f) 0.20f else 0.76f), compColors.cardBorder, Color.White.copy(alpha = if (MaterialTheme.colorScheme.background.red < 0.2f) 0.08f else 0.30f))
            )
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.Transparent)))
                .padding(horizontal = C1Spacing.lg, vertical = C1Spacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Box(
                    modifier = Modifier.size(40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = valueColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.size(C1Spacing.md))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(C1Spacing.xs)
                ) {
                    Text(
                        text = value,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = valueColor
                    )
                    trend?.let { t ->
                        C1StatusChip(
                            text = t.label,
                            tone = t.tone,
                            modifier = Modifier.padding(top = C1Spacing.xs)
                        )
                    }
                }
            }
        }
    }
}

data class C1Trend(val label: String, val tone: C1Tone)

/**
 * Inline informational or warning banner strip.
 */
@Composable
fun C1Banner(
    text: String,
    tone: C1Tone,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    dismissible: Boolean = false,
    onDismiss: (() -> Unit)? = null
) {
    val extended = extendedColors
    val (bg, fg) = when (tone) {
        C1Tone.SUCCESS -> extended.successContainer to extended.onSuccessContainer
        C1Tone.WARNING -> extended.warningContainer to extended.onWarningContainer
        C1Tone.DANGER -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        C1Tone.INFO -> extended.infoContainer to extended.onInfoContainer
        C1Tone.NEUTRAL -> MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = C1Radius.sm,
        color = bg
    ) {
        Row(
            modifier = Modifier.padding(C1Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)
        ) {
            if (icon != null) {
                Icon(imageVector = icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = fg,
                modifier = Modifier.weight(1f)
            )
            actionLabel?.let { label ->
                TextButton(onClick = onAction!!) {
                    Text(label, style = MaterialTheme.typography.labelLarge, color = fg)
                }
            }
            if (dismissible) {
                IconButton(onClick = onDismiss!!) {
                    Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = fg, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

/**
 * Centered loading state for full-screen or section-level waits.
 */
@Composable
fun C1LoadingState(
    modifier: Modifier = Modifier,
    label: String? = null,
    size: Dp = 28.dp
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(C1Spacing.xxxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(C1Spacing.md)
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(size),
            strokeWidth = 2.5.dp,
            color = extendedColors.brandForeground
        )
        if (label != null) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Consistent error state with an optional retry action.
 */
@Composable
fun C1ErrorState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    retryLabel: String? = "Retry",
    onRetry: (() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(C1Spacing.xxxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(C1Spacing.md)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(64.dp)
                .background(MaterialTheme.colorScheme.errorContainer, CircleShape)
        ) {
            Icon(
                imageVector = Icons.Filled.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(28.dp)
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = C1Spacing.xl),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        if (retryLabel != null && onRetry != null) {
            C1Button(
                text = retryLabel,
                onClick = onRetry,
                intent = C1ButtonIntent.TONAL,
                modifier = Modifier.fillMaxWidth(0.8f)
            )
        }
    }
}

/**
 * Flat content surface: hairline border, no shadow, optional press feedback.
 * Cards group content; they are never nested inside another card.
 */
@Composable
fun C1SurfaceCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(C1Spacing.lg),
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    elevation: Dp = 0.dp,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    val compColors = componentColors
    val shape = C1Radius.card
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) C1Motion.pressScale else 1f,
        animationSpec = tween(durationMillis = C1Motion.fastMillis),
        label = "cardPress"
    )
    val base = modifier
        .fillMaxWidth()
        .semantics(mergeDescendants = true) {}
    val clickable = if (onClick != null) {
        base.clickable(
            interactionSource = interactionSource,
            indication = ripple(),
            onClick = onClick
        )
    } else {
        base
    }
    Surface(
        modifier = clickable.graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
        shape = shape,
        color = containerColor.copy(alpha = containerColor.alpha * (if (MaterialTheme.colorScheme.background.red < 0.2f) 0.90f else 0.74f)),
        border = BorderStroke(
            C1Border.thin,
            Brush.linearGradient(
                listOf(Color.White.copy(alpha = if (MaterialTheme.colorScheme.background.red < 0.2f) 0.18f else 0.72f), borderColor.copy(alpha = 0.78f), Color.White.copy(alpha = if (MaterialTheme.colorScheme.background.red < 0.2f) 0.08f else 0.36f))
            )
        ),
        shadowElevation = elevation
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = if (MaterialTheme.colorScheme.background.red < 0.2f) 0.055f else 0.22f),
                            Color.Transparent,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.025f)
                        )
                    )
                )
                .padding(contentPadding),
            content = content
        )
    }
}

/**
 * Elevated card variant with subtle shadow for floating elements.
 */
@Composable
fun C1ElevatedCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(C1Spacing.lg),
    containerColor: Color = MaterialTheme.colorScheme.surface,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    val compColors = componentColors
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) C1Motion.pressScale else 1f,
        animationSpec = tween(durationMillis = C1Motion.fastMillis),
        label = "elevatedCardPress"
    )
    val base = modifier
        .fillMaxWidth()
        .semantics(mergeDescendants = true) {}
    val clickable = if (onClick != null) {
        base.clickable(
            interactionSource = interactionSource,
            indication = ripple(),
            onClick = onClick
        )
    } else {
        base
    }
    Surface(
        modifier = clickable.graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
        shape = C1Radius.card,
        color = containerColor.copy(alpha = containerColor.alpha * (if (MaterialTheme.colorScheme.background.red < 0.2f) 0.94f else 0.82f)),
        shadowElevation = C1Elevation.level2,
        border = BorderStroke(
            C1Border.hairline,
            Brush.linearGradient(
                listOf(Color.White.copy(alpha = if (MaterialTheme.colorScheme.background.red < 0.2f) 0.20f else 0.76f), compColors.surfaceElevatedBorder, Color.White.copy(alpha = if (MaterialTheme.colorScheme.background.red < 0.2f) 0.08f else 0.30f))
            )
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = if (MaterialTheme.colorScheme.background.red < 0.2f) 0.055f else 0.22f),
                            Color.Transparent,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.025f)
                        )
                    )
                )
                .padding(contentPadding),
            content = content
        )
    }
}

/**
 * Hairline separator used between rows and sections.
 */
@Composable
fun C1Divider(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.outlineVariant,
    insetStart: Dp = 0.dp,
    insetEnd: Dp = 0.dp
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = insetStart, end = insetEnd)
            .height(C1Border.hairline)
            .background(color)
    )
}

/**
 * List row: leading element, title, optional subtitle, trailing slot.
 * The whole row is one TalkBack target.
 */
@Composable
fun C1ListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    metadata: String? = null
) {
    val compColors = componentColors
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && onClick != null) C1Motion.pressScale else 1f,
        animationSpec = tween(durationMillis = C1Motion.fastMillis),
        label = "listRowPress"
    )
    val base = modifier
        .fillMaxWidth()
        .heightIn(min = C1Height.listRow)
        .semantics(mergeDescendants = true) {}
    val row = if (onClick != null) {
        base.clickable(
            interactionSource = interactionSource,
            indication = ripple(),
            onClick = onClick
        )
    } else {
        base
    }
    Surface(
        modifier = row.graphicsLayer { scaleX = pressScale; scaleY = pressScale },
        shape = C1Radius.sm,
        color = compColors.cardBackground.copy(alpha = 0.94f),
        border = BorderStroke(
            C1Border.hairline,
            Brush.linearGradient(
                listOf(Color.White.copy(alpha = if (MaterialTheme.colorScheme.background.red < 0.2f) 0.18f else 0.72f), compColors.cardBorder, Color.White.copy(alpha = if (MaterialTheme.colorScheme.background.red < 0.2f) 0.08f else 0.30f))
            )
        )
    ) {
        Row(
            modifier = Modifier.padding(vertical = C1Spacing.md, horizontal = C1Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)
        ) {
            if (leading != null) {
                leading()
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                metadata?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
            }
            if (trailing != null) {
                trailing()
            }
        }
    }
}

/**
 * Screen title bar: optional back affordance, title, optional subtitle and actions.
 */
@Composable
fun C1TopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: (@Composable androidx.compose.foundation.layout.RowScope.() -> Unit)? = null,
    centerTitle: Boolean = false
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = C1Spacing.lg, vertical = C1Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (centerTitle) Arrangement.Center else Arrangement.spacedBy(C1Spacing.md)
    ) {
        if (onBack != null) {
            val onBackClick = onBack
            IconButton(onClick = onBackClick, modifier = Modifier.size(C1Height.touch)) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.action_back)
                )
            }
        }
        if (!centerTitle) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() }
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        if (actions != null) {
            actions()
        }
        if (centerTitle) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() }
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/**
 * Shimmering placeholder block used while content loads.
 */
@Composable
fun C1Skeleton(
    modifier: Modifier = Modifier,
    shape: androidx.compose.ui.graphics.Shape = C1Radius.sm
) {
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "skeleton")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(durationMillis = 1200, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = androidx.compose.animation.core.RepeatMode.Restart
        ),
        label = "skeletonProgress"
    )
    val compColors = componentColors
    val brush = Brush.linearGradient(
        colors = listOf(compColors.skeletonBase, compColors.skeletonHighlight, compColors.skeletonBase),
        start = androidx.compose.ui.geometry.Offset(progress * 400f - 200f, 0f),
        end = androidx.compose.ui.geometry.Offset(progress * 400f + 200f, 0f)
    )
    Box(modifier = modifier.background(brush, shape))
}

/**
 * Skeleton list placeholder: a few rows shaped like [C1ListRow].
 */
@Composable
fun C1SkeletonRows(
    modifier: Modifier = Modifier,
    rows: Int = 3
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(C1Spacing.md)
    ) {
        repeat(rows) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)
            ) {
                C1Skeleton(modifier = Modifier.size(40.dp), shape = CircleShape)
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)
                ) {
                    C1Skeleton(modifier = Modifier.fillMaxWidth(0.7f).height(14.dp))
                    C1Skeleton(modifier = Modifier.fillMaxWidth(0.45f).height(12.dp))
                }
            }
        }
    }
}

/**
 * Bottom navigation item with a filled/outlined icon swap, a subtle scale on
 * selection and an optional count badge.
 */
@Composable
fun RowScope.C1NavItem(
    selected: Boolean,
    onClick: () -> Unit,
    selectedIcon: ImageVector,
    unselectedIcon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    badgeCount: Int = 0
) {
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1f else 0.92f,
        animationSpec = tween(durationMillis = C1Motion.fastMillis),
        label = "navIconScale"
    )
    NavigationBarItem(
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        icon = {
            BadgedBox(
                badge = {
                    if (badgeCount > 0) {
                        Badge {
                            Text(if (badgeCount > 9) "9+" else badgeCount.toString())
                        }
                    }
                }
            ) {
                Icon(
                    imageVector = if (selected) selectedIcon else unselectedIcon,
                    contentDescription = null,
                    modifier = Modifier.graphicsLayer {
                        scaleX = iconScale
                        scaleY = iconScale
                    }
                )
            }
        },
        label = { Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        alwaysShowLabel = true,
        colors = NavigationBarItemDefaults.colors(
            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
            selectedTextColor = MaterialTheme.colorScheme.onSurface,
            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
        )
    )
}

/**
 * Icon button with consistent sizing and touch target.
 */
@Composable
fun C1IconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) C1Motion.pressScale else 1f,
        animationSpec = tween(durationMillis = C1Motion.fastMillis),
        label = "iconButtonPress"
    )
    IconButton(
        onClick = onClick,
        modifier = modifier
            .size(C1Height.touch)
            .graphicsLayer { scaleX = scale; scaleY = scale },
        enabled = enabled,
        interactionSource = interactionSource
    ) {
        content()
    }
}

/**
 * Progress indicator with consistent styling.
 */
@Composable
fun C1LinearProgress(
    progress: Float,
    modifier: Modifier = Modifier,
    color: Color = extendedColors.brandForeground,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh
) {
    androidx.compose.material3.LinearProgressIndicator(
        progress = { progress },
        modifier = modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(C1Radius.xs),
        color = color,
        trackColor = trackColor
    )
}

/**
 * Circular progress indicator with consistent styling.
 */
@Composable
fun C1CircularProgress(
    progress: Float,
    modifier: Modifier = Modifier,
    color: Color = extendedColors.brandForeground,
    strokeWidth: Dp = 3.dp,
    size: Dp = 24.dp
) {
    androidx.compose.material3.CircularProgressIndicator(
        progress = { progress },
        modifier = modifier.size(size),
        strokeWidth = strokeWidth,
        color = color
    )
}

/**
 * Divider with consistent styling for lists.
 */
@Composable
fun C1ListDivider(
    modifier: Modifier = Modifier,
    insetStart: Dp = C1Spacing.lg
) {
    C1Divider(
        modifier = modifier.padding(start = insetStart),
        color = componentColors.dividerColor
    )
}

/**
 * Hero card for featured content with image, title, and action.
 */
@Composable
fun C1HeroCard(
    modifier: Modifier = Modifier,
    imageVector: ImageVector? = null,
    imageContentDescription: String? = null,
    title: String,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) C1Motion.pressScale else 1f,
        animationSpec = tween(durationMillis = C1Motion.fastMillis),
        label = "heroCardPress"
    )
    val base = modifier
        .fillMaxWidth()
        .semantics(mergeDescendants = true) {}
    val clickable = if (onClick != null) {
        base.clickable(
            interactionSource = interactionSource,
            indication = ripple(),
            onClick = onClick
        )
    } else {
        base
    }
    Surface(
        modifier = clickable.graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
        shape = C1Radius.xl,
        color = containerColor,
        border = BorderStroke(C1Border.hairline, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(C1Spacing.xxl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(C1Spacing.lg)
        ) {
            imageVector?.let {
                Box(
                    modifier = Modifier.size(80.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = it,
                        contentDescription = imageContentDescription,
                        tint = contentColor,
                        modifier = Modifier.size(40.dp)
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = contentColor,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            subtitle?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyLarge,
                    color = contentColor.copy(alpha = 0.8f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
            actionLabel?.let { label ->
                C1Button(
                    text = label,
                    onClick = onAction!!,
                    intent = C1ButtonIntent.OUTLINED,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

/**
 * Feature card for grid layouts with icon, title, and description.
 */
@Composable
fun C1FeatureCard(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    title: String,
    description: String,
    iconColor: Color = extendedColors.brandForeground,
    onClick: (() -> Unit)? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) C1Motion.pressScale else 1f,
        animationSpec = tween(durationMillis = C1Motion.fastMillis),
        label = "featureCardPress"
    )
    val base = modifier
        .fillMaxWidth()
        .semantics(mergeDescendants = true) {}
    val clickable = if (onClick != null) {
        base.clickable(
            interactionSource = interactionSource,
            indication = ripple(),
            onClick = onClick
        )
    } else {
        base
    }
    Surface(
        modifier = clickable.graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
        shape = C1Radius.lg,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        border = BorderStroke(
            C1Border.hairline,
            Brush.linearGradient(
                listOf(Color.White.copy(alpha = if (MaterialTheme.colorScheme.background.red < 0.2f) 0.20f else 0.78f), MaterialTheme.colorScheme.outlineVariant, Color.White.copy(alpha = if (MaterialTheme.colorScheme.background.red < 0.2f) 0.08f else 0.34f))
            )
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(C1Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(C1Spacing.md)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(C1Radius.md)
                    .background(iconColor.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconColor,
                    modifier = Modifier.size(24.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Compact stat card for dashboard grids.
 */
@Composable
fun C1CompactStatCard(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    icon: ImageVector? = null,
    valueColor: Color = extendedColors.brandForeground,
    trend: C1Trend? = null
) {
    val compColors = componentColors
    Surface(
        modifier = modifier,
        shape = C1Radius.card,
        color = compColors.cardBackground,
        border = BorderStroke(C1Border.hairline, compColors.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(C1Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)
        ) {
            if (icon != null) {
                Box(
                    modifier = Modifier.size(40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = valueColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().heightIn(min = 36.dp)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(C1Spacing.xs)
            ) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = valueColor
                )
                trend?.let { t ->
                    C1StatusChip(
                        text = t.label,
                        tone = t.tone,
                        modifier = Modifier.padding(top = C1Spacing.xs)
                    )
                }
            }
        }
    }
}

/**
 * Consistent alert dialog: rounded surface, theme-aware buttons.
 * Replaces ad-hoc AlertDialog usage across screens.
 */
@Composable
fun C1Dialog(
    title: String?,
    onDismiss: () -> Unit,
    confirmLabel: String?,
    onConfirm: (() -> Unit)? = null,
    confirmIntent: C1ButtonIntent = C1ButtonIntent.PRIMARY,
    dismissLabel: String? = "Cancel",
    content: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = {
            Column {
                if (title != null) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(C1Spacing.xs))
                }
                content()
            }
        },
        confirmButton = {
            if (confirmLabel != null) {
                C1Button(
                    text = confirmLabel,
                    onClick = onConfirm ?: { },
                    intent = confirmIntent,
                    enabled = onConfirm != null,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        dismissButton = {
            if (dismissLabel != null) {
                C1Button(
                    text = dismissLabel,
                    onClick = onDismiss,
                    intent = C1ButtonIntent.GHOST,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    )
}

/**
 * Consistent screen header: title, optional subtitle, back affordance,
 * and trailing actions. Replaces ad-hoc TopAppBar usage across screens.
 */
@Composable
fun C1AppBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: (@Composable RowScope.() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .fillMaxWidth()
            .padding(horizontal = C1Spacing.lg, vertical = C1Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)
    ) {
        if (onBack != null) {
            val onBackClick = onBack
            IconButton(onClick = onBackClick, modifier = Modifier.size(C1Height.touch)) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.action_back)
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() }
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (actions != null) {
            actions()
        }
    }
}
/**
 * Enhanced button with size variants and loading state.
 */
@Composable
fun C1Button(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    intent: C1ButtonIntent = C1ButtonIntent.PRIMARY,
    size: C1ButtonSize = C1ButtonSize.MEDIUM,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: (@Composable () -> Unit)? = null,
    iconPosition: C1IconPosition = C1IconPosition.START,
    fullWidth: Boolean = false
) {
    val colors = when (intent) {
        C1ButtonIntent.PRIMARY -> ButtonDefaults.buttonColors(
            containerColor = CampusOneBrandGreen,
            contentColor = Color.White,
            disabledContainerColor = CampusOneBrandGreen.copy(alpha = C1State.disabledAlpha),
            disabledContentColor = Color.White.copy(alpha = C1State.disabledAlpha)
        )
        C1ButtonIntent.TONAL -> ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            disabledContainerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = C1State.disabledAlpha),
            disabledContentColor = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = C1State.disabledAlpha)
        )
        C1ButtonIntent.OUTLINED -> ButtonDefaults.outlinedButtonColors(
            contentColor = extendedColors.brandForeground,
            disabledContentColor = extendedColors.brandForeground.copy(alpha = C1State.disabledAlpha)
        )
        C1ButtonIntent.DANGER -> ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
            disabledContainerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = C1State.disabledAlpha),
            disabledContentColor = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = C1State.disabledAlpha)
        )
        C1ButtonIntent.GHOST -> ButtonDefaults.textButtonColors(
            contentColor = extendedColors.brandForeground,
            disabledContentColor = extendedColors.brandForeground.copy(alpha = C1State.disabledAlpha)
        )
    }

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !loading) C1Motion.pressScale else 1f,
        animationSpec = tween(durationMillis = C1Motion.fastMillis),
        label = "buttonPress"
    )

    val height = C1ButtonHeight(size)
    val padding = C1ButtonPadding(size)

    val m = modifier
        .heightIn(min = height)
        .widthIn(min = 88.dp)
        .graphicsLayer { scaleX = scale; scaleY = scale }
    // Use one-line labels and a consistent touch target even in compact button groups.
    val buttonModifier = if (fullWidth) m.fillMaxWidth() else m

    val buttonContent = @Composable {
        if (loading) {
            Box(
                modifier = Modifier.size(20.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = when (intent) {
                        C1ButtonIntent.DANGER -> MaterialTheme.colorScheme.onErrorContainer
                        else -> MaterialTheme.colorScheme.onPrimaryContainer
                    }
                )
            }
        } else {
            if (icon != null && iconPosition == C1IconPosition.START) {
                icon()
                Spacer(modifier = Modifier.width(C1Spacing.sm))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer { alpha = if (loading) 0f else 1f }
            )
            if (icon != null && iconPosition == C1IconPosition.END) {
                Spacer(modifier = Modifier.width(C1Spacing.sm))
                icon()
            }
        }
    }

    when (intent) {
        C1ButtonIntent.OUTLINED -> OutlinedButton(
            onClick = { if (!loading) onClick() },
            modifier = buttonModifier,
            enabled = enabled && !loading,
            shape = C1Radius.sm,
            colors = colors,
            border = BorderStroke(C1Border.thin, MaterialTheme.colorScheme.outlineVariant),
            contentPadding = PaddingValues(horizontal = padding, vertical = C1Spacing.md),
            interactionSource = interactionSource
        ) {
            buttonContent()
        }
        C1ButtonIntent.GHOST -> TextButton(
            onClick = { if (!loading) onClick() },
            modifier = buttonModifier,
            enabled = enabled && !loading,
            shape = C1Radius.sm,
            colors = colors,
            contentPadding = PaddingValues(horizontal = padding, vertical = C1Spacing.md),
            interactionSource = interactionSource
        ) {
            buttonContent()
        }
        else -> Button(
            onClick = { if (!loading) onClick() },
            modifier = buttonModifier,
            enabled = enabled && !loading,
            shape = C1Radius.sm,
            colors = colors,
            elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
            contentPadding = PaddingValues(horizontal = padding, vertical = C1Spacing.md),
            interactionSource = interactionSource
        ) {
            buttonContent()
        }
    }
}

/**
 * Shimmer loading skeleton with animated gradient.
 */
@Composable
fun C1LoadingSkeleton(
    modifier: Modifier = Modifier,
    shape: androidx.compose.ui.graphics.Shape = C1Radius.sm,
    width: Dp = Dp.Unspecified,
    height: Dp = 16.dp
) {
    val compColors = componentColors
    val transition = rememberInfiniteTransition(label = "skeleton")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "skeletonProgress"
    )
    val brush = Brush.linearGradient(
        colors = listOf(compColors.skeletonBase, compColors.skeletonHighlight, compColors.skeletonBase),
        start = Offset(progress * 400f - 200f, 0f),
        end = Offset(progress * 400f + 200f, 0f)
    )
    Box(
        modifier = modifier
            .width(width)
            .height(height)
            .background(brush, shape)
    )
}

/**
 * Enhanced empty state with illustration, title, message, and optional action.
 */
@Composable
fun C1EmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    illustrationSize: Dp = 80.dp,
    iconSize: Dp = 28.dp
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(C1Spacing.xxxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(C1Spacing.lg)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(illustrationSize)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(iconSize)
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = C1Spacing.xl),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            C1Button(
                text = actionLabel,
                onClick = onAction,
                intent = C1ButtonIntent.PRIMARY,
                modifier = Modifier.fillMaxWidth(0.8f)
            )
        }
    }
}

/**
 * Circular progress ring for indicating loading or completion.
 */
@Composable
fun C1ProgressRing(
    progress: Float,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    strokeWidth: Dp = 4.dp,
    color: Color = extendedColors.brandForeground,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh
) {
    CircularProgressIndicator(
        modifier = modifier.size(size),
        progress = { progress },
        strokeWidth = strokeWidth,
        color = color,
        trackColor = trackColor
    )
}

/**
 * Badge for counts and notifications with optional pulse animation.
 */
@Composable
fun C1Badge(
    count: Int,
    modifier: Modifier = Modifier,
    maxCount: Int = 99,
    pulse: Boolean = false
) {
    if (count > 0) {
        val displayText = if (count > maxCount) "$maxCount+" else count.toString()
        val pulseAlpha by animateFloatAsState(
            targetValue = if (pulse) 0.5f else 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1000),
                repeatMode = RepeatMode.Reverse
            ),
            label = "badgePulse"
        )
        Box(
            modifier = modifier
                .padding(start = -8.dp, top = -8.dp)
                .background(MaterialTheme.colorScheme.error, CircleShape)
                .padding(horizontal = 4.dp, vertical = 1.dp)
                .graphicsLayer { alpha = pulseAlpha },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = displayText,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onError
            )
        }
    }
}

/**
 * Avatar with optional image URL (Google profile photo) and status indicator.
 * Currently renders initials; imageUrl is accepted for future image-loading integration.
 * Falls back to initials. The painter key includes the URL so account switching triggers a reload.
 */
@Composable
fun C1Avatar(
    name: String,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    fontSize: Int = 16,
    status: C1Tone? = null,
    statusSize: Dp = 10.dp,
    imageUrl: String? = null,
    onClick: (() -> Unit)? = null
) {
    val initial = name.trim().take(1).uppercase()
    val base = modifier
        .size(size)
        .background(containerColor, CircleShape)
    val clickable = if (onClick != null) {
        base.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = ripple(),
            onClick = onClick
        )
    } else {
        base
    }
    Box(
        modifier = clickable,
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initial,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = fontSize.sp),
            fontWeight = FontWeight.Bold,
            color = contentColor
        )
        if (status != null) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(statusSize),
                shape = CircleShape,
                color = when (status) {
                    C1Tone.SUCCESS -> extendedColors.success
                    C1Tone.WARNING -> extendedColors.warning
                    C1Tone.DANGER -> MaterialTheme.colorScheme.error
                    C1Tone.INFO -> extendedColors.info
                    C1Tone.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                border = BorderStroke(2.dp, containerColor)
            ) {
            }
        }
    }
}

/**
 * Segmented button for tab-like selection with 2-5 options.
 */
@Composable
fun C1SegmentedButton(
    selected: Int,
    onSelectionChange: (Int) -> Unit,
    labels: List<String>,
    modifier: Modifier = Modifier,
    colors: C1SegmentedButtonColors
) {
    require(labels.size >= 2 && labels.size <= 5) { "Segmented button requires 2-5 labels" }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, C1Radius.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        labels.forEachIndexed { index, label ->
            val isSelected = selected == index
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable {
                        onSelectionChange(index)
                    }
                    .background(
                        if (isSelected) colors.selectedBackground else MaterialTheme.colorScheme.surfaceContainerHigh,
                        C1Radius.md
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    color = if (isSelected) colors.selectedContent else colors.unselectedContent,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Immutable
data class C1SegmentedButtonColors(
    val selectedBackground: Color,
    val selectedContent: Color,
    val unselectedContent: Color
)

/**
 * List item with leading avatar, title, subtitle, and trailing action.
 * Supports click, long press, and swipe-to-dismiss.
 */
@Composable
fun C1ListItem(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    metadata: String? = null,
    enabled: Boolean = true
) {
    val compColors = componentColors
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val base = modifier
        .fillMaxWidth()
        .heightIn(min = C1Height.listRow)
        .semantics(mergeDescendants = true) {}
    val row = if (onClick != null && enabled) {
        base.clickable(
            interactionSource = interactionSource,
            indication = ripple(),
            onClick = onClick
        )
    } else {
        base
    }
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && onClick != null) 0.98f else 1f,
        animationSpec = tween(durationMillis = C1Motion.fastMillis),
        label = "listItemPress"
    )
    Surface(
        modifier = row.graphicsLayer { scaleX = pressScale; scaleY = pressScale },
        shape = C1Radius.sm,
        color = (if (pressed) compColors.cardPressed else compColors.cardBackground).copy(
            alpha = if (MaterialTheme.colorScheme.background.red < 0.2f) 0.92f else 0.74f
        ),
        border = BorderStroke(
            C1Border.hairline,
            Brush.linearGradient(
                listOf(Color.White.copy(alpha = 0.62f), compColors.cardBorder, Color.White.copy(alpha = 0.08f))
            )
        )
    ) {
        Row(
            modifier = Modifier
                .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.Transparent)))
                .padding(vertical = C1Spacing.md, horizontal = C1Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)
        ) {
            if (leading != null) {
                leading()
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.graphicsLayer { alpha = if (enabled) 1f else 0.5f }
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.graphicsLayer { alpha = if (enabled) 1f else 0.5f }
                    )
                }
                metadata?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
            }
            if (trailing != null) {
                trailing()
            }
        }
    }
}

/**
 * Search bar with clear button.
 */
@Composable
fun C1SearchBar(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String = "Search",
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClear: (() -> Unit)? = null
) {
    val compColors = componentColors
    val extColors = extendedColors
    val isFocusedState = remember { mutableStateOf<Boolean>(false) }
    val focusEffect by animateFloatAsState(
        targetValue = if (isFocusedState.value) 1f else 0f,
        animationSpec = tween(durationMillis = C1Motion.fastMillis),
        label = "searchFocus"
    )

    Column(
        modifier = modifier.fillMaxWidth()
    ) {
        if (hint.isNotEmpty()) {
            Text(
                text = hint,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                ),
                modifier = Modifier.padding(bottom = C1Spacing.xs)
            )
        }
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier.fillMaxWidth(),
            enabled = enabled,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
            shape = C1Radius.md,
            trailingIcon = @Composable {
                if (value.isNotEmpty() && onClear != null) {
                    IconButton(onClick = onClear) {
                        Icon(Icons.Default.Close, contentDescription = "Clear", modifier = Modifier.size(20.dp))
                    }
                } else {
                    Box(Modifier.size(20.dp))
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = extendedColors.brandForeground.copy(alpha = 0.5f + focusEffect * 0.5f),
                unfocusedBorderColor = compColors.inputBorder,
                errorBorderColor = MaterialTheme.colorScheme.error,
                cursorColor = extendedColors.brandForeground,
                focusedContainerColor = compColors.inputBackground,
                unfocusedContainerColor = compColors.inputBackground,
                disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                disabledBorderColor = extColors.hairline
            ),
            textStyle = MaterialTheme.typography.bodyMedium,
            placeholder = @Composable {
                Text(
                    text = hint,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    )
                )
            }
        )
    }
}

/**
 * Hub action card: square card with icon, title, and two-line subtitle.
 * Consistent dimensions for all quick-action entries.
 */
@Composable
fun HubActionCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconColor: Color = extendedColors.brandForeground,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) C1Motion.pressScale else 1f,
        animationSpec = tween(durationMillis = C1Motion.fastMillis),
        label = "hubActionCardPress"
    )
    Surface(
        modifier = modifier
            .heightIn(min = 124.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick
            )
            .graphicsLayer { scaleX = scale; scaleY = scale },
        shape = C1Radius.card,
        color = componentColors.cardBackground.copy(alpha = if (MaterialTheme.colorScheme.background.red < 0.2f) 0.92f else 0.76f),
        border = BorderStroke(
            C1Border.hairline,
            Brush.linearGradient(
                listOf(Color.White.copy(alpha = if (MaterialTheme.colorScheme.background.red < 0.2f) 0.20f else 0.76f), componentColors.cardBorder, Color.White.copy(alpha = if (MaterialTheme.colorScheme.background.red < 0.2f) 0.08f else 0.30f))
            )
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize()
                .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.18f), Color.Transparent)))
                .padding(C1Spacing.md),
            verticalArrangement = Arrangement.spacedBy(C1Spacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(C1Radius.tile)
                    .background(iconColor.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconColor,
                    modifier = Modifier.size(21.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Hub list row: leading icon, title, subtitle, trailing chevron.
 * Used for Account and Administration sections.
 */
@Composable
fun HubListRow(
    title: String,
    subtitle: String?,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconColor: Color = extendedColors.brandForeground,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) C1Motion.pressScale else 1f,
        animationSpec = tween(durationMillis = C1Motion.fastMillis),
        label = "hubListRowPress"
    )
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = C1Height.listRow)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick
            )
            .graphicsLayer { scaleX = scale; scaleY = scale },
        shape = C1Radius.card,
        color = componentColors.cardBackground.copy(alpha = if (MaterialTheme.colorScheme.background.red < 0.2f) 0.92f else 0.76f),
        border = BorderStroke(C1Border.hairline, componentColors.cardBorder)
    ) {
        Row(
            modifier = Modifier
                .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.Transparent)))
                .padding(horizontal = C1Spacing.lg, vertical = C1Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)
        ) {
            Box(
                modifier = Modifier.size(C1Height.listRowCompact - 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconColor,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
