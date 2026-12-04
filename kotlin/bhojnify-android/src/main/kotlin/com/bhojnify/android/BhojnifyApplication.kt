package com.bhojnify.android

import android.app.Application
import java.io.File

class BhojnifyApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val file = File(filesDir, "crash.log")
                val message = buildString {
                    append("Thread: ").append(thread.name).append('\n')
                    append(throwable.stackTraceToString()).append('\n')
                }
                val existing = if (file.exists()) file.readText() else ""
                file.writeText((existing + message).takeLast(200_000))
            }
            previous?.uncaughtException(thread, throwable)
        }
    }
}
