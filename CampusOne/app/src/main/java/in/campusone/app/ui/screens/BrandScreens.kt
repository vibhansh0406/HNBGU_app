package `in`.campusone.app.ui.screens

import androidx.compose.material.icons.Icons
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.testTagsAsResourceId
import `in`.campusone.app.ui.motion.ValleyMotion.beat
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import `in`.campusone.app.R
import `in`.campusone.app.ui.components.C1Button
import `in`.campusone.app.ui.motion.LocalReducedMotion
import `in`.campusone.app.ui.theme.*

@Composable
internal fun CampusMark(size: Dp) {
    Image(
        painterResource(R.drawable.ic_campusone_c_mark), null,
        Modifier.size(size).background(CampusOneBrandGreen, if (size < 40.dp) C1Radius.sm else C1Radius.md)
            .padding(size * .19f), colorFilter = ColorFilter.tint(Color.White)
    )
}

/** Only visible while restoring local state. No artificial splash delay. */
@Composable
fun BrandSplash() {
    Box(Modifier.fillMaxSize().c1ScreenBackground(), contentAlignment = Alignment.Center) {
        CampusMark(64.dp)
    }
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun BrandSignIn(
    onGoogleSignIn: () -> Unit,
    onStartSetup: () -> Unit,
    isSigningIn: Boolean,
    signInError: Int? = null,
    hasDraft: Boolean = false,
    onLanguageChange: (String) -> Unit = {},
    seen: Boolean = false,
    onNightChange: (Boolean) -> Unit,
    onIntroSeen: () -> Unit = {}
) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val pad = C1Spacing.pagePadding(windowSize) + C1Spacing.sm
    val reduced = LocalReducedMotion.current
    var replay by remember { mutableIntStateOf(0) }
    val night = LocalNightMode.current
    val time = rememberValleyTime("welcome", C1Motion.arrivalMillis, seen, replay)
    val replayLabel = stringResource(R.string.river_replay)
    val picture = if (reduced || isSigningIn) Modifier else Modifier
        .semantics { contentDescription = replayLabel }
        .clickable(role = Role.Button) { replay++ }
    LaunchedEffect(Unit) { if (!seen) onIntroSeen() }

    BoxWithConstraints(Modifier.fillMaxSize().c1ScreenBackground()
        .semantics { testTagsAsResourceId = true }, contentAlignment = Alignment.Center) {
        val sideBySide = maxWidth >= 720.dp || (maxWidth >= 560.dp && maxWidth > maxHeight * 1.3f)
        val typeScale = LocalDensity.current.fontScale
        val compact = maxHeight < 680.dp || maxWidth < 350.dp || typeScale > 1.15f
        // The compact text style also works with the tall illustration at larger font sizes.
        val portrait = !sideBySide && maxHeight >= 610.dp && maxHeight >= maxWidth * 1.66f && typeScale <= 1.45f
        val titleInset = if (sideBySide) 0.dp else ((maxHeight - 680.dp) * .30f).coerceIn(0.dp, C1Spacing.xxxxxx)
        val gap = if (compact) C1Spacing.md else C1Spacing.xl
        val title = stringResource(R.string.river_intro)
        val identity: @Composable () -> Unit = {
            Column(Modifier.fillMaxWidth().padding(horizontal = pad).padding(top = gap, bottom = C1Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(gap)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
                    CampusMark(40.dp)
                    Text(stringResource(R.string.campus_brand_title), Modifier.weight(1f),
                        style = type.titleLarge, fontWeight = FontWeight.Bold, color = colors.onBackground)
                    val modeLabel = stringResource(if (night) R.string.river_light_mode else R.string.river_dark_mode)
                    IconButton(onClick = {
                        onNightChange(!night)
                        if (!reduced) replay++
                    }, enabled = !isSigningIn, modifier = Modifier.size(48.dp)
                        .testTag(if (night) "entry_light" else "entry_dark")
                        .semantics { contentDescription = modeLabel }) {
                        Icon(if (night) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp).graphicsLayer {
                                rotationZ = -32f * (1f - beat(time(), 0f, .46f))
                            }, tint = colors.onSurfaceVariant)
                    }
                }
                Column(Modifier.padding(top = titleInset).semantics(mergeDescendants = true) { heading() }) {
                    title.lines().forEachIndexed { index, line ->
                        Box(Modifier.clipToBounds()) {
                            Text(line, modifier = Modifier.graphicsLayer {
                                val reveal = if (replay > 0) 1f else beat(time(), .06f + .08f * index, .29f + .08f * index)
                                translationY = (1f - reveal) * size.height
                            }, style = if (compact) type.displayMedium else type.displayLarge,
                                color = if (index == 0) colors.onBackground else colors.primary,
                                fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Text(stringResource(R.string.river_intro_body), Modifier.graphicsLayer {
                    val reveal = beat(time(), .26f, .48f)
                    alpha = reveal
                    translationY = (1f - reveal) * 8.dp.toPx()
                }, style = type.bodyLarge, color = colors.onSurfaceVariant)
            }
        }
        val action: @Composable () -> Unit = {
            Column(Modifier.fillMaxWidth().background(colors.surface).padding(horizontal = pad, vertical = gap),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
                C1Button(text = stringResource(if (hasDraft) R.string.registration_resume else R.string.registration_start),
                    onClick = onStartSetup, enabled = !isSigningIn, fullWidth = true,
                    modifier = Modifier.heightIn(min = 56.dp).testTag("entry_setup"))
                TextButton(onClick = onGoogleSignIn, enabled = !isSigningIn,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("entry_google")) {
                    Text(stringResource(if (isSigningIn) R.string.registration_signing_in else R.string.registration_existing_google),
                        textAlign = TextAlign.Center)
                }
                signInError?.let { error ->
                    Text(stringResource(error), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        style = type.bodyMedium, color = colors.error)
                }
                Row(horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = { onLanguageChange("en") }, enabled = !isSigningIn) { Text(stringResource(R.string.registration_english)) }
                    TextButton(onClick = { onLanguageChange("hi") }, enabled = !isSigningIn) { Text(stringResource(R.string.registration_hindi)) }
                }
                Text(stringResource(R.string.river_independent), style = type.bodySmall, color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center)
            }
        }
        if (sideBySide) {
            Row(Modifier.widthIn(max = 1080.dp).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { Valley(picture, portrait = true, time = time) }
                Column(Modifier.weight(1f)) {
                    identity()
                    action()
                }
            }
        } else {
            val allScroll = maxHeight < 440.dp || typeScale > 1.45f
            val scene: @Composable () -> Unit = {
                identity()
                Valley(picture.graphicsLayer {
                    val pull = 1f - beat(time(), 0f, .43f)
                    transformOrigin = TransformOrigin(.55f, 1f)
                    scaleX = 1f + (if (portrait) .6f else .22f) * pull
                    scaleY = scaleX
                }, portrait = portrait, time = time)
            }
            Column(Modifier.widthIn(max = 560.dp).fillMaxSize()
                .then(if (allScroll) Modifier.verticalScroll(rememberScrollState()) else Modifier)) {
                if (allScroll) scene() else {
                    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                        scene()
                    }
                }
                action()
            }
        }
    }
}
