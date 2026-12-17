package com.focuslock.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import androidx.core.app.NotificationCompat
import com.focuslock.app.R
import com.focuslock.app.lockdown.Mode
import com.focuslock.app.lockdown.SessionManager
import com.focuslock.app.lockdown.Store
import com.focuslock.app.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

/**
 * Foreground service that owns the session while it runs:
 *  - shows the ongoing countdown notification (no stop action, by design),
 *  - re-arms the exact release alarm if the process restarted,
 *  - watches the clock every second and releases the moment time is up even
 *    if the exact alarm was denied by the system,
 *  - tracks in-call state so the touch-blocking overlay steps aside for the
 *    dialer during an allowed emergency call.
 */
class LockdownService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var tickerStarted = false
    private var callListener: Any? = null

    /** Waking the screen during a full lockdown must bring the lockdown
     *  screen back even if the OEM suppressed our background activity start. */
    private val screenOnReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context, intent: Intent) {
            if (Store.session.value?.mode == Mode.FULL) {
                SessionManager.reassertLockScreen(context)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        val filter = android.content.IntentFilter(android.content.Intent.ACTION_SCREEN_ON)
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            registerReceiver(screenOnReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(screenOnReceiver, filter)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Must reach startForeground() promptly after startForegroundService().
        startForeground(NOTIF_ID, buildNotification(remainingLabel()))
        registerCallStateListener()

        val session = Store.session.value
        if (session == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (session.mode == Mode.FULL) {
            // Re-assert the lockdown screen (covers: service restarted, user
            // somehow navigated away before the accessibility service kicked
            // in). Deliberately does NOT restart this service.
            SessionManager.reassertLockScreen(applicationContext)
        }
        if (!tickerStarted) {
            tickerStarted = true
            scope.launch {
                var lastReassert = 0L
                var lastIconCheck = 0L
                while (true) {
                    val s = Store.session.value
                    if (s == null) break
                    val remaining = Store.remainingMs(s)
                    if (remaining <= 0L) {
                        SessionManager.release(applicationContext, "ticker")
                        break
                    }
                    // A session must keep Focus's own drawer entry off. Some
                    // OEM package managers reset component state when the app
                    // process is reshuffled, so re-assert it once a minute
                    // (the shield heartbeat does the same from its side).
                    val iconNow = android.os.SystemClock.elapsedRealtime()
                    if (iconNow - lastIconCheck >= 60_000L) {
                        lastIconCheck = iconNow
                        try {
                            SessionManager.reassertIcon(applicationContext, force = true)
                        } catch (t: Throwable) {
                            com.focuslock.app.FocusLockApp.logError("ticker-icon", t)
                        }
                    }
                    // If anything stole the top from the lockdown screen
                    // (Home key with the shield dead, OEM bounce, crash),
                    // pull it back — at most once a second.
                    if (s.mode == Mode.FULL &&
                        !Store.lockScreenVisible.value &&
                        !Store.callActive.value
                    ) {
                        val now = android.os.SystemClock.elapsedRealtime()
                        if (now - lastReassert >= 1000L) {
                            lastReassert = now
                            SessionManager.reassertLockScreen(applicationContext)
                        }
                    }
                    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    nm.notify(NOTIF_ID, buildNotification(formatDuration(remaining)))
                    delay(1000)
                }
                stopSelf()
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        try {
            unregisterReceiver(screenOnReceiver)
        } catch (_: Exception) {
        }
        unregisterCallStateListener()
        scope.cancel()
        super.onDestroy()
    }

    // -------------------------------------------------------------- calls

    /**
     * During a full lockdown the overlay eats every touch, which would also
     * stop the user answering an allowed call. The call-state listener flips
     * Store.callActive and the overlay temporarily stops consuming input.
     */
    private fun registerCallStateListener() {
        if (callListener != null) return
        val tm = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        try {
            val cb = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
                override fun onCallStateChanged(state: Int) {
                    Store.callActive.value = state != TelephonyManager.CALL_STATE_IDLE
                }
            }
            tm.registerTelephonyCallback(Executors.newSingleThreadExecutor(), cb)
            callListener = cb
        } catch (_: SecurityException) {
            // READ_PHONE_STATE not granted: the user can grant it from the
            // app's permission card; until then a call cannot step the
            // overlay aside.
        } catch (_: Exception) {
        }
    }

    private fun unregisterCallStateListener() {
        val listener = callListener ?: return
        callListener = null
        val tm = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        try {
            if (listener is TelephonyCallback) {
                tm.unregisterTelephonyCallback(listener)
            }
        } catch (_: Exception) {
        }
        Store.callActive.value = false
    }

    // ------------------------------------------------------- notification

    private fun createChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL,
                getString(R.string.notification_channel_session),
                NotificationManager.IMPORTANCE_LOW
            ).apply { setShowBadge(false) }
        )
    }

    private fun buildNotification(label: String): Notification {
        val content = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val modeLabel = getString(
            when (Store.session.value?.mode) {
                Mode.FULL -> R.string.notif_full
                Mode.APPBLOCK -> R.string.notif_block
                else -> R.string.notif_block
            }
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_focus)
            .setContentTitle(modeLabel)
            .setContentText(label)
            .setContentIntent(content)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun remainingLabel(): String =
        formatDuration(Store.session.value?.let { Store.remainingMs(it) } ?: 0L)

    companion object {
        private const val CHANNEL = "focuslock_session"
        private const val NOTIF_ID = 42

        /** "2h 05m 03s" style label shared with the UI. */
        fun formatDuration(ms: Long): String {
            val totalSec = (ms / 1000).coerceAtLeast(0)
            val h = totalSec / 3600
            val m = (totalSec % 3600) / 60
            val s = totalSec % 60
            return if (h > 0) "%d:%02d:%02d".format(h, m, s)
            else "%02d:%02d".format(m, s)
        }
    }
}
