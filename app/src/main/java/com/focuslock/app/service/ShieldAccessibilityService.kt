package com.focuslock.app.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.graphics.PixelFormat
import android.os.SystemClock
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.TextView
import com.focuslock.app.lockdown.Mode
import com.focuslock.app.lockdown.SessionManager
import com.focuslock.app.lockdown.Store
import com.focuslock.app.ui.LockActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The shield. Two jobs, both driven by Store.session:
 *
 * FULL mode
 *  - adds a transparent TYPE_ACCESSIBILITY_OVERLAY window over the whole
 *    screen that consumes every touch (the phone is dead to the finger);
 *  - steps that overlay aside (FLAG_NOT_TOUCHABLE) while a call is active so
 *    the dialer stays answerable;
 *  - filters hardware keys: Back / Home / Recents / Menu are swallowed;
 *  - if anything else comes to the foreground (notification, split screen,
 *    a stray activity), the lockdown screen is pulled straight back on top.
 *
 * APPBLOCK mode
 *  - bounces every blocked package home the instant it appears in the
 *    foreground, FocusLock itself included, so neither the social apps nor
 *    the settings page can be opened until the timer ends;
 *  - shows a small non-interactive countdown chip at the top of the screen.
 *
 * Tier 1 limitation (documented in the README): without Device Owner the
 * launcher icons cannot be physically removed, so hiding = auto-close on
 * launch. With Device Owner, SessionManager also hides the packages.
 */
class ShieldAccessibilityService : AccessibilityService() {

    private lateinit var windowManager: WindowManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var blockView: View? = null
    private var chipView: TextView? = null
    private var chipJob: Job? = null
    private var lastBringBack = 0L
    private var lastBounce = 0L
    private var coverView: View? = null
    private var watchdogJob: Job? = null
    private var lastMarkPkg: String? = null
    private var lastMarkAt = 0L
    private var guardCover = false

    override fun onServiceConnected() {
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        Store.markShieldSeen()
        Store.shieldAliveNow.value = true
        try {
            serviceInfo = serviceInfo.apply {
                eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
                flags = flags or
                    AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
                    AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS or
                    AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
                notificationTimeout = 100
            }

            scope.launch {
                Store.session.collect { render(it) }
            }
            scope.launch {
                Store.callActive.collect { updateBlockTouchable() }
            }
            // Heartbeat: proves the service is actually alive (Settings shows it).
            // It also backs up the own-icon state, because this service is the
            // one component that is guaranteed to be running whenever the app
            // matters: every 5 s it ends an overdue post-lock window, and once
            // a minute it re-writes the disabled launcher entry so launchers
            // with an aggressive icon cache drop a stale drawer icon.
            scope.launch {
                var ticks = 0
                while (true) {
                    Store.markShieldSeen()
                    try {
                        SessionManager.checkPostLockWindow(applicationContext)
                        // Converge the own-icon state within 5 s in both
                        // directions (session started or ended, OEM reset of
                        // component state) and force a rewrite once a minute
                        // for launchers that cache their drawer entries.
                        SessionManager.reassertIcon(
                            applicationContext, force = ticks % 12 == 0
                        )
                    } catch (t: Throwable) {
                        com.focuslock.app.FocusLockApp.logError("heartbeat-icon", t)
                    }
                    ticks++
                    delay(5000)
                }
            }
            // (Settings guard removed in v1.20: uninstall is a normal
            // system Settings action again — no code gate, no latch risk.)

            // Re-assert an existing session the moment the service comes up
            // (service restart, reboot, user toggled it in Settings). Done
            // last, in its own guard, so a failure here can never skip the
            // collectors/heartbeat above.
            try {
                SessionManager.ensureEngaged(applicationContext)
            } catch (t: Throwable) {
                com.focuslock.app.FocusLockApp.logError("ensureEngaged-on-connect", t)
            }
        } catch (t: Throwable) {
            // A crash here would silently kill the whole shield; log it so the
            // Diagnostics screen can show exactly what failed.
            com.focuslock.app.FocusLockApp.logError("onServiceConnected", t)
        }
    }

    override fun onDestroy() {
        Store.shieldAliveNow.value = false
        scope.cancel()
        removeBlock()
        removeChip()
        removeCover()
        super.onDestroy()
    }

    // ------------------------------------------------------------ overlays

    private fun render(session: com.focuslock.app.lockdown.Session?) {
        when {
            session == null -> {
                removeBlock()
                removeChip()
                removeCover()
                stopWatchdog()
            }
            session.mode == Mode.FULL -> {
                removeChip()
                removeCover()
                stopWatchdog()
                addBlock()
            }
            else -> {
                removeBlock()
                // No floating countdown on screen by design: the remaining
                // time lives in the foreground-service notification only.
                removeChip()
                startWatchdog()
            }
        }
    }

    /** Transparent full-screen window that eats every touch. */
    private fun addBlock() {
        if (blockView != null) return
        val view = object : View(this) {
            override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
                // Consume: nothing beneath this window ever sees the finger.
                return true
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP
            // Keep working while the screen is on; harmless when it is off.
            flags = flags or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        }
        try {
            windowManager.addView(view, params)
            blockView = view
            updateBlockTouchable()
        } catch (_: Exception) {
            // Overlay refused (OEM): the LockActivity itself still consumes
            // touches on its own surface, so the phone stays locked.
        }
    }

    private fun updateBlockTouchable() {
        val view = blockView ?: return
        val params = view.layoutParams as? WindowManager.LayoutParams ?: return
        val touchable = !Store.callActive.value
        val currentlyTouchable =
            (params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE) == 0
        if (touchable == currentlyTouchable) return
        params.flags = if (touchable) {
            params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        } else {
            params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        try {
            windowManager.updateViewLayout(view, params)
        } catch (_: Exception) {
        }
    }

    private fun removeBlock() {
        val view = blockView ?: return
        blockView = null
        try {
            windowManager.removeView(view)
        } catch (_: Exception) {
        }
    }

    /** Small "blocked until" chip for app-block mode. Never touches input. */
    private fun addChip() {
        if (chipView == null) {
            val tv = TextView(this).apply {
                setBackgroundColor(0xDD000000.toInt())
                setTextColor(0xFFFFFFFF.toInt())
                textSize = 14f
                gravity = Gravity.CENTER
                setPadding(dp(16), dp(8), dp(16), dp(8))
            }
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y = dp(28)
            }
            try {
                windowManager.addView(tv, params)
                chipView = tv
            } catch (_: Exception) {
                return
            }
        }
        chipJob?.cancel()
        chipJob = scope.launch {
            while (Store.session.value?.mode == Mode.APPBLOCK) {
                val remaining = Store.session.value?.let { Store.remainingMs(it) } ?: 0L
                if (remaining <= 0L) break
                chipView?.text =
                    "Blocked · ${LockdownService.formatDuration(remaining)} left"
                delay(1000)
            }
        }
    }

    private fun removeChip() {
        chipJob?.cancel()
        chipJob = null
        val view = chipView ?: return
        chipView = null
        try {
            windowManager.removeView(view)
        } catch (_: Exception) {
        }
    }

    // ------------------------------------------- app-block watchdog

    /**
     * Polls the foreground package every 200 ms while an app block runs.
     * Event-only detection loses races: a throttled or dropped
     * WINDOW_STATE_CHANGED leaves the blocked app standing with no further
     * event coming. Polling + a full-screen cover over the blocked app makes
     * the block hold even if the HOME bounce is slow or ignored by the OEM.
     */
    private fun startWatchdog() {
        if (watchdogJob?.isActive == true) return
        watchdogJob = scope.launch {
            while (true) {
                val s = Store.session.value
                if (s == null || s.mode != Mode.APPBLOCK) break
                val rootPkg = foregroundPackage()
                // Split-screen leak: a blocked app in the unfocused pane is
                // not the "active" window, but its window still exists.
                val hitPkg = when {
                    rootPkg != null &&
                        (rootPkg == packageName || rootPkg in s.blockedPackages) -> rootPkg
                    else -> windowPackages()
                        .firstOrNull { it != packageName && it in s.blockedPackages }
                }
                if (hitPkg != null) {
                    showCover(s, hitPkg)
                    bounceHome(250)
                } else {
                    removeCover()
                }
                delay(200)
            }
        }
    }

    private fun stopWatchdog() {
        watchdogJob?.cancel()
        watchdogJob = null
    }

    private fun foregroundPackage(): String? = try {
        @Suppress("DEPRECATION")
        rootInActiveWindow?.packageName?.toString()
    } catch (_: Exception) {
        null
    }

    /** Packages of all application windows (split-screen panes included). */
    private fun windowPackages(): Set<String> {
        val out = mutableSetOf<String>()
        try {
            windows.forEach { w ->
                try {
                    if (w != null &&
                        w.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION
                    ) {
                        w.root?.packageName?.toString()?.let { out.add(it) }
                    }
                } catch (_: Exception) {
                }
            }
        } catch (_: Exception) {
        }
        return out
    }

    /** Opaque full-screen cover over a blocked app: seen and touched by no one. */
    private fun showCover(session: com.focuslock.app.lockdown.Session, pkg: String) {
        val remaining = Store.remainingMs(session)
        val label = getString(
            com.focuslock.app.R.string.cover_fmt, pkg,
            LockdownService.formatDuration(remaining)
        )
        // Persisted detection evidence (rate-limited: showCover polls fast).
        val nowT = System.currentTimeMillis()
        if (pkg != lastMarkPkg || nowT - lastMarkAt > 4000L) {
            lastMarkPkg = pkg
            lastMarkAt = nowT
            Store.markBlocked(pkg)
        }
        showCoverText(label, guard = false)
    }

    /** Shared cover window for blocked-app covers and settings-guard covers. */
    private fun showCoverText(label: String, guard: Boolean) {
        val existing = coverView
        if (existing != null && guardCover == guard) {
            (existing as? TextView)?.text = label
            return
        }
        if (existing != null) removeCover()
        val tv = TextView(this).apply {
            setTextColor(0xFFFFFFFF.toInt())
            textSize = 20f
            gravity = Gravity.CENTER
            setBackgroundColor(0xF20A0614.toInt())
            isClickable = true
            setOnTouchListener { _, _ -> true }
            text = label
            setPadding(dp(24), dp(24), dp(24), dp(24))
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP }
        try {
            windowManager.addView(tv, params)
            coverView = tv
            guardCover = guard
        } catch (t: Throwable) {
            com.focuslock.app.FocusLockApp.logError("showCoverText", t)
        }
    }

    private fun removeGuardCover() {
        if (!guardCover) return
        guardCover = false
        removeCover()
    }

    private fun isAdminOn(): Boolean = try {
        val dpm = getSystemService(DEVICE_POLICY_SERVICE)
            as android.app.admin.DevicePolicyManager
        dpm.isAdminActive(
            android.content.ComponentName(
                this, com.focuslock.app.admin.FocusLockAdmin::class.java
            )
        )
    } catch (_: Exception) {
        false
    }

    /**
     * Outside any session, while uninstall protection is ON, watch for the
     * exact system screens that bypass the in-app code gate (Settings app
     * info / device-admin deactivation, launcher uninstall menus for Focus).
     * Cover + bounce home before the destructive button can be tapped.
     * The code path inside Focus remains the only way to uninstall.
     */
    private fun startProtector() {
        scope.launch {
            var shownAt = 0L
            var cooldownUntil = 0L
            while (true) {
                val now = SystemClock.elapsedRealtime()
                val danger = Store.session.value == null &&
                    foregroundPackage() in WATCHED_PACKAGES && dangerScreenVisible()
                if (!danger) {
                    removeGuardCover()
                    shownAt = 0L
                } else if (guardCover) {
                    // Continuous while the danger screen is in front (app-info
                    // Uninstall button / confirm dialog / deactivate screen):
                    // taps are eaten, but the cover window is non-focusable,
                    // so system Back always works and leaves the danger
                    // screen — which then clears the danger and the cover.
                    // 30s failsafe: never latch forever.
                    if (shownAt == 0L) shownAt = now
                    if (now - shownAt > 30000L) {
                        removeGuardCover()
                        shownAt = 0L
                        cooldownUntil = now + 2000L
                    }
                } else if (now >= cooldownUntil) {
                    showCoverText(
                        getString(com.focuslock.app.R.string.guard_settings_msg) +
                            "\n" +
                            getString(com.focuslock.app.R.string.guard_back_hint),
                        guard = true
                    )
                    shownAt = now
                    bounceHome(250)
                }
                delay(200)
            }
        }
    }

    private fun dangerScreenVisible(): Boolean {
        val root = try {
            @Suppress("DEPRECATION")
            rootInActiveWindow
        } catch (_: Exception) {
            null
        } ?: return false
        val rootPkg = try {
            root.packageName?.toString()
        } catch (_: Exception) {
            null
        }
        // Never self-trigger: our own cover's text contains the trigger
        // words, so our own window must be excluded explicitly.
        if (rootPkg == null || rootPkg == packageName) return false
        val texts = mutableListOf<String>()
        collectTexts(root, texts, 0)
        val joined = texts.joinToString(" ").lowercase()
        val mentionsFocus = "focus" in joined
        val danger = listOf(
            "uninstall", "deactivate", "installed services", "installed apps"
        )
            .any { it in joined }
        return mentionsFocus && danger
    }

    private fun collectTexts(
        node: AccessibilityNodeInfo?,
        out: MutableList<String>,
        depth: Int
    ) {
        if (node == null || depth > 14 || out.size > 400) return
        try {
            node.text?.toString()?.let { if (it.isNotBlank()) out.add(it) }
            node.contentDescription?.toString()?.let {
                if (it.isNotBlank()) out.add(it)
            }
            for (i in 0 until node.childCount) {
                collectTexts(node.getChild(i), out, depth + 1)
            }
        } catch (_: Exception) {
        }
    }

    private fun removeCover() {
        val view = coverView ?: return
        coverView = null
        guardCover = false
        try {
            windowManager.removeView(view)
        } catch (_: Exception) {
        }
    }

    private fun bounceHome(minIntervalMs: Long) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastBounce < minIntervalMs) return
        lastBounce = now
        val ok = performGlobalAction(GLOBAL_ACTION_HOME)
        if (!ok) {
            runCatching {
                startActivity(
                    Intent(Intent.ACTION_MAIN)
                        .addCategory(Intent.CATEGORY_HOME)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    // ---------------------------------------------------------- events

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val session = Store.session.value ?: return
        val pkg = event.packageName?.toString() ?: return

        when (session.mode) {
            Mode.FULL -> {
                // Anything that surfaces above the lockdown screen (other than
                // FocusLock itself) gets sent back; the call UI is exempt
                // while a call is actually live.
                if (pkg == packageName || Store.callActive.value) return
                val now = SystemClock.elapsedRealtime()
                if (now - lastBringBack < 800) return
                lastBringBack = now
                bringBackLockScreen()
            }
            Mode.APPBLOCK -> {
                // Blocked apps — FocusLock included: cover instantly, then
                // bounce home. The watchdog poll is the safety net behind
                // this fast path.
                if (pkg != packageName && pkg !in session.blockedPackages) return
                showCover(session, pkg)
                bounceHome(120)
            }
            Mode.NONE -> Unit
        }
    }

    override fun onInterrupt() {}

    /**
     * Hardware key filter (FLAG_REQUEST_FILTER_KEY_EVENTS): during a full
     * lockdown Back, Home, Recents, Menu and Assist are swallowed. Volume and
     * Power pass through so the screen can still sleep and the ring volume
     * can still be raised during an emergency call.
     */
    override fun onKeyEvent(event: KeyEvent): Boolean {
        val session = Store.session.value ?: return false
        if (session.mode != Mode.FULL || Store.callActive.value) return false
        return when (event.keyCode) {
            KeyEvent.KEYCODE_BACK,
            KeyEvent.KEYCODE_HOME,
            KeyEvent.KEYCODE_APP_SWITCH,
            KeyEvent.KEYCODE_MENU,
            KeyEvent.KEYCODE_SEARCH,
            KeyEvent.KEYCODE_ASSIST,
            KeyEvent.KEYCODE_VOICE_ASSIST -> true
            else -> false
        }
    }

    private fun bringBackLockScreen() {
        try {
            startActivity(
                Intent(this, LockActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: Exception) {
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private companion object {
        /** System surfaces where Focus can be deactivated/uninstalled. */
        val WATCHED_PACKAGES = setOf("com.android.settings")
    }
}
