package com.bhojnify.android.utils

import android.content.Context
import android.net.Uri
import com.bhojnify.core.model.MessState
import com.bhojnify.core.model.StateMigrations
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Backups are a .zip holding the state JSON plus every referenced customer photo, so a restore on a new
 * phone brings the photos back too. Plain .json backups from older versions can still be imported.
 */
object BackupManager {
    val json = Json { prettyPrint = false; ignoreUnknownKeys = true; encodeDefaults = true }

    private const val STATE_ENTRY = "bhojnify_state.json"
    private const val PHOTO_PREFIX = "photos/"
    private val SAFE_PHOTO = Regex("photos/[A-Za-z0-9_-]+\\.jpg")
    const val STATE_FILE = "messmate_state.json"

    data class Preview(
        val state: MessState,
        val photoCount: Int,
        val lastChange: String?
    )

    fun writeBackup(context: Context, out: OutputStream, state: MessState) {
        ZipOutputStream(BufferedOutputStream(out)).use { zip ->
            zip.putNextEntry(ZipEntry(STATE_ENTRY))
            zip.write(json.encodeToString(MessState.serializer(), state).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            state.customers.mapNotNull { it.imageUri }.filter { SAFE_PHOTO.matches(it) }.distinct().forEach { path ->
                val file = File(context.filesDir, path)
                if (file.exists()) {
                    zip.putNextEntry(ZipEntry(path))
                    file.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
            zip.finish()
        }
    }

    fun exportData(context: Context, uri: Uri, state: MessState): Boolean = runCatching {
        // "wt" truncates: plain "w" can leave stale bytes after a shorter export, producing a corrupt backup.
        val out = context.contentResolver.openOutputStream(uri, "wt") ?: return false
        out.use { writeBackup(context, it, state) }
        AutoBackup.markBackedUp(context)
        true
    }.getOrElse { it.printStackTrace(); false }

    /** Reads a backup without applying it, so the owner can review what it contains first. */
    fun readBackup(context: Context, uri: Uri): Preview? = runCatching {
        val input = context.contentResolver.openInputStream(uri) ?: return null
        BufferedInputStream(input).use { stream ->
            stream.mark(4)
            val isZip = stream.read() == 'P'.code && stream.read() == 'K'.code
            stream.reset()
            var state: MessState? = null
            var photos = 0
            if (isZip) {
                ZipInputStream(stream).use { zip ->
                    generateSequence { zip.nextEntry }.forEach { entry ->
                        when {
                            entry.name == STATE_ENTRY -> state = decode(zip.readBytes().toString(Charsets.UTF_8))
                            SAFE_PHOTO.matches(entry.name) -> photos++
                        }
                    }
                }
            } else {
                state = decode(stream.readBytes().toString(Charsets.UTF_8))
            }
            state?.let { Preview(it, photos, it.auditLog.lastOrNull()?.timestamp?.take(16)?.replace('T', ' ')) }
        }
    }.getOrElse { it.printStackTrace(); null }

    private fun decode(text: String): MessState = StateMigrations.migrate(json.decodeFromString(MessState.serializer(), text))

    /** Extracts photos from a zip backup. Only plain photo file names are accepted (no zip-slip paths). */
    fun restorePhotos(context: Context, uri: Uri) {
        runCatching {
            val dir = File(context.filesDir, "photos").apply { mkdirs() }
            context.contentResolver.openInputStream(uri)?.use { input ->
                ZipInputStream(BufferedInputStream(input)).use { zip ->
                    generateSequence { zip.nextEntry }.filter { SAFE_PHOTO.matches(it.name) }.forEach { entry ->
                        val target = File(dir, entry.name.removePrefix(PHOTO_PREFIX))
                        if (!target.exists()) target.outputStream().use { zip.copyTo(it) }
                    }
                }
            }
        }
    }

    /** Copies the current data aside before a restore replaces it. Keeps the newest 3. */
    fun createRestorePoint(context: Context): File? = runCatching {
        val source = File(context.filesDir, STATE_FILE)
        if (!source.exists()) return null
        val dir = File(context.filesDir, "restore-points").apply { mkdirs() }
        val target = File(dir, "before-restore-${System.currentTimeMillis()}.json")
        source.copyTo(target)
        dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(3)?.forEach { it.delete() }
        target
    }.getOrNull()

    /** Reads the saved state straight from disk (used by background jobs that don't own the repository). */
    fun readSavedState(context: Context): MessState? = runCatching {
        val file = File(context.filesDir, STATE_FILE)
        if (!file.exists()) null else decode(file.readText(Charsets.UTF_8))
    }.getOrNull()
}
