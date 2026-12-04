package com.bhojnify.android.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

object PhotoStorage {
    fun copyToAppStorage(context: Context, source: Uri): String? = runCatching {
        val directory = File(context.filesDir, "photos").apply { mkdirs() }
        val fileName = "${UUID.randomUUID()}.jpg"
        val destination = File(directory, fileName)
        val bitmap = context.contentResolver.openInputStream(source).use { input -> BitmapFactory.decodeStream(input) }
            ?: return null
        val scaled = if (bitmap.width > 800 || bitmap.height > 800) {
            val scale = minOf(800f / bitmap.width, 800f / bitmap.height)
            Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt(), (bitmap.height * scale).toInt(), true)
        } else bitmap
        FileOutputStream(destination).use { output ->
            scaled.compress(Bitmap.CompressFormat.JPEG, 80, output)
            output.fd.sync()
        }
        if (scaled !== bitmap) scaled.recycle()
        bitmap.recycle()
        "photos/$fileName"
    }.getOrNull()

    fun resolve(context: Context, imageUri: String?): Any? {
        if (imageUri.isNullOrBlank()) return null
        return if (imageUri.startsWith("content://") || imageUri.startsWith("file://")) imageUri
        else File(context.filesDir, imageUri)
    }

    fun delete(context: Context, imageUri: String?) {
        if (imageUri.isNullOrBlank() || imageUri.contains("..")) return
        File(context.filesDir, imageUri).delete()
    }
}
