package com.ni83.commander

import android.app.Application
import android.content.Context
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Saves what made the app close (the error and where it happened) to the phone, so the next
 * launch can show it with a Copy button: no cable or logcat needed to report a crash.
 */
object CrashLog {
    private const val FILE = "last_crash.txt"

    fun install(app: Application, versionName: String) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { File(app.filesDir, FILE).writeText(report(versionName, thread, error)) }
            previous?.uncaughtException(thread, error)
        }
    }

    /** The saved crash, or null when the app didn't crash last time. */
    fun read(context: Context): String? = runCatching { File(context.filesDir, FILE).takeIf { it.exists() }?.readText() }.getOrNull()

    fun clear(context: Context) {
        runCatching { File(context.filesDir, FILE).delete() }
    }

    private fun report(versionName: String, thread: Thread, error: Throwable): String {
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        // A stack overflow repeats the same few lines thousands of times: the top of it says enough.
        val trace = error.stackTraceToString().lines().take(120).joinToString("\n")
        return "Commander Helper $versionName, Android ${Build.VERSION.RELEASE} (${Build.MODEL})\n$time, thread ${thread.name}\n\n$trace"
    }
}
