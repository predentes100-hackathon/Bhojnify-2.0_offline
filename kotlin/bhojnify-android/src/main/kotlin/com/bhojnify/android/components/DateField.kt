package com.bhojnify.android.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bhojnify.android.theme.BhojnifyTheme
import com.bhojnify.core.service.DateUtils
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Date input that opens a calendar instead of asking the owner to type YYYY-MM-DD.
 * The value stays an ISO string ("2026-12-20") so the rest of the app is unchanged.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "",
    optional: Boolean = false,
    confirmLabel: String = "OK",
    cancelLabel: String = "Cancel",
    modifier: Modifier = Modifier
) {
    val colors = BhojnifyTheme.colors
    var open by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    LaunchedEffect(interaction) {
        interaction.interactions.collect { if (it is PressInteraction.Release) open = true }
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (label.isNotBlank()) {
            Text(label, style = MaterialTheme.typography.titleSmall.copy(color = colors.foreground, fontSize = 13.sp))
        }
        OutlinedTextField(
            value = DateUtils.parseDateOrNull(value)?.format(java.time.format.DateTimeFormatter.ofPattern("EEE, d MMM yyyy", java.util.Locale.ENGLISH)) ?: value,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            interactionSource = interaction,
            placeholder = { Text(placeholder, color = colors.mutedForeground, fontSize = 14.sp) },
            trailingIcon = {
                if (optional && value.isNotBlank()) {
                    IconButton(onClick = { onValueChange("") }) { Icon(Icons.Default.Close, contentDescription = cancelLabel, tint = colors.mutedForeground) }
                } else {
                    Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = colors.primary)
                }
            },
            shape = RoundedCornerShape(13.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = colors.card, unfocusedContainerColor = colors.card,
                focusedBorderColor = colors.primary, unfocusedBorderColor = colors.input,
                focusedTextColor = colors.foreground, unfocusedTextColor = colors.foreground
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }

    if (open) {
        val initial = DateUtils.parseDateOrNull(value) ?: LocalDate.now()
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        onValueChange(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toString())
                    }
                    open = false
                }) { Text(confirmLabel) }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text(cancelLabel) } }
        ) {
            DatePicker(state = pickerState)
        }
    }
}
