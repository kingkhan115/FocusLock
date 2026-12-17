package com.focuslock.app.service

import android.app.job.JobParameters
import android.app.job.JobService
import com.focuslock.app.FocusLockApp
import com.focuslock.app.lockdown.SessionManager
import com.focuslock.app.lockdown.Store

/**
 * Third, independent trigger for the end of the post-lockdown icon window.
 *
 * The window normally ends via the exact alarm ([com.focuslock.app.receiver.ShowIconReceiver])
 * and, as a backup, via the accessibility-service heartbeat. Both can fail on
 * real phones: MIUI/HyperOS and ColorOS battery savers drop alarms, and an OEM
 * can freeze or unbind the accessibility service. Without a third trigger the
 * icon would stay in the disabled state indefinitely — the app looks
 * uninstalled and the user cannot open it at all.
 *
 * A JobScheduler job survives process death (and a reboot when persisted) and
 * needs no exact-alarm permission, so it is the last line of defence. The job
 * re-schedules itself while the window is still open, and the handler is
 * idempotent, so running all three triggers is harmless.
 */
class ShowIconJobService : JobService() {

    override fun onStartJob(params: JobParameters?): Boolean {
        Store.init(this)
        try {
            SessionManager.onPostLockHideExpired(this)
            val until = Store.postLockHideUntil.value
            val wait = until - System.currentTimeMillis()
            if (until > 0L && wait > 0L) {
                // Dispatched early (Doze wake-up, clock jump): keep watching.
                SessionManager.scheduleIconWindowBackstop(this, wait)
            }
        } catch (t: Throwable) {
            FocusLockApp.logError("ShowIconJob", t)
        }
        // Work is done synchronously; nothing to keep the job alive for.
        return false
    }

    override fun onStopJob(params: JobParameters?): Boolean = false
}
