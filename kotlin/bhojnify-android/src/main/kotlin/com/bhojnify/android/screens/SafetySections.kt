package com.bhojnify.android.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bhojnify.android.components.PIN_LENGTH
import com.bhojnify.android.components.SectionHeading
import com.bhojnify.android.components.tappable
import com.bhojnify.android.theme.BhojnifyTheme
import com.bhojnify.android.utils.AppLock
import com.bhojnify.android.utils.AutoBackup
import com.bhojnify.android.utils.BackupManager
import com.bhojnify.android.utils.DailyAlerts
import com.bhojnify.android.utils.ShareFiles
import com.bhojnify.android.viewmodel.MessViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    val colors = BhojnifyTheme.colors
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).border(1.dp, colors.border, RoundedCornerShape(18.dp)).background(colors.card).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content
    )
}

@Composable
private fun ActionChip(icon: ImageVector, label: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val colors = BhojnifyTheme.colors
    Row(
        modifier = modifier.clip(RoundedCornerShape(12.dp)).background(colors.secondary.copy(alpha = if (enabled) 1f else 0.5f))
            .tappable(enabled = enabled, onClick = onClick).padding(horizontal = 12.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = colors.primary, modifier = Modifier.size(18.dp))
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.primary, maxLines = 1)
    }
}

@Composable
private fun ToggleRow(title: String, detail: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val colors = BhojnifyTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, color = colors.foreground, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(detail, color = colors.mutedForeground, fontSize = 12.sp)
        }
        Switch(checked = checked, enabled = enabled, onCheckedChange = onChange)
    }
}

/** Backups: status, daily automatic backup to a chosen folder, manual export, and a reviewed restore. */
@Composable
fun BackupSection(viewModel: MessViewModel) {
    val colors = BhojnifyTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by viewModel.state.collectAsState()
    val lastBackup by AutoBackup.lastBackup(context).collectAsState()
    var folderLabel by remember { mutableStateOf(AutoBackup.folderLabel(context)) }
    var busy by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<Pair<android.net.Uri, BackupManager.Preview>?>(null) }

    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            AutoBackup.setFolder(context, uri)
            folderLabel = AutoBackup.folderLabel(context)
            scope.launch {
                busy = true
                val ok = AutoBackup.runNow(context)
                busy = false
                Toast.makeText(context, viewModel.t(if (ok) "backupSaved" else "dataExportFailed"), Toast.LENGTH_SHORT).show()
            }
        }
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            val ok = withContext(Dispatchers.IO) { BackupManager.exportData(context, uri, state) }
            busy = false
            Toast.makeText(context, viewModel.t(if (ok) "dataExportSuccess" else "dataExportFailed"), Toast.LENGTH_SHORT).show()
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            val read = withContext(Dispatchers.IO) { BackupManager.readBackup(context, uri) }
            busy = false
            if (read == null) Toast.makeText(context, viewModel.t("dataImportFailed"), Toast.LENGTH_SHORT).show()
            else preview = uri to read
        }
    }

    SectionHeading(title = viewModel.t("dataManagement"))
    SettingsCard {
        val days = lastBackup?.let { TimeUnit.MILLISECONDS.toDays(System.currentTimeMillis() - it) }
        val stale = days == null || days >= 7
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (stale) colors.accent else colors.secondary).padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(if (stale) Icons.Default.Warning else Icons.Default.CloudDone, null, tint = if (stale) colors.accentForeground else colors.primary)
            Text(
                when (days) {
                    null -> viewModel.t("backupNever")
                    0L -> viewModel.t("backupToday")
                    else -> viewModel.t("backupDaysAgo", mapOf("days" to days))
                },
                color = if (stale) colors.accentForeground else colors.primary, fontSize = 13.sp, fontWeight = FontWeight.Bold
            )
            if (busy) { Spacer(Modifier.weight(1f)); CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) }
        }

        Text(viewModel.t("autoBackupTitle"), color = colors.foreground, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text(
            folderLabel?.let { viewModel.t("autoBackupOn", mapOf("folder" to it)) } ?: viewModel.t("autoBackupOff"),
            color = colors.mutedForeground, fontSize = 12.sp
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ActionChip(Icons.Default.Folder, viewModel.t(if (folderLabel == null) "chooseBackupFolder" else "changeFolder"), Modifier.weight(1f)) { pickFolder.launch(null) }
            if (folderLabel != null) {
                ActionChip(Icons.Default.Backup, viewModel.t("backupNow"), Modifier.weight(1f), enabled = !busy) {
                    scope.launch {
                        busy = true
                        val ok = AutoBackup.runNow(context)
                        busy = false
                        Toast.makeText(context, viewModel.t(if (ok) "backupSaved" else "dataExportFailed"), Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
        if (folderLabel != null) {
            TextButton(onClick = { AutoBackup.clearFolder(context); folderLabel = null }) {
                Text(viewModel.t("turnOffAutoBackup"), color = colors.mutedForeground, fontSize = 12.sp)
            }
        }

        HorizontalDivider(color = colors.border)
        Text(viewModel.t("backupRestoreSubtitle"), fontSize = 12.sp, color = colors.mutedForeground)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ActionChip(Icons.Default.Upload, viewModel.t("exportBackup"), Modifier.weight(1f), enabled = !busy) {
                exportLauncher.launch("bhojnify-backup-${LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmm"))}.zip")
            }
            ActionChip(Icons.Default.Download, viewModel.t("importBackup"), Modifier.weight(1f), enabled = !busy) {
                importLauncher.launch(arrayOf("application/zip", "application/json", "*/*"))
            }
        }
    }

    preview?.let { (uri, p) ->
        val fewer = p.state.customers.size < state.customers.size
        AlertDialog(
            onDismissRequest = { preview = null },
            icon = { Icon(Icons.Default.Restore, null) },
            title = { Text(viewModel.t("restoreConfirmTitle")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(viewModel.t("restoreSummary", mapOf(
                        "customers" to p.state.customers.size, "payments" to p.state.payments.size,
                        "expenses" to p.state.expenses.size, "photos" to p.photoCount
                    )))
                    p.lastChange?.let { Text(viewModel.t("restoreLastChange", mapOf("date" to it)), fontSize = 12.sp) }
                    Text(viewModel.t("restoreReplaceWarning", mapOf("customers" to state.customers.size)), fontSize = 12.sp, color = if (fewer) colors.destructive else colors.mutedForeground, fontWeight = if (fewer) FontWeight.Bold else FontWeight.Normal)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    preview = null
                    scope.launch {
                        busy = true
                        withContext(Dispatchers.IO) {
                            BackupManager.createRestorePoint(context)
                            BackupManager.restorePhotos(context, uri)
                        }
                        viewModel.replaceState(p.state)
                        busy = false
                        Toast.makeText(context, viewModel.t("dataImportSuccess"), Toast.LENGTH_SHORT).show()
                    }
                }) { Text(viewModel.t("restore"), color = colors.destructive, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { preview = null }) { Text(viewModel.t("cancel")) } }
        )
    }
}

/** App lock, audit password health, daily alerts and the crash report. */
@Composable
fun SecuritySection(viewModel: MessViewModel, onChangeAuditPassword: () -> Unit) {
    val colors = BhojnifyTheme.colors
    val context = LocalContext.current
    val state by viewModel.state.collectAsState()
    var lockEnabled by remember { mutableStateOf(AppLock.isEnabled(context)) }
    var biometric by remember { mutableStateOf(AppLock.biometricEnabled(context)) }
    var alerts by remember { mutableStateOf(DailyAlerts.isEnabled(context)) }
    var showPinDialog by remember { mutableStateOf(false) }
    var hasReport by remember { mutableStateOf(ShareFiles.hasErrorReport(context)) }
    val auditDefault = remember(state.auditPasswordHash, state.profile.messName) { viewModel.auditPasswordIsDefault() }

    SectionHeading(title = viewModel.t("securityAndAlerts"))
    SettingsCard {
        ToggleRow(viewModel.t("appLock"), viewModel.t("appLockDetail"), lockEnabled) { on ->
            if (on) showPinDialog = true
            else { AppLock.disable(context); lockEnabled = false; biometric = false }
        }
        if (lockEnabled) {
            if (AppLock.biometricAvailable(context)) {
                ToggleRow(viewModel.t("useFingerprint"), viewModel.t("fingerprintDetail"), biometric) {
                    AppLock.setBiometricEnabled(context, it); biometric = it
                }
            }
            TextButton(onClick = { showPinDialog = true }) { Text(viewModel.t("changePin"), color = colors.primary) }
        }
        if (auditDefault) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colors.accent).tappable(onClick = onChangeAuditPassword).padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Warning, null, tint = colors.accentForeground)
                Text(viewModel.t("auditPasswordDefaultWarning"), color = colors.accentForeground, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            }
        }
        HorizontalDivider(color = colors.border)
        ToggleRow(viewModel.t("dailyAlerts"), viewModel.t("dailyAlertsDetail"), alerts) {
            DailyAlerts.setEnabled(context, it); alerts = it
        }
        if (hasReport) {
            HorizontalDivider(color = colors.border)
            Text(viewModel.t("errorReportDetail"), color = colors.mutedForeground, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionChip(Icons.Default.BugReport, viewModel.t("shareErrorReport"), Modifier.weight(1f)) {
                    ShareFiles.errorReport(context)?.let { ShareFiles.share(context, it, "text/plain", viewModel.t("shareErrorReport")) }
                }
                ActionChip(Icons.Default.DeleteSweep, viewModel.t("clear"), Modifier.weight(1f)) {
                    ShareFiles.clearErrorReport(context); hasReport = false
                }
            }
        }
    }

    if (showPinDialog) {
        var first by remember { mutableStateOf("") }
        var second by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text(viewModel.t("setPin")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(viewModel.t("setPinDetail"), fontSize = 12.sp)
                    listOf(first to { v: String -> first = v }, second to { v: String -> second = v }).forEachIndexed { i, (value, set) ->
                        OutlinedTextField(
                            value = value,
                            onValueChange = { v -> if (v.length <= PIN_LENGTH && v.all(Char::isDigit)) { set(v); error = null } },
                            label = { Text(viewModel.t(if (i == 0) "newPin" else "confirmPin")) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            isError = error != null
                        )
                    }
                    error?.let { Text(it, color = colors.destructive, fontSize = 12.sp) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    when {
                        first.length != PIN_LENGTH -> error = viewModel.t("pinLengthError", mapOf("length" to PIN_LENGTH))
                        first != second -> error = viewModel.t("pinMismatch")
                        else -> {
                            AppLock.setPin(context, first)
                            lockEnabled = true
                            showPinDialog = false
                            Toast.makeText(context, viewModel.t("pinSaved"), Toast.LENGTH_SHORT).show()
                        }
                    }
                }) { Text(viewModel.t("save")) }
            },
            dismissButton = { TextButton(onClick = { showPinDialog = false }) { Text(viewModel.t("cancel")) } }
        )
    }
}
