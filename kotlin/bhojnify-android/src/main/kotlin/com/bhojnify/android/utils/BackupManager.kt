package com.bhojnify.android.utils

import android.content.Context
import android.net.Uri
import com.bhojnify.core.model.MessState
import com.bhojnify.core.model.StateMigrations
import kotlinx.serialization.json.Json
import java.io.InputStream
import java.io.OutputStream

object BackupManager {
    val jsonSerializer = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun exportData(context: Context, uri: Uri, state: MessState): Boolean {
        return try {
            val outputStream: OutputStream? = context.contentResolver.openOutputStream(uri)
            val jsonString = jsonSerializer.encodeToString(MessState.serializer(), state)
            outputStream?.use { it.write(jsonString.toByteArray(Charsets.UTF_8)); it.flush() } ?: return false
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun importData(context: Context, uri: Uri, current: MessState? = null): MessState? {
        return try {
            val inputStream: InputStream? = context.contentResolver.openInputStream(uri)
            val jsonString = inputStream?.bufferedReader()?.use { it.readText() } ?: return null
            val imported = StateMigrations.migrate(jsonSerializer.decodeFromString<MessState>(jsonString))
            if (current != null && current.customers.isNotEmpty() && imported.customers.isEmpty()) return null
            imported
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
}
