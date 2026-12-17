package com.focuslock.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.focuslock.app.lockdown.SessionManager
import com.focuslock.app.lockdown.Store

/**
 * Ends the 5-minute post-lockdown icon-hide window.
 *
 * The alarm is only one of two triggers: the accessibility-service heartbeat
 * calls the same handler, so a denied exact alarm, an OEM alarm killer or
 * Doze cannot keep the icon hidden past its window.
 */
class ShowIconReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        Store.init(context)
        SessionManager.onPostLockHideExpired(context)
    }
}
