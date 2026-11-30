package `in`.campusone.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import `in`.campusone.app.R
import `in`.campusone.app.ui.components.C1Button
import `in`.campusone.app.ui.components.RidgeBackdrop
import `in`.campusone.app.ui.motion.C1Springs
import `in`.campusone.app.ui.motion.LocalReducedMotion
import `in`.campusone.app.ui.theme.C1Motion
import `in`.campusone.app.ui.theme.C1Radius
import `in`.campusone.app.ui.theme.CampusOneBrandGreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Splash with one choreographed moment: ridges rise, the mark settles with a spring,
 * attribution fades in last. Replaces SplashScreen() in MainActivity.kt.
 */
@Composable
fun BrandSplash() {
    val reduced = LocalReducedMotion.current
    val reveal = remember { Animatable(if (reduced) 1f else 0f) }
    val markScale = remember { Animatable(if (reduced) 1f else 0.82f) }
    val markAlpha = remember { Animatable(if (reduced) 1f else 0f) }
    val credit = remember { Animatable(if (reduced) 1f else 0f) }

    LaunchedEffect(Unit) {
        if (!reduced) {
            launch { reveal.animateTo(1f, tween(700, easing = C1Motion.emphasizedEasing)) }
            launch { delay(200); markAlpha.animateTo(1f, tween(240)) }
            launch { delay(200); markScale.animateTo(1f, C1Springs.spatial()) }
            launch { delay(520); credit.animateTo(1f, tween(300)) }
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(modifier = Modifier.fillMaxSize()) {
            RidgeBackdrop(
                color = CampusOneBrandGreen.copy(alpha = 0.16f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(0.42f),
                reveal = { reveal.value }
            )
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_campusone_brand_lockup),
                    contentDescription = "CampusOne",
                    modifier = Modifier
                        .size(72.dp)
                        .graphicsLayer {
                            scaleX = markScale.value
                            scaleY = markScale.value
                            alpha = markAlpha.value
                        }
                )
                Spacer(Modifier.height(24.dp))
                Text(
                    text = stringResource(R.string.splash_veda_attribution),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.graphicsLayer { alpha = credit.value }
                )
            }
        }
    }
}

/**
 * Sign-in with the same ridge reveal. Fixes two things from the old screen:
 *  - the logo tile now follows DESIGN.md (white C on fixed Evergreen, both themes);
 *  - no hard-coded "Signing in..." string: the button's own loading state is used.
 */
@Composable
fun BrandSignIn(
    onGoogleSignIn: () -> Unit,
    isSigningIn: Boolean
) {
    val reduced = LocalReducedMotion.current
    val reveal = remember { Animatable(if (reduced) 1f else 0f) }
    val mark = remember { Animatable(if (reduced) 1f else 0.8f) }
    val body = remember { Animatable(if (reduced) 1f else 0f) }

    LaunchedEffect(Unit) {
        if (!reduced) {
            launch { reveal.animateTo(1f, tween(800, easing = C1Motion.emphasizedEasing)) }
            launch { delay(250); mark.animateTo(1f, C1Springs.spatial()) }
            launch { delay(450); body.animateTo(1f, tween(300)) }
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(modifier = Modifier.fillMaxSize()) {
            RidgeBackdrop(
                color = CampusOneBrandGreen.copy(alpha = 0.18f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(0.5f),
                reveal = { reveal.value }
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(92.dp)
                        .graphicsLayer {
                            scaleX = mark.value
                            scaleY = mark.value
                            alpha = mark.value.coerceIn(0f, 1f)
                        }
                        .clip(C1Radius.xl)
                        .background(CampusOneBrandGreen),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_campusone_c_mark),
                        contentDescription = "CampusOne",
                        colorFilter = ColorFilter.tint(Color.White),
                        modifier = Modifier.size(46.dp)
                    )
                }
                Spacer(Modifier.height(36.dp))
                Text(
                    text = stringResource(R.string.welcome_title),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.graphicsLayer { alpha = body.value }
                )
                Spacer(Modifier.height(32.dp))
                C1Button(
                    text = stringResource(R.string.sign_in_google),
                    onClick = onGoogleSignIn,
                    enabled = !isSigningIn,
                    loading = isSigningIn,
                    fullWidth = true,
                    modifier = Modifier
                        .height(54.dp)
                        .graphicsLayer { alpha = body.value }
                )
                Spacer(Modifier.height(56.dp))
            }
        }
    }
}
