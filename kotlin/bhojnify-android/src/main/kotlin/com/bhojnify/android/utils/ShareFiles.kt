package com.bhojnify.android.utils

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.FileProvider
import java.io.File

/** Writes files into cache/shared and opens the Android share sheet (WhatsApp, Gmail, Files…). */
object ShareFiles {
    fun dir(context: Context): File = File(context.cacheDir, "shared").apply { mkdirs() }

    fun share(context: Context, file: File, mime: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, chooserTitle).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Crash log with device details prepended, ready to send to the developer. Null when there is no log. */
    fun errorReport(context: Context): File? {
        val log = File(context.filesDir, "crash.log")
        if (!log.exists() || log.length() == 0L) return null
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        val header = buildString {
            appendLine("Bhojnify ${info.versionName}")
            appendLine("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("----")
        }
        return File(dir(context), "bhojnify-error-report.txt").apply { writeText(header + log.readText()) }
    }

    fun hasErrorReport(context: Context) = File(context.filesDir, "crash.log").let { it.exists() && it.length() > 0 }
    fun clearErrorReport(context: Context) { File(context.filesDir, "crash.log").delete() }
}
