package com.focuslock.app.lockdown

import android.app.ActivityManager
import android.app.AlarmManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.telecom.TelecomManager
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.focuslock.app.FocusLockApp
import com.focuslock.app.receiver.ReleaseReceiver
import com.focuslock.app.service.LockdownService
import com.focuslock.app.service.ShowIconJobService
import com.focuslock.app.ui.LockActivity
import com.focuslock.app.R

/**
 * Starts, sustains and releases lockdown sessions.
 *
 * Every entry point (UI, alarm, boot, foreground service) funnels through
 * here, and every method is idempotent: calling [ensureEngaged] twice or from
 * three different components is harmless. The timer itself is an absolute
 * end timestamp plus an exact alarm, never a decrementing counter, so a
 * killed process or a reboot cannot lose it.
 */
object SessionManager {

    private const val ALARM_REQUEST = 1001
    private const val SHOW_ICON_REQUEST = 1002

    /** JobScheduler id for the icon-window backstop. */
    private const val SHOW_ICON_JOB_ID = 4210
    private const val POST_LOCK_HIDE_MS = IconRules.POST_LOCK_HIDE_MS
    private const val MIN_WHITELIST = 1

    /**
     * The drawer entry: the MAIN/LAUNCHER filter lives on an `<activity-alias>`
     * declared `android:enabled="false"` in the manifest, not on MainActivity.
     *
     * Why the manifest default must be disabled: since Android 10 LauncherApps
     * synthesises a "hidden app" entry (pointing at App info, drawn with the
     * app's own icon) whenever a package has no runtime-enabled launcher
     * component BUT still declares a manifest-enabled MAIN/LAUNCHER component
     * and requests any permission (LauncherAppsService.shouldShowSyntheticActivity
     * -> hasDefaultEnableLauncherActivity reads ActivityInfo.enabled, which is
     * the manifest default, not setComponentEnabledSetting's runtime state).
     * With the old `enabled="true"` declaration, disabling the alias therefore
     * left a synthetic FocusLock icon in the drawer for the entire session
     * (and tapping it opened App info). Declaring it disabled by default makes
     * the synthetic entry impossible, so runtime ENABLED/DISABLED cleanly shows
     * and hides the real icon on every brand. Keep MainActivity filter-less and
     * always enabled so notification taps, the accessibility jump and the
     * in-app uninstall gate keep working while the icon is hidden.
     */
    private const val LAUNCHER_ALIAS = "com.focuslock.app.ui.LauncherAlias"

    val requiredWhitelistSize: Int get() = MIN_WHITELIST

    /**
     * Diagnostics: remembers the last icon outcome so the periodic re-assert
     * does not fill the on-device log with identical lines.
     */
    private var lastIconHiddenLogged: Boolean? = null

    /** Rate limit for the launcher-cache nudge (ms, monotonic clock). */
    private const val LAUNCHER_NUDGE_MIN_GAP_MS = 3_000L
    private var lastLauncherNudge = 0L

    /** While a diagnostics "test hide" runs, the heartbeat must not undo it. */
    private var testHideUntil = 0L


    fun whitelistReady(): Boolean = Store.whitelist.value.size >= MIN_WHITELIST

    // ---------------------------------------------------------------- start

    /**
     * Starts a session. Returns null on success, or a user-facing error
     * message when the preconditions are not met.
     */
    fun start(context: Context, mode: Mode, durationMs: Long, blockedPackages: Set<String>): String? {
        if (Store.session.value != null) return context.getString(R.string.err_session_running)
        if (durationMs <= 0) return context.getString(R.string.err_duration_zero)
        if (mode == Mode.FULL && !whitelistReady()) {
            return context.getString(R.string.err_whitelist_min, MIN_WHITELIST)
        }
        // "Enabled" in Accessibility settings is not enough: after an app
        // update the system keeps the toggle on but never (re)starts the
        // service. Without it the touch overlay and key filter do not exist,
        // so refuse to start rather than pretend to lock.
        if (!isShieldAlive(context)) {
            return context.getString(R.string.err_shield_dead)
        }

        val nowWall = System.currentTimeMillis()
        val session = Session(
            mode = mode,
            startWall = nowWall,
            endWall = nowWall + durationMs,
            startElapsed = SystemClock.elapsedRealtime(),
            durationMs = durationMs,
            blockedPackages = if (mode == Mode.APPBLOCK) blockedPackages else emptySet()
        )
        Store.saveSession(session)
        saveLastDuration(context, session.mode, session.durationMs)
        hideBlockedApps(context, session)
        hideOwnLauncherIcon(context)
        scheduleRelease(context, session.endWall)
        try {
            ContextCompat.startForegroundService(
                context, Intent(context, LockdownService::class.java)
            )
        } catch (t: Throwable) {
            // e.g. background-FGS restriction: the exact alarm still releases
            // on time, and the shield overlay still blocks — but never crash
            // the app on the user's lock tap.
            FocusLockApp.logError("startForegroundService", t)
        }

        if (mode == Mode.FULL) {
            // Launch the lockdown screen straight from this foreground
            // activity, in its own fresh task. Deliberately NO lockNow()
            // here: locking the screen in the same beat used to race the
            // activity launch on some OEMs and the lockdown screen never
            // appeared. The screen itself is the barrier; keyguard adds
            // nothing against the owner of the phone (biometrics bypass it).
            try {
                context.startActivity(
                    Intent(context, LockActivity::class.java).addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    )
                )
            } catch (t: Throwable) {
                // If the screen cannot be shown, the shield overlay + key
                // filter still hold the phone. Log it, never crash.
                FocusLockApp.logError("launch LockActivity", t)
            }
        }
        runCatching {
            Toast.makeText(
                context,
                context.getString(
                    if (mode == Mode.FULL) R.string.started_full else R.string.started_block
                ),
                Toast.LENGTH_SHORT
            ).show()
        }
        return null
    }

    // --------------------------------------------------------------- release

    /** Last-used duration per mode, for outside-the-app quick starts. */
    fun lastDurationMs(context: Context, mode: Mode): Long {
        val key = if (mode == Mode.FULL) "last_full_ms" else "last_block_ms"
        val saved = context.getSharedPreferences(Store.PREFS, Context.MODE_PRIVATE)
            .getLong(key, 0L)
        if (saved > 0) return saved
        return if (mode == Mode.FULL) 30L * 60_000L else 60L * 60_000L
    }

    private fun saveLastDuration(context: Context, mode: Mode, durationMs: Long) {
        val key = if (mode == Mode.FULL) "last_full_ms" else "last_block_ms"
        context.getSharedPreferences(Store.PREFS, Context.MODE_PRIVATE)
            .edit().putLong(key, durationMs).apply()
    }

    /** Fired by ShowIconReceiver when the post-lock hide window ends. */
    fun onPostLockHideExpired(context: Context) {
        val now = System.currentTimeMillis()
        val until = Store.postLockHideUntil.value
        when (IconRules.windowAction(Store.session.value != null, until, now)) {
            IconRules.WindowAction.REARM -> {
                // Delivered early (inexact fallback alarm, clock jump): hold
                // the icon for the remaining part of the window.
                scheduleShowIcon(context, until)
            }
            IconRules.WindowAction.EXPIRE -> {
                Store.clearPostLockHide()
                cancelIconWindowSchedules(context)
                if (Store.session.value != null) {
                    // A new session started inside the window and owns the
                    // icon now: keep it hidden, the session re-asserts it.
                    hideOwnLauncherIcon(context)
                } else {
                    // The window is over: put the entry back AND rebuild the
                    // launcher, otherwise a cached drawer icon keeps pointing
                    // at the disabled component (tap -> App info).
                    showOwnLauncherIcon(context, refreshLauncher = true)
                }
            }
        }
    }

    /**
     * Backup for the 5-minute alarm, called from the components that are alive
     * anyway (accessibility-service heartbeat, foreground ticker). Exact
     * alarms can be denied on Android 14+ or dropped by OEM "battery saver"
     * builds; without this check the icon would stay hidden past its window.
     */
    fun checkPostLockWindow(context: Context) {
        val until = Store.postLockHideUntil.value
        if (until == 0L) return
        if (System.currentTimeMillis() >= until) onPostLockHideExpired(context)
    }

    /** Re-arms the hide window after a reboot (alarms don't survive reboot). */
    fun reschedulePostLockHide(context: Context) {
        if (Store.session.value != null) {
            ensureEngaged(context)
            return
        }
        val until = Store.postLockHideUntil.value
        if (until <= 0L) return
        if (System.currentTimeMillis() >= until) {
            // Window already over while the phone was off.
            Store.clearPostLockHide()
            showOwnLauncherIcon(context)
            return
        }
        hideOwnLauncherIcon(context)
        scheduleShowIcon(context, until)
    }

    /**
     * Periodically re-asserts the icon state while something should be hidden.
     * With [force] the component state is re-applied even when it already
     * reads "disabled": that re-broadcast is what makes launchers with an
     * aggressive icon cache (MIUI/HyperOS, ColorOS, One UI, Vivo) drop a
     * stale drawer entry.
     */
    fun reassertIcon(context: Context, force: Boolean = false) {
        // A diagnostics "test hide" owns the icon for its few seconds.
        if (SystemClock.elapsedRealtime() < testHideUntil) return
        val session = Store.session.value
        val keepHidden = IconRules.mustHide(
            session != null, Store.postLockHideUntil.value, System.currentTimeMillis()
        )
        if (keepHidden) {
            if (force || !ownIconHidden(context)) hideOwnLauncherIcon(context, force = force)
        } else if (ownIconHidden(context)) {
            showOwnLauncherIcon(context)
        }
    }

    /**
     * Single idempotent entry point: hidden while a session runs or during the
     * post-lock window, visible otherwise. Safe to call from any component at
     * any time (activity start, boot, service heartbeat).
     */
    fun enforceIconState(context: Context) {
        if (SystemClock.elapsedRealtime() < testHideUntil) return
        val session = Store.session.value
        val now = System.currentTimeMillis()
        if (IconRules.mustHide(session != null, Store.postLockHideUntil.value, now)) {
            hideOwnLauncherIcon(context)
        } else {
            if (Store.postLockHideUntil.value != 0L) Store.clearPostLockHide()
            showOwnLauncherIcon(context)
        }
    }

    private fun showIconPendingIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            SHOW_ICON_REQUEST,
            Intent(context, com.focuslock.app.receiver.ShowIconReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    /**
     * Ends the post-lock icon window on time. Three independent triggers are
     * armed for the same deadline because each one alone fails somewhere:
     *
     * 1. an exact alarm (dropped by MIUI/HyperOS and ColorOS battery savers);
     * 2. a JobScheduler job (survives process death, no exact-alarm permission);
     * 3. the accessibility-service heartbeat, every 5 s (dies if the OEM
     *    freezes the service).
     *
     * The deadline is clamped first, so a clock jump cannot park the icon in
     * the disabled state for hours.
     */
    private fun scheduleShowIcon(context: Context, atMs: Long) {
        val now = System.currentTimeMillis()
        val end = IconRules.clampWindowEnd(atMs, now)
        val pi = showIconPendingIntent(context)
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        try {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, pi)
        } catch (t: SecurityException) {
            // Android 14+ denies exact alarms unless the app asked for the
            // permission: an inexact alarm is only a precision loss, because
            // the job and the shield heartbeat end the window too.
            FocusLockApp.logInfo("showIcon alarm: exact denied, inexact fallback")
            try {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, pi)
            } catch (e: Exception) {
                FocusLockApp.logError("scheduleShowIcon.inexact", e)
            }
        } catch (t: Exception) {
            FocusLockApp.logError("scheduleShowIcon", t)
        }
        scheduleIconWindowBackstop(context, (end - now).coerceAtLeast(0L))
        FocusLockApp.logInfo("icon window: hidden until $end (${(end - now) / 1000}s)")
    }

    /**
     * JobScheduler backstop for the icon window. Public because the job itself
     * re-arms it when it is dispatched early.
     */
    fun scheduleIconWindowBackstop(context: Context, delayMs: Long) {
        try {
            val js = context.getSystemService(JobScheduler::class.java) ?: return
            val delay = delayMs.coerceAtLeast(0L)
            val job = JobInfo.Builder(
                SHOW_ICON_JOB_ID,
                ComponentName(context, ShowIconJobService::class.java)
            )
                .setMinimumLatency(delay)
                // Bounded: the job may be late, never missing altogether.
                .setOverrideDeadline(delay + 60_000L)
                .setPersisted(true)
                .build()
            js.schedule(job)
        } catch (t: Throwable) {
            FocusLockApp.logError("scheduleIconJob", t)
        }
    }

    /** Cancels every scheduled end-of-window trigger (alarm + job). */
    private fun cancelIconWindowSchedules(context: Context) {
        try {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.cancel(showIconPendingIntent(context))
        } catch (t: Throwable) {
            FocusLockApp.logError("cancelShowIconAlarm", t)
        }
        try {
            context.getSystemService(JobScheduler::class.java)?.cancel(SHOW_ICON_JOB_ID)
        } catch (t: Throwable) {
            FocusLockApp.logError("cancelShowIconJob", t)
        }
    }

    /**
     * Escape hatch used by the release path and by Settings → Diagnostics:
     * forget the window, cancel its triggers and put the icon back on the
     * drawer right away. Never throws, safe to call at any time.
     */
    fun forceShowIconNow(context: Context) {
        Store.clearPostLockHide()
        cancelIconWindowSchedules(context)
        testHideUntil = 0L
        showOwnLauncherIcon(context, refreshLauncher = true)
        FocusLockApp.logInfo("icon: window cleared, icon restored now")
    }

    /** Ends the running session: alarm cancelled, services stopped, history recorded. */
    fun release(context: Context, reason: String) {
        val session = Store.session.value ?: return
        val heldMs = (System.currentTimeMillis() - session.startWall).coerceAtLeast(0L)

        Store.clearSession()
        // Impulse window: a finished session does not have to leave the icon
        // on the drawer. A FULL lockdown opens a fresh 5-minute window (that
        // is the moment a user would impulsively uninstall). An app block ends
        // in a normal, openable app, so its icon comes back at once — a disabled
        // entry is exactly what made ColorOS/Funtouch open the App info page
        // instead of the app after the timer. Manual exits skip the hide.
        val windowUntil = IconRules.windowEndOnRelease(
            mode = session.mode,
            reason = reason,
            nowWall = System.currentTimeMillis()
        )
        if (windowUntil > 0L) {
            Store.setPostLockHideUntil(windowUntil)
            hideOwnLauncherIcon(context)
            scheduleShowIcon(context, windowUntil)
        } else {
            Store.clearPostLockHide()
            // App block / manual exit: the icon must be usable immediately.
            cancelIconWindowSchedules(context)
            // refreshLauncher: the timer just ended, force the home launcher to
            // rebuild its entry even if the component state looks right.
            showOwnLauncherIcon(context, refreshLauncher = true)
        }
        cancelRelease(context)
        context.stopService(Intent(context, LockdownService::class.java))
        Store.addHistory(
            HistoryEntry(
                mode = session.mode.name,
                durationMs = session.durationMs,
                heldMs = heldMs,
                endedAt = System.currentTimeMillis()
            )
        )
        restoreHiddenApps(context, session)
    }

    /**
     * Re-asserts everything a session needs. Safe to call any number of times
     * from any component: it either re-engages a live session, releases an
     * expired one, or does nothing.
     */
    fun ensureEngaged(context: Context) {
        val session = Store.session.value ?: return
        if (Store.remainingMs(session) <= 0L) {
            release(context, "expired")
            return
        }
        scheduleRelease(context, session.endWall)
        hideBlockedApps(context, session)
        hideOwnLauncherIcon(context)
        try {
            ContextCompat.startForegroundService(
                context, Intent(context, LockdownService::class.java)
            )
        } catch (t: Throwable) {
            // Called from background contexts too (boot receiver, shield
            // service): a denied FGS start must never crash the caller.
            FocusLockApp.logError("ensureEngaged-FGS", t)
        }
        if (session.mode == Mode.FULL) reassertLockScreen(context)
    }

    /**
     * Puts the screen lock and the lockdown screen back on top without
     * touching the foreground service (safe to call from inside it).
     */
    fun reassertLockScreen(context: Context) {
        try {
            context.startActivity(
                Intent(context, LockActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                )
            )
        } catch (_: Exception) {
        }
    }

    // ------------------------------------------------------------- internals

    private fun scheduleRelease(context: Context, endWall: Long) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST,
            Intent(context, ReleaseReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endWall, pi)
        } catch (_: SecurityException) {
            // Exact alarms can be denied on Android 14+: fall back to an
            // inexact alarm. The foreground service ticker double-checks the
            // end time every second, so release still happens on time.
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endWall, pi)
        }
    }

    private fun cancelRelease(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST,
            Intent(context, ReleaseReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.cancel(pi)
    }

    /** Device Owner tier: genuinely hide the blocked apps while the session runs. */
    fun isDeviceOwner(context: Context): Boolean = try {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE)
            as android.app.admin.DevicePolicyManager
        dpm.isDeviceOwnerApp(context.packageName)
    } catch (_: Exception) {
        false
    }

    /**
     * Hides FocusLock's launcher entry for the whole session. An app may
     * disable its *own* components, so this is the one drawer icon a normal
     * install can genuinely remove (other apps' icons need Device Owner).
     * DONT_KILL_APP: the running instance, foreground service, release alarm
     * and accessibility service keep working.
     *
     * With [force] the state is written again even when the component already
     * reads as disabled — the resulting PACKAGE_CHANGED is what refreshes a
     * launcher that cached the icon.
     */
    fun hideOwnLauncherIcon(context: Context, force: Boolean = false) {
        val pm = context.packageManager
        val alias = aliasComponent(context)
        val main = mainComponent(context)
        // MainActivity lost the launcher filter in v1.26 and must stay usable
        // for notification taps, the accessibility jump and the uninstall gate.
        // Installs <= v1.25 (or the old fallback path) could have left it
        // disabled; repair that on every pass.
        if (isHiddenState(componentState(pm, main))) {
            setComponentState(pm, main, PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
            FocusLockApp.logInfo("hideIcon: re-enabled MainActivity (legacy state)")
        }
        // The alias is manifest-default-disabled, so it is only visible when
        // the runtime state is explicitly ENABLED (verified by what the
        // package manager resolves, which is what the launcher reads).
        val alreadyHidden =
            isHiddenState(componentState(pm, alias)) && !launcherEntryResolvable(context)
        if (force || !alreadyHidden) {
            val applied = applyHidden(pm, alias)
            // Refresh the launcher only when this pass actually changed what
            // it was showing. The periodic re-assert must never become a
            // launcher restart loop.
            if (applied && !alreadyHidden) nudgeLaunchers(context)
        }
        // Pinned home-screen shortcuts are the one home icon an app may remove
        // itself; dragged workspace icons belong to the launcher.
        setPinnedShortcutsEnabled(context, false)
        // Prod launchers that keep home-screen shortcuts alive: ask them to
        // drop the entry. Harmless where unsupported.
        requestShortcutRemoval(context, alias)
    }

    /**
     * Disables [component], verifies it and retries with the stronger
     * DISABLED_USER state. Logs only state changes so the diagnostics log
     * stays readable despite the periodic re-assert. Returns true when the
     * component ended up disabled.
     */
    private fun applyHidden(pm: PackageManager, component: ComponentName): Boolean {
        // Always write once (even when the setting already reads disabled):
        // callers only reach here for a real transition or an explicit force
        // re-assert, and the resulting component-change broadcast is what
        // makes a launcher with a stale drawer entry rebuild it.
        setComponentState(pm, component, PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
        var state = componentState(pm, component)
        if (!isHiddenState(state)) {
            // Some OEM package managers silently ignore the plain DISABLED
            // write for a component that is part of a running process.
            setComponentState(
                pm, component, PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER
            )
            state = componentState(pm, component)
        }
        val hidden = isHiddenState(state)
        if (lastIconHiddenLogged != hidden) {
            lastIconHiddenLogged = hidden
            FocusLockApp.logInfo(
                if (hidden) {
                    "hideIcon OK component=${component.className} state=$state"
                } else {
                    "hideIcon NOT APPLIED component=${component.className} state=$state"
                }
            )
        }
        return hidden
    }

    private fun setComponentState(pm: PackageManager, component: ComponentName, state: Int) {
        try {
            pm.setComponentEnabledSetting(component, state, PackageManager.DONT_KILL_APP)
        } catch (t: Throwable) {
            FocusLockApp.logError("setComponentEnabledSetting(${component.className})", t)
        }
    }

    /** Brings FocusLock's launcher icon back (release / no-session state). */
    fun showOwnLauncherIcon(context: Context, refreshLauncher: Boolean = false) {
        val pm = context.packageManager
        val alias = aliasComponent(context)
        val main = mainComponent(context)
        var changed = false
        // MainActivity must never stay disabled (legacy builds / fallback).
        if (isHiddenState(componentState(pm, main))) {
            setComponentState(pm, main, PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
            if (isHiddenState(componentState(pm, main))) {
                setComponentState(pm, main, PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
            }
            changed = true
        }
        // The alias is declared android:enabled="false" in the manifest to
        // block Android 10+'s synthetic hidden-app entry, so DEFAULT now means
        // hidden too. Visible requires an EXPLICIT runtime ENABLED write — on
        // a fresh install / after an update the state may still be DEFAULT.
        if (componentState(pm, alias) != PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
            setComponentState(pm, alias, PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
            if (componentState(pm, alias) != PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                // Second write for OEM package managers that coalesce the
                // first one (same retry pattern as hiding).
                setComponentState(
                    pm, alias, PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                )
            }
            changed = true
        }
        setPinnedShortcutsEnabled(context, true)
        // A timer ending is exactly when a launcher's stale workspace icon
        // sends the tap to App info, so that path asks for a refresh even when
        // the component state already reads enabled.
        if (changed || refreshLauncher || !launcherEntryResolvable(context)) {
            // The component state is only half the story: the launcher has to
            // rebuild its entry, otherwise tapping the old home-screen icon
            // still lands on App info.
            lastIconHiddenLogged = null
            nudgeLaunchers(context, force = true)
            FocusLockApp.logInfo(
                "showIcon: state=${componentState(pm, alias)} resolvable=${launcherEntryResolvable(context)}"
            )
        }
    }

    /**
     * True when the package manager currently offers a drawable launcher
     * entry for this app (i.e. the disabled alias really is gone). This is the
     * state a launcher reads, so it is the only honest verification the app
     * can do on its own; Settings → Diagnostics shows it.
     */
    fun launcherEntryResolvable(context: Context): Boolean = try {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .setPackage(context.packageName)
        context.packageManager.queryIntentActivities(intent, 0).isNotEmpty()
    } catch (_: Exception) {
        true
    }

    /**
     * True when the launcher entry is off. The alias is manifest-default-
     * disabled, so only an explicit ENABLED state produces a drawer entry;
     * `launcherEntryResolvable` is the final check because that is what the
     * launcher actually reads.
     */
    fun ownIconHidden(context: Context): Boolean {
        val state = componentState(context.packageManager, aliasComponent(context))
        if (state != PackageManager.COMPONENT_ENABLED_STATE_ENABLED) return true
        return !launcherEntryResolvable(context)
    }

    private fun aliasComponent(context: Context): ComponentName =
        ComponentName(context.packageName, LAUNCHER_ALIAS)

    private fun mainComponent(context: Context): ComponentName =
        ComponentName(context, com.focuslock.app.ui.MainActivity::class.java)

    private fun isHiddenState(state: Int): Boolean =
        state == PackageManager.COMPONENT_ENABLED_STATE_DISABLED ||
            state == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER

    private fun componentState(pm: PackageManager, component: ComponentName): Int = try {
        pm.getComponentEnabledSetting(component)
    } catch (_: Exception) {
        PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
    }

    /**
     * Asks the launcher to drop a home-screen shortcut pointing at [component].
     * Broadcasts are app-private on Android 8+, but the ones that do listen
     * (ColorOS/Realme, some Huawei builds) refresh immediately instead of
     * waiting for their icon cache to expire.
     */
    private fun requestShortcutRemoval(context: Context, component: ComponentName) {
        try {
            val homeIntent = Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(component)
            context.sendBroadcast(
                Intent("com.android.launcher.action.UNINSTALL_SHORTCUT").apply {
                    putExtra(
                        Intent.EXTRA_SHORTCUT_NAME,
                        context.getString(com.focuslock.app.R.string.app_name)
                    )
                    putExtra(Intent.EXTRA_SHORTCUT_INTENT, homeIntent)
                }
            )
        } catch (_: Exception) {
        }
    }

    /**
     * Pinned home-screen shortcuts (ShortcutManager) are the only kind of home
     * icon an app is allowed to remove and restore itself, and the API is the
     * same on every brand. Dragged-from-drawer workspace icons are the
     * launcher's own objects, so no app can touch them without Device Owner.
     */
    private fun setPinnedShortcutsEnabled(context: Context, enabled: Boolean) {
        try {
            val sm = context.getSystemService(android.content.pm.ShortcutManager::class.java)
                ?: return
            // Only touch the ones that are in the wrong state: this runs on the
            // 5-second heartbeat, and re-writing the same state every tick would
            // spam the launcher (and the diagnostics log) for no reason.
            val pinned = sm.pinnedShortcuts.filter { it.isEnabled != enabled }.map { it.id }
            if (pinned.isEmpty()) return
            if (enabled) {
                sm.enableShortcuts(pinned)
            } else {
                sm.disableShortcuts(
                    pinned,
                    context.getString(com.focuslock.app.R.string.shortcut_hidden_reason)
                )
            }
            FocusLockApp.logInfo(
                "pinnedShortcuts ${if (enabled) "enabled" else "disabled"}=$pinned"
            )
        } catch (t: Throwable) {
            FocusLockApp.logError("pinnedShortcuts", t)
        }
    }

    /** Diagnostics: hide the drawer entry for [durationMs], then put it back. */
    fun testIconHide(context: Context, durationMs: Long = 4_000L) {
        val app = context.applicationContext
        testHideUntil = SystemClock.elapsedRealtime() + durationMs + 1_000L
        hideOwnLauncherIcon(app, force = true)
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            testHideUntil = 0L
            showOwnLauncherIcon(app)
        }, durationMs)
    }

    /**
     * Forces the home launcher to rebuild its icon list after a component
     * change. The component write is correct and PACKAGE_CHANGED is sent, but
     * MIUI/HyperOS, One UI, ColorOS/realme UI, EMUI and older Pixel Launcher
     * builds keep serving their cached drawer entry until their process is
     * restarted — which is exactly the "the app didn't hide itself" report.
     *
     * Brand-agnostic and cheap: it enumerates whatever app currently answers
     * HOME on this phone, never its foreground state, and is rate-limited so
     * a session start cannot become a launcher restart loop (the home screen
     * redraws once, instantly).
     */
    private fun nudgeLaunchers(context: Context, force: Boolean = false) {
        val now = SystemClock.elapsedRealtime()
        if (!force && now - lastLauncherNudge < LAUNCHER_NUDGE_MIN_GAP_MS) return
        lastLauncherNudge = now
        try {
            val pm = context.packageManager
            val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val launchers = pm.queryIntentActivities(home, 0)
                .mapNotNull { it.activityInfo?.packageName }
                .filter { it != context.packageName }
                .distinct()
            launchers.forEach { pkg ->
                try {
                    am.killBackgroundProcesses(pkg)
                } catch (t: Throwable) {
                    FocusLockApp.logError("nudgeLauncher:$pkg", t)
                }
            }
            if (launchers.isNotEmpty()) {
                FocusLockApp.logInfo("icon: launcher cache nudged (${launchers.joinToString()})")
            }
        } catch (t: Throwable) {
            FocusLockApp.logError("nudgeLaunchers", t)
        }
    }

    /** Device Owner tier: physically hide blocked apps (icons disappear). */
    private fun hideBlockedApps(context: Context, session: Session) {
        if (session.mode != Mode.APPBLOCK || session.blockedPackages.isEmpty()) return
        if (!isDeviceOwner(context)) return
        try {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE)
                as android.app.admin.DevicePolicyManager
            try {
                dpm.setUninstallBlocked(null, context.packageName, true)
            } catch (_: Exception) {
            }
            session.blockedPackages.forEach { pkg ->
                try {
                    if (!dpm.isApplicationHidden(null, pkg)) {
                        dpm.setApplicationHidden(null, pkg, true)
                    }
                } catch (_: Exception) {
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun restoreHiddenApps(context: Context, session: Session) {
        if (session.blockedPackages.isEmpty() || !isDeviceOwner(context)) return
        try {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE)
                as android.app.admin.DevicePolicyManager
            try {
                dpm.setUninstallBlocked(null, context.packageName, false)
            } catch (_: Exception) {
            }
            session.blockedPackages.forEach { pkg ->
                try {
                    if (dpm.isApplicationHidden(null, pkg)) dpm.setApplicationHidden(null, pkg, false)
                } catch (_: Exception) {
                }
            }
        } catch (_: Exception) {
        }
    }

    // ----------------------------------------------------------- helpers

    /** True when the Shield accessibility service is enabled for this app. */
    fun isShieldEnabled(context: Context): Boolean {
        val expected = ComponentName(context, com.focuslock.app.service.ShieldAccessibilityService::class.java)
            .flattenToString()
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
    }

    /**
     * True when the shield is not just enabled but *connected in this
     * process right now* (its heartbeat is fresh). Enabled-but-dead is the
     * state the system leaves behind after an app update, and it is exactly
     * the state where nothing gets blocked.
     */
    fun isShieldAlive(context: Context): Boolean {
        val seen = Store.shieldSeenAt.value
        if (seen <= 0L) return false
        return System.currentTimeMillis() - seen < 15_000L
    }

    /** True when this Android version can grant the call-screening role. */
    fun isCallScreeningAvailable(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        return try {
            val rm = context.getSystemService(android.app.role.RoleManager::class.java)
            rm.isRoleAvailable(android.app.role.RoleManager.ROLE_CALL_SCREENING)
        } catch (_: Exception) {
            false
        }
    }

    fun isCallScreeningHeld(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        return try {
            val rm = context.getSystemService(android.app.role.RoleManager::class.java)
            rm.isRoleHeld(android.app.role.RoleManager.ROLE_CALL_SCREENING)
        } catch (_: Exception) {
            false
        }
    }

    /** Telecom is present and a screen lock is configured (informational). */
    fun hasTelecom(context: Context): Boolean = try {
        context.getSystemService(TelecomManager::class.java) != null
    } catch (_: Exception) {
        false
    }
}
