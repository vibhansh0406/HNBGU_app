package `in`.campusone.app.ui.components

import androidx.compose.material.icons.filled.Info
import androidx.lifecycle.repeatOnLifecycle
import `in`.campusone.app.ui.theme.C1Depth
import `in`.campusone.app.ui.theme.c1Depth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import `in`.campusone.app.ui.motion.magneticHover
import `in`.campusone.app.ui.motion.LocalReducedMotion
import `in`.campusone.app.ui.motion.pressScale
import `in`.campusone.app.ui.motion.shimmer
import `in`.campusone.app.ui.motion.toggleSquash
import androidx.compose.animation.core.snap
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.geometry.Offset
import coil.compose.SubcomposeAsyncImage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import `in`.campusone.app.R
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
import `in`.campusone.app.ui.theme.c1FocusRing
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
    compact: Boolean = false,
    role: Role = Role.Checkbox,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null
) {
    val compColors = componentColors
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .heightIn(min = C1Height.touch)
            .widthIn(min = C1Height.touch)
            .c1FocusRing(C1Radius.pill)
            .pressScale(interaction, pressedScale = 0.96f)
            .toggleSquash(selected)
            .clip(C1Radius.pill)
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = ripple(),
                role = role,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.heightIn(min = C1Height.chip),
            shape = C1Radius.pill,
            color = if (selected) compColors.chipBackgroundSelected else compColors.chipBackground,
            border = BorderStroke(
                C1Border.hairline,
                if (selected) compColors.chipBorderSelected else compColors.chipBorder
            )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = if (compact) C1Spacing.sm else C1Spacing.md, vertical = C1Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(C1Spacing.xs)
            ) {
                leadingIcon?.invoke()
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (compact || selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) {
                        compColors.chipContentSelected
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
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
    val interaction = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .heightIn(min = C1Height.chip)
            .pressScale(interaction, pressedScale = 0.96f)
            .toggleSquash(selected),
        shape = C1Radius.pill,
        color = if (selected) compColors.chipBackgroundSelected else compColors.chipBackground,
        border = BorderStroke(
            C1Border.hairline,
            if (selected) compColors.chipBorderSelected else compColors.chipBorder
        ),
        interactionSource = interaction,
        onClick = onClick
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
                color = if (selected) compColors.chipContentSelected else MaterialTheme.colorScheme.onSurfaceVariant,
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
    val interaction = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .size(C1Height.touch)
            .aspectRatio(1f)
            .pressScale(interaction, pressedScale = 0.94f)
            .toggleSquash(selected),
        shape = C1Radius.circle,
        color = if (selected) compColors.chipBackgroundSelected else compColors.chipBackground,
        border = BorderStroke(
            C1Border.hairline,
            if (selected) compColors.chipBorderSelected else compColors.chipBorder
        ),
        interactionSource = interaction,
        onClick = onClick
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
    val headerText: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() }
            )
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    if (actionLabel == null || onAction == null) {
        Box(modifier.fillMaxWidth()) { headerText() }
    } else {
        val action: @Composable () -> Unit = {
            TextButton(onClick = onAction, modifier = Modifier.heightIn(min = C1Height.touch)) {
                Text(actionLabel, style = MaterialTheme.typography.labelLarge)
            }
        }
        BoxWithConstraints(modifier.fillMaxWidth()) {
            if (maxWidth < 300.dp || androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.2f) {
                Column {
                    headerText()
                    action()
                }
            } else {
                val actionWidth = maxWidth * 0.45f
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { headerText() }
                    Box(Modifier.widthIn(max = actionWidth)) { action() }
                }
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
        color = compColors.cardBackground,
        border = BorderStroke(C1Border.hairline, compColors.cardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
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
                        fontWeight = FontWeight.SemiBold,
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
                TextButton(onClick = onAction ?: {}) {
                    Text(label, style = MaterialTheme.typography.labelLarge, color = fg)
                }
            }
            if (dismissible) {
                IconButton(onClick = onDismiss ?: {}) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_dismiss), tint = fg, modifier = Modifier.size(18.dp))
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
    retryLabel: String? = null,
    onRetry: (() -> Unit)? = null,
    compact: Boolean = false
) {
    if (compact) {
        // Inline variant: a failed section should not take over the screen.
        Row(
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = C1Spacing.lg, horizontal = C1Spacing.xs),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .background(MaterialTheme.colorScheme.errorContainer, CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Filled.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (onRetry != null) {
                    TextButton(
                        onClick = onRetry,
                        modifier = Modifier.heightIn(min = C1Height.touch)
                    ) {
                        Text(
                            text = retryLabel ?: stringResource(R.string.action_retry),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
        return
    }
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
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = C1Spacing.xl),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        if (onRetry != null) {
            C1Button(
                text = retryLabel ?: stringResource(R.string.action_retry),
                onClick = onRetry,
                intent = C1ButtonIntent.TONAL,
                modifier = Modifier.fillMaxWidth(0.8f)
            )
        }
    }
}

/**
 * Content surface: hairline border plus a soft palette-tinted depth ([C1Depth]), optional press feedback.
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
    depth: C1Depth = C1Depth.Raised,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val shape = C1Radius.card
    val edge = BorderStroke(C1Border.hairline, borderColor)
    val base = modifier
        .fillMaxWidth()
        .let {
            if (onClick != null) {
                it.heightIn(min = C1Height.touch).c1FocusRing(shape).semantics(mergeDescendants = true) {}
            } else {
                it
            }
        }
    val clickable = if (onClick != null) {
        base.pressScale(interactionSource)
            .c1Depth(shape, if (elevation > 0.dp) C1Depth.Flat else depth)
            .clip(shape)
            .clickable(interactionSource = interactionSource, indication = ripple(), role = Role.Button, onClick = onClick)
    } else {
        base.c1Depth(shape, if (elevation > 0.dp) C1Depth.Flat else depth)
    }
    Surface(
        modifier = clickable,
        shape = shape,
        color = containerColor,
        border = edge,
        shadowElevation = elevation
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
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
        targetValue = if (pressed && !LocalReducedMotion.current) C1Motion.pressScale else 1f,
        animationSpec = if (LocalReducedMotion.current) snap() else tween(C1Motion.fastMillis),
        label = "elevatedCardPress"
    )
    val base = modifier
        .fillMaxWidth()
        .semantics(mergeDescendants = true) {}
    val clickable = if (onClick != null) {
        base.clickable(
            interactionSource = interactionSource,
            indication = ripple(),
            role = Role.Button,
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
        color = containerColor,
        shadowElevation = C1Elevation.level2,
        border = BorderStroke(C1Border.hairline, compColors.surfaceElevatedBorder)
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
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
    val base = modifier
        .fillMaxWidth()
        .heightIn(min = C1Height.listRow)
        .let { if (onClick != null) it.c1FocusRing(C1Radius.sm) else it }
        .semantics(mergeDescendants = true) {}
    val row = if (onClick != null) {
        base.clickable(
            interactionSource = interactionSource,
            indication = ripple(),
            role = Role.Button,
            onClick = onClick
        )
    } else {
        base
    }
    Surface(
        modifier = row,
        shape = C1Radius.sm,
        color = compColors.cardBackground,
        border = BorderStroke(C1Border.hairline, compColors.cardBorder)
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
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                metadata?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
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
    Box(modifier = modifier.shimmer(shape))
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
        animationSpec = if (LocalReducedMotion.current) snap() else tween(C1Motion.fastMillis),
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
        targetValue = if (pressed && enabled && !LocalReducedMotion.current) C1Motion.pressScale else 1f,
        animationSpec = if (LocalReducedMotion.current) snap() else tween(C1Motion.fastMillis),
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
        targetValue = if (pressed && !LocalReducedMotion.current) C1Motion.pressScale else 1f,
        animationSpec = if (LocalReducedMotion.current) snap() else tween(C1Motion.fastMillis),
        label = "heroCardPress"
    )
    val base = modifier
        .fillMaxWidth()
        .semantics(mergeDescendants = true) {}
    val clickable = if (onClick != null) {
        base.clickable(
            interactionSource = interactionSource,
            indication = ripple(),
            role = Role.Button,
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
                fontWeight = FontWeight.SemiBold,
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
                    onClick = onAction ?: {},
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
        targetValue = if (pressed && !LocalReducedMotion.current) C1Motion.pressScale else 1f,
        animationSpec = if (LocalReducedMotion.current) snap() else tween(C1Motion.fastMillis),
        label = "featureCardPress"
    )
    val base = modifier
        .fillMaxWidth()
        .semantics(mergeDescendants = true) {}
    val clickable = if (onClick != null) {
        base.clickable(
            interactionSource = interactionSource,
            indication = ripple(),
            role = Role.Button,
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
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(C1Border.hairline, MaterialTheme.colorScheme.outlineVariant)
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
                fontWeight = FontWeight.SemiBold,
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
                    fontWeight = FontWeight.SemiBold,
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
    dismissLabel: String? = stringResource(R.string.action_cancel),
    content: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    confirmHoldMillis: Int? = null
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        text = {
            Column {
                if (title != null) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.height(C1Spacing.xs))
                }
                content()
            }
        },
        confirmButton = {
            if (confirmLabel != null) {
                if (confirmHoldMillis != null && confirmIntent == C1ButtonIntent.DANGER) {
                    C1HoldToConfirmButton(
                        text = confirmLabel,
                        onConfirm = onConfirm ?: { },
                        enabled = onConfirm != null,
                        holdMillis = confirmHoldMillis,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    C1Button(
                        text = confirmLabel,
                        onClick = onConfirm ?: { },
                        intent = confirmIntent,
                        enabled = onConfirm != null,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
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
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            disabledContainerColor = MaterialTheme.colorScheme.primary.copy(
                alpha = if (loading) 1f else C1State.disabledAlpha
            ),
            disabledContentColor = MaterialTheme.colorScheme.onPrimary.copy(
                alpha = if (loading) 1f else C1State.disabledAlpha
            )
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

    val height = C1ButtonHeight(size)
    val padding = C1ButtonPadding(size)
    // Wide form actions align with their input fields. Inline actions keep a smaller silhouette.
    val outline = if (fullWidth) C1Radius.control else C1Radius.pill

    val m = modifier
        .heightIn(min = height)
        .widthIn(min = 88.dp)
        .c1FocusRing(outline)
        .pressScale(interactionSource)
        .then(if (!fullWidth && intent == C1ButtonIntent.PRIMARY) Modifier.magneticHover() else Modifier)
    val buttonModifier = if (fullWidth) m.fillMaxWidth() else m

    val reduced = LocalReducedMotion.current
    val pending = stringResource(R.string.adm_loading)
    val labelAlpha by animateFloatAsState(
        targetValue = if (loading) 0f else 1f,
        animationSpec = if (reduced) snap() else tween(C1Motion.fastMillis),
        label = "buttonLabel"
    )
    // Keep the label measured and accessible throughout an operation.
    val buttonContent: @Composable () -> Unit = {
        Box(
            modifier = Modifier.semantics(mergeDescendants = true) {
                if (loading) {
                    stateDescription = pending
                    liveRegion = LiveRegionMode.Polite
                }
            },
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier.graphicsLayer { alpha = labelAlpha },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)
            ) {
                if (iconPosition == C1IconPosition.START) icon?.invoke()
                Text(
                    text = text, style = MaterialTheme.typography.labelLarge,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (iconPosition == C1IconPosition.END) icon?.invoke()
            }
            if (loading && !reduced) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp).graphicsLayer { alpha = 1f - labelAlpha },
                    strokeWidth = 2.dp,
                    color = when (intent) {
                        C1ButtonIntent.PRIMARY -> MaterialTheme.colorScheme.onPrimary
                        C1ButtonIntent.DANGER -> MaterialTheme.colorScheme.onErrorContainer
                        else -> MaterialTheme.colorScheme.primary
                    }
                )
            } else if (loading) {
                Text(pending, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
            }
        }
    }

    when (intent) {
        C1ButtonIntent.OUTLINED -> OutlinedButton(
            onClick = { if (!loading) onClick() },
            modifier = buttonModifier,
            enabled = enabled && !loading,
            shape = outline,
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
            shape = outline,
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
            shape = outline,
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
    Box(modifier = modifier.width(width).height(height).shimmer(shape))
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
    iconSize: Dp = 28.dp,
    compact: Boolean = false
) {
    if (compact) {
        // Inline variant for empty sections inside a scrolling list: the state
        // should read as one more row, not consume a screen.
        Row(
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = C1Spacing.lg, horizontal = C1Spacing.xs),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)
        ) {
            C1EmptyIllustration(icon = icon, size = 56.dp)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (actionLabel != null && onAction != null) {
                    TextButton(
                        onClick = onAction,
                        modifier = Modifier.heightIn(min = C1Height.touch)
                    ) {
                        Text(
                            text = actionLabel,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        return
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(C1Spacing.xxxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(C1Spacing.lg)
    ) {
        C1EmptyIllustration(icon = icon, size = minOf(illustrationSize, 56.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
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
            targetValue = if (pulse && !LocalReducedMotion.current) 0.88f else 1f,
            animationSpec = if (LocalReducedMotion.current) snap() else tween(C1Motion.fastMillis),
            label = "badgeEmphasis"
        )
        Box(
            modifier = modifier
                .offset(x = (-8).dp, y = (-8).dp)
                .background(MaterialTheme.colorScheme.error, CircleShape)
                .padding(horizontal = 4.dp, vertical = 1.dp)
                .graphicsLayer { alpha = pulseAlpha },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = displayText,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onError
            )
        }
    }
}

/**
 * Avatar with optional image URL (Google profile photo) and status indicator.
 * Shows the remote image when available and falls back to initials while loading,
 * on failure, or when no URL is set.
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
            role = Role.Button,
            onClick = onClick
        )
    } else {
        base
    }
    Box(
        modifier = clickable,
        contentAlignment = Alignment.Center
    ) {
        if (imageUrl.isNullOrBlank()) {
            AvatarInitials(initial = initial, fontSize = fontSize, contentColor = contentColor)
        } else {
            SubcomposeAsyncImage(
                model = imageUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape),
                loading = {
                    AvatarInitials(initial = initial, fontSize = fontSize, contentColor = contentColor)
                },
                error = {
                    AvatarInitials(initial = initial, fontSize = fontSize, contentColor = contentColor)
                }
            )
        }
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

@Composable
private fun AvatarInitials(
    initial: String,
    fontSize: Int,
    contentColor: Color
) {
    if (initial.isEmpty()) {
        Icon(
            imageVector = Icons.Default.Person,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size((fontSize + 6).dp)
        )
    } else {
        Text(
            text = initial,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = fontSize.sp),
            fontWeight = FontWeight.SemiBold,
            color = contentColor
        )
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
    require(labels.size in 2..5)
    val indicator by animateFloatAsState(
        targetValue = selected.toFloat(),
        animationSpec = if (LocalReducedMotion.current) snap() else tween(C1Motion.normalMillis, easing = C1Motion.emphasizedEasing),
        label = "selection"
    )
    Row(
        modifier = modifier
            .fillMaxWidth().selectableGroup()
            .background(MaterialTheme.colorScheme.surfaceVariant, C1Radius.md)
            .padding(C1Spacing.xs)
            .drawBehind {
                val w = size.width / labels.size
                val x = if (layoutDirection == LayoutDirection.Rtl) labels.lastIndex - indicator else indicator
                drawRoundRect(
                    color = colors.selectedBackground, topLeft = Offset(x * w, 0f),
                    size = Size(w, size.height), cornerRadius = CornerRadius(12.dp.toPx())
                )
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        labels.forEachIndexed { index, label ->
            val isSelected = selected == index
            Box(
                modifier = Modifier.weight(1f).heightIn(min = C1Height.touch)
                    .c1FocusRing(C1Radius.control).clip(C1Radius.control)
                    .selectable(selected = isSelected, role = Role.RadioButton) { onSelectionChange(index) }
                    .padding(horizontal = C1Spacing.xs, vertical = C1Spacing.sm),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center,
                    color = if (isSelected) colors.selectedContent else colors.unselectedContent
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
            role = Role.Button,
            onClick = onClick
        )
    } else {
        base
    }
    Surface(
        modifier = row,
        shape = C1Radius.sm,
        color = if (pressed) compColors.cardPressed else compColors.cardBackground,
        border = BorderStroke(C1Border.hairline, compColors.cardBorder)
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
    hint: String = stringResource(R.string.action_search),
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    clearLabel: String = stringResource(R.string.action_clear),
    onClear: (() -> Unit)? = null
) {
    val compColors = componentColors
    val extColors = extendedColors
    val reducedMotion = LocalReducedMotion.current
    val isFocusedState = remember { mutableStateOf<Boolean>(false) }
    val focusEffect by animateFloatAsState(
        targetValue = if (isFocusedState.value) 1f else 0f,
        animationSpec = if (reducedMotion) snap() else tween(durationMillis = C1Motion.fastMillis),
        label = "searchFocus"
    )

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { isFocusedState.value = it.isFocused }
            .graphicsLayer {
                val expand = if (reducedMotion) 1f else 0.985f + focusEffect * 0.015f
                scaleX = expand
                transformOrigin = TransformOrigin(0f, 0.5f)
            },
        enabled = enabled,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
        shape = C1Radius.md,
        leadingIcon = {
            Icon(
                Icons.Default.Search,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        trailingIcon = @Composable {
            if (value.isNotEmpty() && onClear != null) {
                IconButton(onClick = onClear) {
                    Icon(Icons.Default.Close, contentDescription = clearLabel, modifier = Modifier.size(20.dp))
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
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
        }
    )
}

/**
 * Quiet "last updated" line for data screens. Falls back to the saved-on-device
 * message when this install has never completed a server sync.
 */
@Composable
fun C1FreshnessNote(
    updatedAtMillis: Long,
    modifier: Modifier = Modifier
) {
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val now = remember(owner, updatedAtMillis) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(owner, updatedAtMillis) {
        if (updatedAtMillis <= 0L) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            while (true) {
                val clock = System.currentTimeMillis()
                now.longValue = clock
                val age = (clock - updatedAtMillis).coerceAtLeast(0L)
                val unit = when {
                    age < 3_600_000L -> 60_000L
                    age < 86_400_000L -> 3_600_000L
                    else -> 86_400_000L
                }
                kotlinx.coroutines.delay(unit - age % unit)
            }
        }
    }
    val label = when {
        updatedAtMillis <= 0L -> stringResource(R.string.saved_on_device)
        else -> {
            val diff = (now.longValue - updatedAtMillis).coerceAtLeast(0L)
            val minutes = (diff / 60_000L).toInt()
            val hours = (diff / 3_600_000L).toInt()
            val days = (diff / 86_400_000L).toInt()
            when {
                minutes < 1 -> stringResource(R.string.sync_updated_just_now)
                minutes < 60 -> pluralStringResource(R.plurals.sync_updated_minutes_ago, minutes, minutes)
                hours < 24 -> pluralStringResource(R.plurals.sync_updated_hours_ago, hours, hours)
                days < 7 -> pluralStringResource(R.plurals.sync_updated_days_ago, days, days)
                else -> stringResource(
                    R.string.sync_updated_on,
                    SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(updatedAtMillis))
                )
            }
        }
    }
    Row(
        modifier = modifier.semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(C1Spacing.xs)
    ) {
        Icon(
            imageVector = if (updatedAtMillis > 0L) Icons.Default.CloudDone else Icons.Default.Info,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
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
        targetValue = if (pressed && !LocalReducedMotion.current) C1Motion.pressScale else 1f,
        animationSpec = if (LocalReducedMotion.current) snap() else tween(C1Motion.fastMillis),
        label = "hubActionCardPress"
    )
    Surface(
        modifier = modifier
            .heightIn(min = 124.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                role = Role.Button,
                onClick = onClick
            )
            .graphicsLayer { scaleX = scale; scaleY = scale },
        shape = C1Radius.card,
        color = componentColors.cardBackground,
        border = BorderStroke(C1Border.hairline, componentColors.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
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
                fontWeight = FontWeight.SemiBold,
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
        targetValue = if (pressed && !LocalReducedMotion.current) C1Motion.pressScale else 1f,
        animationSpec = if (LocalReducedMotion.current) snap() else tween(C1Motion.fastMillis),
        label = "hubListRowPress"
    )
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = C1Height.listRow)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                role = Role.Button,
                onClick = onClick
            )
            .graphicsLayer { scaleX = scale; scaleY = scale },
        shape = C1Radius.card,
        color = componentColors.cardBackground,
        border = BorderStroke(C1Border.hairline, componentColors.cardBorder)
    ) {
        Row(
            modifier = Modifier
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
                    fontWeight = FontWeight.SemiBold,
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
