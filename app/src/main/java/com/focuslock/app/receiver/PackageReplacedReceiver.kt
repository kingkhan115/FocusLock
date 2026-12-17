package com.focuslock.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.focuslock.app.lockdown.SessionManager
import com.focuslock.app.lockdown.Store

/**
 * Runs when this APK is updated over an older install.
 *
 * Why it matters for the launcher icon: an app update cancels AlarmManager
 * alarms and JobScheduler jobs, and the runtime component state of
 * `.ui.LauncherAlias` survives from the previous build. Builds <= v1.28
 * declared the alias `android:enabled="true"`, while v1.29 declares it
 * disabled by default to suppress Android 10+'s synthetic "App info" launcher
 * entry. If the old install never wrote an explicit ENABLED state, the alias
 * is suddenly back to DEFAULT (= disabled with the new manifest) and the icon
 * vanishes. Re-asserting here (plus re-arming the session / post-lock window
 * timers that the update cancelled) makes an in-place update seamless.
 */
class PackageReplacedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        Store.init(context)
        SessionManager.enforceIconState(context)
        if (Store.session.value != null) {
            SessionManager.ensureEngaged(context)
        } else {
            SessionManager.reschedulePostLockHide(context)
        }
    }
}
