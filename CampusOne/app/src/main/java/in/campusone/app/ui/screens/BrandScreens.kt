package `in`.campusone.app.ui.screens

import androidx.compose.foundation.layout.widthIn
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
import `in`.campusone.app.ui.motion.LocalReducedMotion
import `in`.campusone.app.ui.theme.C1Motion
import `in`.campusone.app.ui.theme.C1Radius
import `in`.campusone.app.ui.theme.CampusOneBrandGreen
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.theme.LocalWindowSize

/** The host owns timing. The mark and attribution are legible from the first frame. */
@Composable
fun BrandSplash() {
    val reduced = LocalReducedMotion.current
    val reveal = remember(reduced) { Animatable(if (reduced) 1f else 0.72f) }
    LaunchedEffect(reduced) {
        if (!reduced) reveal.animateTo(1f, tween(C1Motion.slowMillis, easing = C1Motion.emphasizedEasing))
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
                    modifier = Modifier.size(72.dp)
                )
                Spacer(Modifier.height(24.dp))
                Text(
                    text = stringResource(R.string.splash_veda_attribution),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

/** Keep the primary action within reach and let the whole page scroll in a short window. */
@Composable
fun BrandSignIn(
    onGoogleSignIn: () -> Unit,
    isSigningIn: Boolean
) {
    val inset = C1Spacing.pagePadding(LocalWindowSize.current)
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val minHeight = maxHeight
            val short = minHeight < 460.dp
            if (!short) {
                RidgeBackdrop(
                    color = CampusOneBrandGreen.copy(alpha = 0.12f),
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.34f),
                    reveal = { 1f }
                )
            }
            Column(
                Modifier.align(Alignment.TopCenter).widthIn(max = 520.dp).fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = minHeight)
                    .padding(horizontal = inset, vertical = C1Spacing.xl),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
                    Spacer(Modifier.height(if (short) 0.dp else C1Spacing.xxl))
                    Box(
                        modifier = Modifier.size(if (short) 52.dp else 76.dp)
                            .clip(C1Radius.xl).background(CampusOneBrandGreen),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_campusone_c_mark),
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(Color.White),
                            modifier = Modifier.size(if (short) 26.dp else 38.dp)
                        )
                    }
                    Text(
                        stringResource(R.string.welcome_title),
                        style = MaterialTheme.typography.headlineLarge,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        stringResource(R.string.daybook_intro),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(C1Spacing.lg))
                }
                C1Button(
                    text = stringResource(R.string.sign_in_google),
                    onClick = onGoogleSignIn,
                    enabled = !isSigningIn,
                    loading = isSigningIn,
                    fullWidth = true,
                    modifier = Modifier.heightIn(min = 54.dp)
                )
            }
        }
    }
}
