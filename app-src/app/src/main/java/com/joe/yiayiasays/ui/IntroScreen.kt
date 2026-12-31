package com.joe.yiayiasays.ui

import android.provider.Settings
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joe.yiayiasays.mt.MarianTranslator
import com.joe.yiayiasays.mt.MtDirection
import kotlinx.coroutines.delay

/**
 * Intro screen (v0.9.0) shown at app launch while the on-device MT model pairs
 * warm up. MainActivity starts both direction loads on a daemon thread at
 * launch; this screen gates on both being ready so the Translate screen never
 * stalls mid-switch, shows what is loading, and can be skipped — the loads
 * keep running in the background either way. Auto-advances at most 45s after
 * launch even if a slow device is still copying the ~450MB of model assets on
 * first run.
 *
 * v0.12.0 (make-interfaces-feel-better pass):
 * - wrapped in a Surface painting `colorScheme.background` (plus the matching
 *   onBackground content color) instead of relying on the window background —
 *   the white-on-dark-mode flash Joe saw came from the light XML window theme
 *   showing through (fixed at the window layer too, see values-night/themes.xml);
 * - entrance staggers the groups (emoji → title → subtitle → status → skip)
 *   by 100ms with a 12dp rise + fade, ~400ms ease-out, per the repo's
 *   "occasional introduction" guidance; skipped entirely when the system's
 *   "Remove animations" accessibility setting is on.
 */
@Composable
fun IntroScreen(
    translator: MarianTranslator,
    onReady: () -> Unit,
) {
    var enElReady by remember { mutableStateOf(translator.isReady) }
    var elEnReady by remember { mutableStateOf(translator.isReady(MtDirection.EL_TO_EN)) }

    LaunchedEffect(Unit) {
        val deadline = System.currentTimeMillis() + 45_000
        while (!(enElReady && elEnReady) && System.currentTimeMillis() < deadline) {
            delay(200)
            enElReady = translator.isReady
            elEnReady = translator.isReady(MtDirection.EL_TO_EN)
        }
        onReady()
    }

    // Surface (not a bare Column + background): it provides BOTH the themed
    // background AND the onBackground content color. Without it, uncolored
    // text (the title) fell back to the default LocalContentColor (black) —
    // invisible on the dark background.
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            IntroGroup(index = 0) {
                Text("👵", fontSize = 72.sp)
            }
            Spacer(Modifier.height(16.dp))
            IntroGroup(index = 1) {
                Text(
                    "Yiayia Says",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.height(4.dp))
            IntroGroup(index = 2) {
                Text(
                    "Your offline Greek trainer — Γεια σου!",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(40.dp))
            IntroGroup(index = 3) {
                if (enElReady && elEnReady) {
                    Text(
                        "Ἄς ξεκινήσουμε — let's go!",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                } else {
                    CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        if (!enElReady) "Preparing English → Greek…" else "Preparing Greek → English…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Warming up the translation engine so nothing stalls later.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            Spacer(Modifier.height(48.dp))
            IntroGroup(index = 4) {
                OutlinedButton(onClick = onReady) { Text("Skip") }
            }
        }
    }
}

/**
 * One staggered entrance group: fades in and rises 12dp after `index * 100ms`.
 * When the system's "Remove animations" accessibility setting is on (it zeroes
 * the animator/transition duration scales) the group is simply shown — phone
 * Compose ships no reduced-motion composition local (LocalReduceMotion is
 * Wear-only), so the setting is read directly.
 */
@Composable
private fun IntroGroup(
    index: Int,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val reducedMotion = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f ||
            Settings.Global.getFloat(context.contentResolver, Settings.Global.TRANSITION_ANIMATION_SCALE, 1f) == 0f
    }
    var shown by remember { mutableStateOf(reducedMotion) }
    LaunchedEffect(reducedMotion) {
        if (!reducedMotion) {
            delay(index * 100L)
            shown = true
        }
    }
    val risePx = with(LocalDensity.current) { 12.dp.toPx() }
    val alpha by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(durationMillis = 400, easing = FastOutSlowInEasing),
        label = "introAlpha$index",
    )
    val rise by animateFloatAsState(
        targetValue = if (shown) 0f else risePx,
        animationSpec = tween(durationMillis = 400, easing = FastOutSlowInEasing),
        label = "introRise$index",
    )
    Column(
        modifier = Modifier
            .alpha(alpha)
            .graphicsLayer { translationY = rise },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        content()
    }
}