package com.bhojnify.android.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role

/**
 * Motion tokens. One place to tune feel: quick press feedback, slightly springy release,
 * nothing longer than ~250ms so the owner is never waiting on an animation.
 */
object Motion {
    const val PRESSED_SCALE = 0.96f
    const val FAST = 120
    const val MEDIUM = 220
    val pressSpring = spring<Float>(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)
}

/** Scales the element down while [interactionSource] is pressed and springs back on release. */
fun Modifier.pressScale(interactionSource: MutableInteractionSource, pressedScale: Float = Motion.PRESSED_SCALE): Modifier = composed {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = if (pressed) tween(Motion.FAST) else Motion.pressSpring,
        label = "press_scale"
    )
    graphicsLayer { scaleX = scale; scaleY = scale }
}

/**
 * clickable + press-scale + a light haptic tick. Use for cards, tiles and other tappable surfaces
 * so every tap gets the same tactile response.
 */
fun Modifier.tappable(
    enabled: Boolean = true,
    role: Role = Role.Button,
    haptic: Boolean = true,
    onClick: () -> Unit
): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val haptics = LocalHapticFeedback.current
    this
        .pressScale(interaction)
        .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple(), enabled = enabled, role = role) {
            if (haptic) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        }
}

/** Horizontal shake each time [trigger] changes to a new non-zero value, e.g. on a failed submit. */
fun Modifier.shakeOn(trigger: Int): Modifier = composed {
    val offset = remember { Animatable(0f) }
    LaunchedEffect(trigger) {
        if (trigger == 0) return@LaunchedEffect
        for (x in listOf(10f, -8f, 6f, -4f, 0f)) offset.animateTo(x, tween(45))
    }
    graphicsLayer { translationX = offset.value }
}

/** Fades and lifts content in once when it first appears. */
@Composable
fun rememberEntrance(delayMillis: Int = 0): Animatable<Float, *> {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(Motion.MEDIUM, delayMillis = delayMillis)) }
    return progress
}

fun Modifier.entrance(progress: Animatable<Float, *>, liftPx: Float = 24f): Modifier =
    graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * liftPx
    }
