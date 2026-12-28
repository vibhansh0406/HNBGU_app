package `in`.campusone.app.ui.screens

import `in`.campusone.app.ui.motion.sessionEntrance
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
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

/** Custom vector artwork. Transparent sky leaves room for the date at the top left. */
@Composable
internal fun Valley(modifier: Modifier = Modifier) {
    Image(
        painterResource(if (LocalNightMode.current) R.drawable.garhwal_night else R.drawable.garhwal_day),
        contentDescription = null, modifier = modifier.fillMaxWidth().aspectRatio(2.3f),
        contentScale = ContentScale.FillBounds
    )
}

@Composable
internal fun CampusMark(size: Dp) {
    Image(
        painterResource(R.drawable.ic_campusone_c_mark), null,
        Modifier.size(size).background(CampusOneBrandGreen, if (size < 40.dp) C1Radius.sm else C1Radius.md)
            .padding(size * .19f), colorFilter = ColorFilter.tint(Color.White)
    )
}

@Composable
fun BrandSplash() {
    val still = LocalReducedMotion.current
    val rise = remember(still) { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(still) {
        if (!still) rise.animateTo(1f, tween(C1Motion.slowMillis, easing = C1Motion.emphasizedEasing))
    }
    Box(Modifier.fillMaxSize().c1ScreenBackground(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
            CampusMark(64.dp)
            Text(stringResource(R.string.campus_brand_title), style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
            Text(stringResource(R.string.splash_veda_attribution), style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        BoxWithConstraints(Modifier.align(Alignment.BottomCenter)) {
            if (maxHeight > 420.dp) Valley(Modifier.widthIn(max = maxHeight * .58f).graphicsLayer {
                translationY = size.height * .16f * (1f - rise.value)
                alpha = rise.value
            })
        }
    }
}

@Composable
fun BrandSignIn(onGoogleSignIn: () -> Unit, isSigningIn: Boolean) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val pad = C1Spacing.pagePadding(windowSize) + C1Spacing.sm
    BoxWithConstraints(Modifier.fillMaxSize().c1ScreenBackground(), contentAlignment = Alignment.Center) {
        val roomy = maxWidth >= 720.dp
        val height = maxHeight
        val identity: @Composable () -> Unit = {
            Column(Modifier.fillMaxWidth().padding(horizontal = pad, vertical = C1Spacing.xxl),
                verticalArrangement = Arrangement.spacedBy(C1Spacing.xl)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
                    CampusMark(40.dp)
                    Text(stringResource(R.string.campus_brand_title), style = type.titleLarge, fontWeight = FontWeight.Bold)
                }
                Text(stringResource(R.string.river_intro), Modifier.semantics { heading() },
                    style = type.displayMedium, color = colors.onBackground, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.river_intro_body), style = type.bodyLarge, color = colors.onSurfaceVariant)
            }
        }
        val action: @Composable () -> Unit = {
            Column(Modifier.fillMaxWidth().background(colors.surface).padding(horizontal = pad, vertical = C1Spacing.xxxl),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(C1Spacing.lg)) {
                C1Button(text = stringResource(R.string.sign_in_google), onClick = onGoogleSignIn,
                    enabled = !isSigningIn, loading = isSigningIn, fullWidth = true, modifier = Modifier.heightIn(min = 56.dp))
                Text(stringResource(R.string.river_independent), style = type.bodySmall, color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center)
            }
        }
        Column(Modifier.widthIn(max = 1080.dp).fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = height),
            verticalArrangement = Arrangement.SpaceBetween) {
            if (roomy) {
                Row(Modifier.fillMaxWidth().heightIn(min = height), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { identity(); Valley(Modifier.sessionEntrance("signInValley", offset = C1Spacing.md)) }
                    Box(Modifier.weight(1f)) { action() }
                }
            } else {
                identity()
                Column {
                    if (height >= 400.dp) Valley(Modifier.sessionEntrance("signInValley", offset = C1Spacing.md))
                    action()
                }
            }
        }
    }
}
