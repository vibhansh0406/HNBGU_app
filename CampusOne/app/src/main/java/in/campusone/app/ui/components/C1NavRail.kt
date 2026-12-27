package `in`.campusone.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import `in`.campusone.app.R
import `in`.campusone.app.ui.motion.C1Springs
import `in`.campusone.app.ui.motion.LocalReducedMotion
import `in`.campusone.app.ui.motion.pressScale
import `in`.campusone.app.ui.motion.rememberC1Haptics
import `in`.campusone.app.ui.theme.C1Radius
import `in`.campusone.app.ui.theme.CampusOneBrandGreen

private val RailWidth = 88.dp
private val RailPillWidth = 56.dp
private val RailPillHeight = 32.dp
private val RailSlotTopPadding = 4.dp

/**
 * Side navigation for tablets and foldables (>= 600dp). Same destinations, same pill
 * language as [C1BottomBar]; the thumb-reach bottom bar stays on phones.
 */
@Composable
fun C1NavRail(
    destinations: List<C1NavDestination>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    searchLabel: String? = null,
    onSearch: (() -> Unit)? = null
) {
    val haptics = rememberC1Haptics()
    val reducedMotion = LocalReducedMotion.current
    val density = LocalDensity.current
    var slotHeightPx by remember { mutableIntStateOf(0) }
    val lastIndex = destinations.lastIndex.coerceAtLeast(0)
    val pillY by animateDpAsState(
        targetValue = if (slotHeightPx == 0) 0.dp else with(density) {
            (slotHeightPx * selectedIndex.coerceIn(0, lastIndex)).toDp()
        },
        animationSpec = if (reducedMotion) snap() else C1Springs.snappy(),
        label = "railPillY"
    )
    Surface(
        modifier = modifier
            .fillMaxHeight()
            .width(RailWidth),
        color = MaterialTheme.colorScheme.surface
    ) {
        Box(modifier = Modifier.fillMaxHeight()) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(C1Radius.tile)
                        .background(CampusOneBrandGreen),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_campusone_c_mark),
                        contentDescription = "CampusOne",
                        modifier = Modifier.size(26.dp),
                        colorFilter = ColorFilter.tint(Color.White)
                    )
                }
                Spacer(Modifier.height(20.dp))
                if (onSearch != null && searchLabel != null) {
                    RailSlot(
                        destination = C1NavDestination(Icons.Default.Search, Icons.Default.Search, searchLabel),
                        selected = false,
                        isTab = false,
                        onClick = {
                            haptics.tick()
                            onSearch()
                        }
                    )
                    Spacer(Modifier.height(8.dp))
                }
                Box(modifier = Modifier.fillMaxWidth()) {
                    if (destinations.isNotEmpty() && slotHeightPx > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .offset(y = pillY + RailSlotTopPadding)
                                .size(RailPillWidth, RailPillHeight)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer)
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        destinations.forEachIndexed { index, destination ->
                            RailSlot(
                                destination = destination,
                                selected = index == selectedIndex,
                                isTab = true,
                                modifier = if (index == 0) {
                                    Modifier.onSizeChanged { slotHeightPx = it.height }
                                } else {
                                    Modifier
                                },
                                onClick = {
                                    if (index != selectedIndex) {
                                        haptics.tick()
                                        onSelect(index)
                                    }
                                }
                            )
                        }
                    }
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(1.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant)
            )
        }
    }
}

@Composable
private fun RailSlot(
    destination: C1NavDestination,
    selected: Boolean,
    isTab: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val interaction = remember { MutableInteractionSource() }
    val tint by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = if (reducedMotion) snap() else tween(160),
        label = "railTint"
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .pressScale(interaction, pressedScale = 0.94f)
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = null,
                role = if (isTab) Role.Tab else Role.Button,
                onClick = onClick
            ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(RailPillWidth, RailPillHeight),
            contentAlignment = Alignment.Center
        ) {
            BadgedBox(
                badge = {
                    if (destination.badgeCount > 0) {
                        Badge {
                            Text(
                                text = if (destination.badgeCount > 9) "9+" else destination.badgeCount.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            ) {
                Icon(
                    imageVector = if (selected) destination.selectedIcon else destination.unselectedIcon,
                    contentDescription = null,
                    tint = tint
                )
            }
        }
        Text(
            text = destination.label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp, start = 4.dp, end = 4.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}
