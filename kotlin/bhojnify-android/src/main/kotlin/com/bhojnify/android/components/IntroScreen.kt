package com.bhojnify.android.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Brand colours for the opening screen: the app's chili primary and turmeric accent. */
private val Chili = Color(0xFFB83B2D)
private val ChiliDeep = Color(0xFF8E2A20)
private val Turmeric = Color(0xFFF4C95D)
private val Paper = Color(0xFFFFF8ED)

// Same geometry as the launcher icon (48x48 space), so the intro logo *is* the app icon.
private val BOWL = listOf(
    "M6,22 C6,34 16,42 24,42 C32,42 42,34 42,22 Z",
    "M4,21 C4,19.9 4.9,19 6,19 L42,19 C43.1,19 44,19.9 44,21 C44,22.1 43.1,23 42,23 L6,23 C4.9,23 4,22.1 4,21 Z",
    "M17,41 L31,41 C31.6,41 32,41.4 32,42 C32,42.6 31.6,43 31,43 L17,43 C16.4,43 16,42.6 16,42 C16,41.4 16.4,41 17,41 Z"
).map { PathParser().parsePathString(it).toPath() }
private val STEAM = listOf(
    "M16,20 C18,16 14,14 16,10",
    "M24,20 C26,15 22,12 24,7",
    "M32,20 C34,16 30,14 32,10"
).map { PathParser().parsePathString(it).toPath() }

/**
 * Animated opening screen (~1.6 s, tap to skip). Shown once per cold start right after the system splash,
 * which uses the same chili background so the hand-off is seamless.
 */
@Composable
fun IntroScreen(appName: String, tagline: String, footer: String, onFinished: () -> Unit) {
    // Starts as an exact match of the system splash (full bowl with steam, screen centre, flat chili),
    // so the hand-off is invisible; everything else animates in from there.
    val glow = remember { Animatable(0f) }
    val ring = remember { Animatable(0f) }
    val lift = remember { Animatable(0f) }
    val title = remember { Animatable(0f) }
    val subtitle = remember { Animatable(0f) }
    val exit = remember { Animatable(0f) }
    var done by remember { mutableStateOf(false) }
    val sway = rememberInfiniteTransition(label = "steam").animateFloat(
        initialValue = -1f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "steam_sway"
    )

    fun finish() { if (!done) { done = true; onFinished() } }

    LaunchedEffect(Unit) {
        launch { glow.animateTo(1f, tween(800, easing = LinearOutSlowInEasing)) }
        launch { ring.animateTo(1f, tween(1100, easing = FastOutSlowInEasing)) }
        delay(220)
        launch { lift.animateTo(1f, spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessLow)) }
        delay(120)
        launch { title.animateTo(1f, tween(560, easing = FastOutSlowInEasing)) }
        delay(300)
        subtitle.animateTo(1f, tween(420))
        delay(600)
        exit.animateTo(1f, tween(280))
        finish()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = 1f - exit.value; scaleX = 1f + exit.value * 0.04f; scaleY = scaleX }
            .background(Chili)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { finish() }
    ) {
        // Depth fades in after the hand-off, so the first frame is the same flat chili as the system splash.
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = glow.value }.background(Brush.verticalGradient(listOf(Color.Transparent, ChiliDeep))))

        Canvas(
            Modifier
                .size(288.dp)
                .align(Alignment.Center)
                .graphicsLayer { translationY = -lift.value * 72.dp.toPx() }
        ) {
            val c = Offset(size.width / 2, size.height / 2)
            drawCircle(
                brush = Brush.radialGradient(listOf(Turmeric.copy(alpha = 0.30f * glow.value), Color.Transparent), center = c, radius = size.minDimension / 2),
                radius = size.minDimension / 2, center = c
            )
            drawCircle(
                color = Turmeric.copy(alpha = (1f - ring.value) * 0.55f),
                radius = size.minDimension * (0.24f + 0.24f * ring.value), center = c,
                style = Stroke(width = 2.dp.toPx())
            )
            // Same scale as the system splash icon (48-unit art inside a 108-unit icon drawn at 288dp).
            val unit = size.minDimension / 108f
            translate(c.x - 24f * unit, c.y - 24f * unit) {
                scale(unit, pivot = Offset.Zero) {
                    BOWL.forEach { drawPath(it, Turmeric) }
                    STEAM.forEachIndexed { i, path ->
                        val dx = sway.value * 0.8f * (if (i % 2 == 0) 1f else -1f)
                        translate(dx, -0.6f * (1f + sway.value)) {
                            drawPath(path, Turmeric.copy(alpha = 0.85f), style = Stroke(width = 2.5f, cap = StrokeCap.Round))
                        }
                    }
                }
            }
        }

        Column(
            Modifier.align(Alignment.Center).offset(y = 70.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = appName,
                color = Paper,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 44.sp,
                letterSpacing = (8f - 7f * title.value).sp,
                modifier = Modifier.graphicsLayer { alpha = title.value; translationY = (1f - title.value) * 36f }
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = tagline,
                color = Turmeric,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.4.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 32.dp).graphicsLayer { alpha = subtitle.value; translationY = (1f - subtitle.value) * 16f }
            )
        }
        Text(
            text = footer,
            color = Paper.copy(alpha = 0.7f),
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 28.dp, start = 24.dp, end = 24.dp)
                .graphicsLayer { alpha = subtitle.value }
        )
    }
}
