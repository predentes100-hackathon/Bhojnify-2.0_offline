package com.bhojnify.android.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bhojnify.android.theme.BhojnifyTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

data class EditFieldSpec(
    val label: String,
    val initial: String,
    val keyboardType: KeyboardType = KeyboardType.Text
)

/**
 * One edit dialog shared by expenses, stock, staff and menu items. [onSave] gets the field values in order
 * and returns an error message to show, or null when saved. [onDelete] adds a delete button (undo is offered by the caller).
 */
@Composable
fun EditDialog(
    title: String,
    fields: List<EditFieldSpec>,
    saveLabel: String,
    cancelLabel: String,
    deleteLabel: String? = null,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)? = null,
    extraContent: (@Composable ColumnScope.() -> Unit)? = null,
    onSave: (List<String>) -> String?
) {
    val colors = BhojnifyTheme.colors
    val values = remember { fields.map { mutableStateOf(it.initial) } }
    var error by remember { mutableStateOf<String?>(null) }
    var shakes by remember { mutableIntStateOf(0) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).shakeOn(shakes), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                extraContent?.invoke(this)
                fields.forEachIndexed { i, spec ->
                    OutlinedTextField(
                        value = values[i].value,
                        onValueChange = { values[i].value = it; error = null },
                        label = { Text(spec.label) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = spec.keyboardType),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                error?.let { Text(it, color = colors.destructive, fontSize = 12.sp) }
                if (onDelete != null && deleteLabel != null) {
                    TextButton(onClick = onDelete) {
                        Icon(Icons.Default.Delete, null, tint = colors.destructive, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(deleteLabel, color = colors.destructive, fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                error = onSave(values.map { it.value.trim() })
                if (error != null) shakes++
            }) { Text(saveLabel, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(cancelLabel) } }
    )
}

/** Shows "<message> · Undo" and runs [onUndo] if the owner taps it. */
fun CoroutineScope.offerUndo(host: SnackbarHostState, message: String, undoLabel: String, onUndo: () -> Unit) {
    launch {
        if (host.showSnackbar(message, actionLabel = undoLabel, duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) onUndo()
    }
}

/** Parses a non-negative amount typed by the owner; null if invalid. */
fun String.toAmountOrNull(allowZero: Boolean = false): Double? =
    trim().toDoubleOrNull()?.takeIf { it.isFinite() && (if (allowZero) it >= 0.0 else it > 0.0) }
