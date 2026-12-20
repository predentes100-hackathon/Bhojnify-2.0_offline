package com.bhojnify.android.utils

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

/**
 * Daily automatic backup into a folder the owner picks once (SD card, USB drive, Downloads, a synced folder…).
 * Keeps the newest [KEEP] backups in that folder. Any successful backup, manual or automatic, updates [lastBackup].
 */
object AutoBackup {
    private const val PREFS = "bhojnify_backup"
    private const val KEY_FOLDER = "folder"
    private const val KEY_LAST = "last_backup_ms"
    private const val WORK = "auto_backup"
    private const val PREFIX = "bhojnify-backup-"
    private const val KEEP = 14

    private val _lastBackup = MutableStateFlow<Long?>(null)
    private var loaded = false

    fun lastBackup(context: Context): StateFlow<Long?> {
        if (!loaded) {
            _lastBackup.value = prefs(context).getLong(KEY_LAST, 0L).takeIf { it > 0 }
            loaded = true
        }
        return _lastBackup
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun folder(context: Context): Uri? = prefs(context).getString(KEY_FOLDER, null)?.let(Uri::parse)

    fun folderLabel(context: Context): String? = folder(context)?.let { uri ->
        runCatching { DocumentsContract.getTreeDocumentId(uri).substringAfter(':').ifBlank { "/" } }.getOrNull()
    }

    fun setFolder(context: Context, tree: Uri) {
        context.contentResolver.takePersistableUriPermission(
            tree, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        )
        prefs(context).edit().putString(KEY_FOLDER, tree.toString()).apply()
        // The caller runs a backup right away, so the first scheduled run waits a day (otherwise both fire at once).
        schedule(context, firstRunDelayDays = 1, replace = true)
    }

    fun clearFolder(context: Context) {
        folder(context)?.let { uri ->
            runCatching {
                context.contentResolver.releasePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
        }
        prefs(context).edit().remove(KEY_FOLDER).apply()
        WorkManager.getInstance(context).cancelUniqueWork(WORK)
    }

    fun markBackedUp(context: Context) {
        val now = System.currentTimeMillis()
        prefs(context).edit().putLong(KEY_LAST, now).apply()
        _lastBackup.value = now
        loaded = true
    }

    fun schedule(context: Context, firstRunDelayDays: Long = 0, replace: Boolean = false) {
        if (folder(context) == null) return
        val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(1, TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiresStorageNotLow(true).build())
            .setInitialDelay(firstRunDelayDays, TimeUnit.DAYS)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK, if (replace) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP, request
        )
    }

    /** Writes one backup into the chosen folder now. Returns false if no folder is set or writing failed. */
    suspend fun runNow(context: Context): Boolean = withContext(Dispatchers.IO) {
        val tree = folder(context) ?: return@withContext false
        val state = BackupManager.readSavedState(context) ?: return@withContext false
        runCatching {
            val resolver = context.contentResolver
            val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val name = PREFIX + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmmss")) + ".zip"
            val doc = DocumentsContract.createDocument(resolver, parent, "application/zip", name) ?: return@runCatching false
            resolver.openOutputStream(doc, "wt")?.use { BackupManager.writeBackup(context, it, state) } ?: return@runCatching false
            prune(context, tree)
            markBackedUp(context)
            true
        }.getOrElse { it.printStackTrace(); false }
    }

    private fun prune(context: Context, tree: Uri) {
        val resolver = context.contentResolver
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val backups = mutableListOf<Pair<String, String>>() // name, documentId
        resolver.query(children, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_DOCUMENT_ID), null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val name = c.getString(0) ?: continue
                if (name.startsWith(PREFIX) && name.endsWith(".zip")) backups += name to c.getString(1)
            }
        }
        // Names embed a sortable timestamp, so name order is age order.
        backups.sortedByDescending { it.first }.drop(KEEP).forEach { (_, id) ->
            runCatching { DocumentsContract.deleteDocument(resolver, DocumentsContract.buildDocumentUriUsingTree(tree, id)) }
        }
    }
}

class AutoBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (AutoBackup.folder(applicationContext) == null) return Result.success()
        return if (AutoBackup.runNow(applicationContext)) Result.success() else Result.retry()
    }
}
