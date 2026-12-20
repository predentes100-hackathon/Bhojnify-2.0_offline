package com.bhojnify.android.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.animation.core.*
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bhojnify.android.theme.BhojnifyTheme

@Composable
fun Header(
    title: String,
    eyebrow: String? = null,
    subtitle: String? = null,
    actionContentDescription: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    val colors = BhojnifyTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Column(modifier = Modifier.weight(1f)) {
            if (eyebrow != null) {
                Text(
                    text = eyebrow,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = colors.primary,
                        fontSize = 11.sp,
                        letterSpacing = 0.4.sp
                    )
                )
                Spacer(modifier = Modifier.height(4.dp))
            }
            Text(
                text = title,
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.displaySmall.copy(
                    color = colors.foreground,
                    lineHeight = 35.sp
                )
            )
            if (subtitle != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = colors.mutedForeground
                    )
                )
            }
        }
        if (onActionClick != null) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(colors.card)
                    .border(1.dp, colors.border, CircleShape)
                    .tappable(onClick = onActionClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = actionContentDescription ?: "Profile",
                    tint = colors.foreground,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
fun SectionHeading(
    title: String,
    action: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    val colors = BhojnifyTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium.copy(
                color = colors.foreground
            )
        )
        if (action != null) {
            Text(
                text = action,
                style = MaterialTheme.typography.labelLarge.copy(
                    color = colors.primary,
                    fontSize = 13.sp
                ),
                modifier = Modifier
                    .defaultMinSize(minHeight = 44.dp)
                    .tappable(enabled = onActionClick != null) { onActionClick?.invoke() }
            )
        }
    }
}

enum class BadgeTone { GREEN, AMBER, RED, GRAY }

@Composable
fun Badge(
    label: String,
    tone: BadgeTone = BadgeTone.GREEN
) {
    val colors = BhojnifyTheme.colors
    val (bgTarget, fgTarget) = when (tone) {
        BadgeTone.GREEN -> colors.secondary to colors.primary
        BadgeTone.AMBER -> colors.accent to colors.accentForeground
        BadgeTone.RED -> colors.destructive to colors.destructiveForeground
        BadgeTone.GRAY -> colors.muted to colors.mutedForeground
    }
    // Status changes (Pending -> Approved) cross-fade colour instead of snapping.
    val bg by animateColorAsState(bgTarget, tween(Motion.MEDIUM), label = "badge_bg")
    val fg by animateColorAsState(fgTarget, tween(Motion.MEDIUM), label = "badge_fg")

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(99.dp))
            .background(bg)
            .border(1.dp, fg.copy(alpha = 0.18f), RoundedCornerShape(99.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        AnimatedContent(
            targetState = label,
            transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(100)) },
            label = "badge_label"
        ) { animatedLabel ->
            Text(
                text = animatedLabel,
                style = MaterialTheme.typography.labelMedium.copy(
                    color = fg,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            )
        }
    }
}

@Composable
fun PrimaryButton(
    label: String,
    icon: ImageVector? = null,
    secondary: Boolean = false,
    disabled: Boolean = false,
    loading: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val colors = BhojnifyTheme.colors
    val bg = if (secondary) colors.secondary else colors.primary
    val fg = if (secondary) colors.secondaryForeground else colors.primaryForeground
    val borderColor = if (secondary) colors.border else colors.primary
    val interaction = remember { MutableInteractionSource() }
    val haptics = LocalHapticFeedback.current

    Button(
        onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        enabled = !disabled && !loading,
        interactionSource = interaction,
        modifier = modifier
            .pressScale(interaction)
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
            shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = bg,
            contentColor = fg,
            disabledContainerColor = bg.copy(alpha = 0.45f),
            disabledContentColor = fg.copy(alpha = 0.45f)
        ),
        border = androidx.compose.foundation.BorderStroke(1.dp, borderColor)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            AnimatedVisibility(
                visible = loading,
                enter = fadeIn(tween(120)) + scaleIn(tween(120)),
                exit = fadeOut(tween(80))
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = fg
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            if (!loading && icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = fg
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            AnimatedContent(
                targetState = if (loading) "…" else label,
                transitionSpec = { fadeIn(tween(120)) togetherWith fadeOut(tween(80)) },
                label = "button_label"
            ) { buttonLabel ->
                Text(
                text = buttonLabel,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelLarge.copy(
                    color = fg,
                    fontSize = 13.sp
                )
                )
            }
        }
    }
}

@Composable
fun IconTile(
    icon: ImageVector,
    label: String,
    color: Color? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val colors = BhojnifyTheme.colors
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(colors.card)
            .border(1.dp, colors.border, RoundedCornerShape(16.dp))
            .tappable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(color ?: colors.secondary),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (color != null) colors.card else colors.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    color = colors.foreground,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
fun StatCard(
    label: String,
    value: String,
    detail: String? = null,
    tone: BadgeTone = BadgeTone.GREEN,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val colors = BhojnifyTheme.colors
    val (bg, fg) = when (tone) {
        BadgeTone.AMBER -> colors.accent to colors.accentForeground
        BadgeTone.RED -> colors.destructive to colors.destructiveForeground
        else -> colors.primary to colors.primaryForeground
    }

    Box(
        modifier = modifier
            .height(112.dp)
            .then(if (onClick != null) Modifier.tappable(onClick = onClick) else Modifier)
            .clip(RoundedCornerShape(22.dp))
            .background(bg)
            .animateContentSize(animationSpec = tween(220, easing = FastOutSlowInEasing))
            .padding(14.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    color = fg.copy(alpha = 0.78f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            )
            AnimatedContent(
                targetState = value,
                // Numbers roll upward when they change, so the owner notices the update.
                transitionSpec = {
                    (slideInVertically(tween(Motion.MEDIUM)) { it / 2 } + fadeIn(tween(Motion.MEDIUM))) togetherWith
                        (slideOutVertically(tween(Motion.FAST)) { -it / 2 } + fadeOut(tween(Motion.FAST)))
                },
                label = "stat_value"
            ) { animatedValue ->
                Text(
                    text = animatedValue,
                    style = MaterialTheme.typography.displaySmall.copy(
                        color = fg,
                        fontSize = 26.sp,
                        letterSpacing = (-0.5).sp
                    )
                )
            }
            if (detail != null) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = fg.copy(alpha = 0.82f),
                        fontSize = 11.sp
                    )
                )
            }
        }
    }
}

@Composable
fun RowItem(
    icon: ImageVector,
    title: String,
    detail: String? = null,
    rightContent: @Composable (() -> Unit)? = null,
    destructive: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val colors = BhojnifyTheme.colors
    val iconBg = if (destructive) colors.destructive else colors.secondary
    val iconFg = if (destructive) colors.destructiveForeground else colors.primary

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = tween(180, easing = FastOutSlowInEasing))
            .defaultMinSize(minHeight = 56.dp)
            .tappable(enabled = onClick != null, haptic = false) { onClick?.invoke() }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconFg,
                modifier = Modifier.size(18.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    color = colors.foreground,
                    fontSize = 15.sp
                )
            )
            if (detail != null) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = colors.mutedForeground,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                )
            }
        }
        if (rightContent != null) {
            rightContent()
        } else {
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = colors.mutedForeground,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun FormField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    isError: Boolean = false,
    errorMessage: String? = null,
    modifier: Modifier = Modifier
) {
    val colors = BhojnifyTheme.colors
    var shakes by remember { mutableIntStateOf(0) }
    LaunchedEffect(isError) { if (isError) shakes++ }
    Column(
        modifier = modifier.fillMaxWidth().shakeOn(shakes),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (label.isNotBlank()) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall.copy(
                    color = colors.foreground,
                    fontSize = 13.sp
                )
            )
        }
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = colors.mutedForeground,
                        fontSize = 14.sp
                    )
                )
            },
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            shape = RoundedCornerShape(13.dp),
            isError = isError,
            supportingText = if (isError && errorMessage != null) {
                { Text(text = errorMessage, color = colors.destructive, style = MaterialTheme.typography.bodySmall) }
            } else null,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = colors.card,
                unfocusedContainerColor = colors.card,
                focusedBorderColor = colors.primary,
                unfocusedBorderColor = colors.input,
                focusedTextColor = colors.foreground,
                unfocusedTextColor = colors.foreground,
                errorBorderColor = colors.destructive,
                errorLabelColor = colors.destructive
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    detail: String
) {
    val colors = BhojnifyTheme.colors
    val appear = rememberEntrance()
    Box(
        modifier = Modifier
            .entrance(appear)
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(colors.card)
            .border(1.dp, colors.border, RoundedCornerShape(18.dp))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(28.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    color = colors.foreground,
                    fontSize = 16.sp
                )
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = colors.mutedForeground,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    textAlign = TextAlign.Center
                )
            )
        }
    }
}

val LocalSnackbarHostState = staticCompositionLocalOf<SnackbarHostState> {
    error("No SnackbarHostState provided")
}

@Composable
fun ShimmerBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(14.dp)
) {
    val colors = BhojnifyTheme.colors
    val transition = rememberInfiniteTransition(label = "shimmer")
    val translateAnim by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_anim"
    )

    val shimmerColors = listOf(
        colors.muted,
        colors.card,
        colors.muted
    )

    val brush = Brush.linearGradient(
        colors = shimmerColors,
        start = Offset.Zero,
        end = Offset(x = translateAnim, y = translateAnim)
    )

    Box(
        modifier = modifier
            .clip(shape)
            .background(brush)
    )
}

@Composable
fun CustomerSkeletonItem(modifier: Modifier = Modifier) {
    val colors = BhojnifyTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, colors.border, RoundedCornerShape(16.dp))
            .background(colors.card)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ShimmerBox(modifier = Modifier.size(48.dp), shape = CircleShape)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ShimmerBox(modifier = Modifier.fillMaxWidth(0.6f).height(16.dp))
            ShimmerBox(modifier = Modifier.fillMaxWidth(0.4f).height(12.dp))
        }
        ShimmerBox(modifier = Modifier.size(60.dp, 24.dp))
    }
}
