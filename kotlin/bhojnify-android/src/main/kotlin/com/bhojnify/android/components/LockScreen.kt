package com.bhojnify.android.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bhojnify.android.theme.BhojnifyTheme

const val PIN_LENGTH = 4

/**
 * Full-screen PIN pad. Stateless about storage: [onSubmit] returns null on success or an error message to show.
 * [onForgot] receives the audit password the owner typed and returns true if the PIN was reset.
 */
@Composable
fun LockScreen(
    title: String,
    subtitle: String,
    biometricLabel: String?,
    forgotLabel: String,
    forgotTitle: String,
    forgotDetail: String,
    passwordLabel: String,
    confirmLabel: String,
    cancelLabel: String,
    onBiometric: (() -> Unit)?,
    onSubmit: (String) -> String?,
    onForgot: (String) -> Boolean
) {
    val colors = BhojnifyTheme.colors
    val haptics = LocalHapticFeedback.current
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var shakes by remember { mutableIntStateOf(0) }
    var showForgot by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { onBiometric?.invoke() }

    fun press(digit: Char) {
        if (pin.length >= PIN_LENGTH) return
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        pin += digit
        if (pin.length == PIN_LENGTH) {
            val message = onSubmit(pin)
            if (message != null) {
                error = message
                shakes++
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            }
            pin = ""
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().background(colors.background).systemBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(Modifier.size(64.dp).clip(CircleShape).background(colors.secondary), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Lock, null, tint = colors.primary, modifier = Modifier.size(28.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(title, color = colors.foreground, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(error ?: subtitle, color = if (error != null) colors.destructive else colors.mutedForeground, fontSize = 13.sp)
        Spacer(Modifier.height(24.dp))

        Row(Modifier.shakeOn(shakes), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            repeat(PIN_LENGTH) { i ->
                val filled = i < pin.length
                val fill by animateColorAsState(if (filled) colors.primary else colors.card, tween(Motion.FAST), label = "pin_dot")
                Box(Modifier.size(16.dp).clip(CircleShape).background(fill).border(1.5.dp, colors.primary, CircleShape))
            }
        }
        Spacer(Modifier.height(32.dp))

        val keys = listOf("123", "456", "789")
        keys.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) { row.forEach { d -> PinKey(d.toString()) { press(d) } } }
            Spacer(Modifier.height(14.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
                if (onBiometric != null) {
                    IconButton(onClick = onBiometric, modifier = Modifier.size(64.dp)) {
                        Icon(Icons.Default.Fingerprint, contentDescription = biometricLabel, tint = colors.primary, modifier = Modifier.size(30.dp))
                    }
                }
            }
            PinKey("0") { press('0') }
            Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
                IconButton(onClick = { pin = pin.dropLast(1) }, modifier = Modifier.size(64.dp)) {
                    Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = cancelLabel, tint = colors.mutedForeground)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        TextButton(onClick = { showForgot = true }) { Text(forgotLabel, color = colors.primary) }
    }

    if (showForgot) {
        var password by remember { mutableStateOf("") }
        var wrong by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showForgot = false },
            title = { Text(forgotTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(forgotDetail, fontSize = 13.sp)
                    OutlinedTextField(
                        value = password, onValueChange = { password = it; wrong = false },
                        label = { Text(passwordLabel) }, singleLine = true, isError = wrong,
                        visualTransformation = PasswordVisualTransformation()
                    )
                }
            },
            confirmButton = { TextButton(onClick = { if (onForgot(password)) showForgot = false else wrong = true }) { Text(confirmLabel) } },
            dismissButton = { TextButton(onClick = { showForgot = false }) { Text(cancelLabel) } }
        )
    }
}

@Composable
private fun PinKey(label: String, onClick: () -> Unit) {
    val colors = BhojnifyTheme.colors
    Box(
        Modifier.size(72.dp).clip(CircleShape).background(colors.card).border(1.dp, colors.border, CircleShape).tappable(haptic = false, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = colors.foreground, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
    }
}
