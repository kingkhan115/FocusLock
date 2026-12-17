package com.focuslock.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.focuslock.app.lockdown.SessionManager
import com.focuslock.app.lockdown.Store

/**
 * After a reboot every AlarmManager alarm is gone, so the persisted session is
 * re-engaged here: alarm re-armed for the original end time, foreground
 * service restarted, and (for full lockdown) the lockdown screen back on top.
 * An already-expired session is released instead.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        Store.init(context)
        if (Store.session.value != null) {
            SessionManager.ensureEngaged(context)
        } else {
            // Re-arms the post-lock window, or brings the icon back when the
            // window ended while the phone was off.
            SessionManager.reschedulePostLockHide(context)
        }
    }
}
