package com.focuslock.app

import android.app.Application
import android.content.Context
import com.focuslock.app.lockdown.Store
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Application base: state init plus an always-on error log.
 *
 * There is no logcat access during testing, so every uncaught crash and every
 * swallowed-but-interesting error is appended to filesDir/crash.log (bounded).
 * Settings → Permissions → Diagnostics shows its tail, which turns "it doesn't
 * work" into an exact stack trace without needing a computer.
 */
class FocusLockApp : Application() {

    private var previousHandler: Thread.UncaughtExceptionHandler? = null

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(com.focuslock.app.lockdown.LocaleHelper.wrap(base))
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        Store.init(this)
        // Safety net for the drawer entry: whatever process this is, if no
        // session and no post-lock window is active the icon must be visible,
        // and if one is active it must be hidden. Covers crashes, OEM wipes
        // of component state and installs upgraded from the activity-disabling
        // builds. Never allowed to take the process down.
        try {
            com.focuslock.app.lockdown.SessionManager.enforceIconState(this)
        } catch (t: Throwable) {
            logError("app-onCreate-icon", t)
        }
        previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            logError("CRASH ${thread.name}", error)
            previousHandler?.uncaughtException(thread, error)
        }
    }

    companion object {
        private const val LOG_FILE = "crash.log"
        private const val MAX_LOG_BYTES = 40_000L

        private var instance: FocusLockApp? = null

        /** Append a non-fatal error (tagged, timestamped) to the on-device log. */
        fun logError(where: String, error: Throwable) {
            try {
                val app = instance ?: return
                val file = File(app.filesDir, LOG_FILE)
                val stamp = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(Date())
                file.appendText("=== $stamp  $where\n${error.stackTraceToString()}\n\n")
                if (file.length() > MAX_LOG_BYTES) {
                    val kept = file.readText().takeLast((MAX_LOG_BYTES / 2).toInt())
                    file.writeText(kept)
                }
            } catch (_: Exception) {
                // Logging must never take the app down.
            }
        }

        /** One-line info entry in the same on-device log (icon state etc.). */
        fun logInfo(what: String) {
            try {
                val app = instance ?: return
                val file = File(app.filesDir, LOG_FILE)
                val stamp = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(Date())
                file.appendText("=== $stamp  INFO $what\n")
                if (file.length() > MAX_LOG_BYTES) {
                    val kept = file.readText().takeLast((MAX_LOG_BYTES / 2).toInt())
                    file.writeText(kept)
                }
            } catch (_: Exception) {
            }
        }

        /** Tail of the on-device error log for the Diagnostics screen. */
        fun readLog(context: Context): String = try {
            val file = File(context.filesDir, LOG_FILE)
            if (file.exists()) file.readText().takeLast(4_000) else ""
        } catch (_: Exception) {
            ""
        }

        fun clearLog(context: Context) {
            try {
                File(context.filesDir, LOG_FILE).delete()
            } catch (_: Exception) {
            }
        }
    }
}
