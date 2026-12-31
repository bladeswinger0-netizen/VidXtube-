package app.vidxtube

import android.app.Application
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Persists the last uncaught app exception so device-only crashes can be
 * diagnosed without requiring ADB or a desktop logcat session.
 */
class VidXtubeApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, failure ->
            runCatching {
                val report = File(filesDir, CRASH_REPORT_FILE)
                val stack = StringWriter().also { writer ->
                    PrintWriter(writer).use { it.println(failure.stackTraceToString()) }
                }.toString()
                val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US)
                    .format(Date())
                report.writeText(
                    "VidXtube last uncaught exception\n" +
                        "Time: $timestamp\n" +
                        "Thread: ${thread.name} (${thread.id})\n" +
                        "Exception: ${failure.javaClass.name}\n\n" +
                        stack.take(MAX_REPORT_CHARS)
                )
            }
            previous?.uncaughtException(thread, failure)
        }
    }

    companion object {
        const val CRASH_REPORT_FILE = "last-crash-report.txt"
        private const val MAX_REPORT_CHARS = 120_000
    }
}
