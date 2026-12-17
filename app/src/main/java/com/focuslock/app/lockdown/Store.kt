package com.focuslock.app.lockdown

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/** Which kind of session is (or was) running. */
enum class Mode { NONE, FULL, APPBLOCK }

/** One emergency-call whitelist entry. */
data class WhitelistEntry(val name: String, val number: String)

/**
 * The single source of truth for a running lockdown.
 *
 * [startWall] / [endWall] are absolute wall-clock timestamps (survive process
 * death and are readable after a reboot). [startElapsed] is
 * [SystemClock.elapsedRealtime] at start, used so that changing the system
 * clock cannot end a session early: while the device has not rebooted the
 * remaining time is computed from the monotonic clock instead of the wall one.
 */
data class Session(
    val mode: Mode,
    val startWall: Long,
    val endWall: Long,
    val startElapsed: Long,
    val durationMs: Long,
    val blockedPackages: Set<String> = emptySet()
)

/** One row of the accountability history. */
data class HistoryEntry(
    val mode: String,
    val durationMs: Long,
    val heldMs: Long,
    val endedAt: Long
)

/**
 * All persisted FocusLock state, held in one place so that every component
 * (overlay, accessibility service, call screening, foreground service, UI)
 * observes the exact same values. Written once per change, read from anywhere.
 *
 * Nothing here ever leaves the device: SharedPreferences, no network.
 */
object Store {

    const val PREFS = "focuslock_state"
    private const val KEY_SESSION = "session"
    private const val KEY_WHITELIST = "whitelist"
    private const val KEY_BLOCKED = "blocked_apps"
    private const val KEY_BLOCK_OUTGOING = "block_outgoing"
    private const val KEY_HISTORY = "history"
    private const val KEY_SHIELD_SEEN = "shield_seen_at"
    private const val KEY_LOCK_SEEN = "lock_seen_at"
    private const val KEY_LAST_BLOCKED_AT = "last_blocked_at"
    private const val KEY_LAST_BLOCKED_PKG = "last_blocked_pkg"
    private const val KEY_UI_LANGUAGE = "ui_language"
    private const val KEY_CODE_ONBOARDING_DONE = "code_onboarding_done"
    private const val KEY_POST_LOCK_HIDE = "post_lock_hide_until"

    private const val MAX_HISTORY = 20

    private lateinit var prefs: SharedPreferences

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        session.value = readSession()
        whitelist.value = readWhitelist()
        blockedApps.value = prefs.getStringSet(KEY_BLOCKED, emptySet())!!.toSet()
        blockOutgoing.value = prefs.getBoolean(KEY_BLOCK_OUTGOING, false)
        history.value = readHistory()
        // Persisted so the diagnostics survive process death: a timestamp from
        // ten minutes ago still proves the component ran at least once.
        shieldSeenAt.value = prefs.getLong(KEY_SHIELD_SEEN, 0L)
        lockScreenSeenAt.value = prefs.getLong(KEY_LOCK_SEEN, 0L)
        lastBlockedAt.value = prefs.getLong(KEY_LAST_BLOCKED_AT, 0L)
        lastBlockedPkg.value = prefs.getString(KEY_LAST_BLOCKED_PKG, "") ?: ""
        uiLanguage.value = prefs.getString(KEY_UI_LANGUAGE, "hinglish") ?: "hinglish"
        codeOnboardingDone.value =
            prefs.getBoolean(KEY_CODE_ONBOARDING_DONE, false)
        postLockHideUntil.value =
            IconRules.clampWindowEnd(prefs.getLong(KEY_POST_LOCK_HIDE, 0L), System.currentTimeMillis())
    }

    // ---------------------------------------------------------------- state

    val session = MutableStateFlow<Session?>(null)
    val whitelist = MutableStateFlow<List<WhitelistEntry>>(emptyList())
    val blockedApps = MutableStateFlow<Set<String>>(emptySet())
    val blockOutgoing = MutableStateFlow(false)
    val history = MutableStateFlow<List<HistoryEntry>>(emptyList())

    /** In-memory only: true while the phone is actually in a call. Set by
     *  LockdownService's call-state listener and cleared on CALL_STATE_IDLE. */
    val callActive = MutableStateFlow(false)

    /** Diagnostics: when the shield service last confirmed it is alive, and
     *  when the lockdown screen last came up. Shown in Settings → Permissions
     *  so a dead component is visible without needing logcat. Both are
     *  persisted so they survive process death. */
    val shieldSeenAt = MutableStateFlow(0L)
    val lockScreenSeenAt = MutableStateFlow(0L)

    /** True only in the process where the accessibility service is actually
     *  connected *right now* (set on connect, cleared on destroy). Unlike the
     *  timestamp this cannot be stale from a previous process. */
    val shieldAliveNow = MutableStateFlow(false)

    /** True while LockActivity has window focus. The foreground ticker uses
     *  it to re-assert the lockdown screen if anything stole the top. */
    val lockScreenVisible = MutableStateFlow(false)

    /** Diagnostics: the most recent blocked-app detection by the shield
     *  (package + time), persisted so it survives process death. */
    val lastBlockedAt = MutableStateFlow(0L)
    val lastBlockedPkg = MutableStateFlow("")

    /** In-app language choice: "system" or a BCP-47 code like "hi", "es". */
    val uiLanguage = MutableStateFlow("system")

    /** True once the first-open code screen has been confirmed. */
    val codeOnboardingDone = MutableStateFlow(false)

    /** Post-lockdown impulse window: Focus icon stays hidden until this time. */
    val postLockHideUntil = MutableStateFlow(0L)

    fun markShieldSeen() {
        val t = System.currentTimeMillis()
        shieldSeenAt.value = t
        prefs.edit().putLong(KEY_SHIELD_SEEN, t).apply()
    }

    fun markLockScreenSeen() {
        val t = System.currentTimeMillis()
        lockScreenSeenAt.value = t
        prefs.edit().putLong(KEY_LOCK_SEEN, t).apply()
    }

    fun markBlocked(pkg: String) {
        val t = System.currentTimeMillis()
        lastBlockedAt.value = t
        lastBlockedPkg.value = pkg
        prefs.edit()
            .putLong(KEY_LAST_BLOCKED_AT, t)
            .putString(KEY_LAST_BLOCKED_PKG, pkg)
            .apply()
    }

    fun saveLanguage(code: String) {
        prefs.edit().putString(KEY_UI_LANGUAGE, code).apply()
        uiLanguage.value = code
    }

    fun markCodeOnboardingDone() {
        prefs.edit().putBoolean(KEY_CODE_ONBOARDING_DONE, true).apply()
        codeOnboardingDone.value = true
    }

    fun setPostLockHideUntil(atMs: Long) {
        // Clamp: a corrupt value or a wall-clock jump must never hold the icon
        // hostage for hours (that is the "app disappeared" failure mode).
        val safe = IconRules.clampWindowEnd(atMs, System.currentTimeMillis())
        prefs.edit().putLong(KEY_POST_LOCK_HIDE, safe).apply()
        postLockHideUntil.value = safe
    }

    fun clearPostLockHide() {
        prefs.edit().remove(KEY_POST_LOCK_HIDE).apply()
        postLockHideUntil.value = 0L
    }

    fun isPostLockHidden(): Boolean =
        postLockHideUntil.value > System.currentTimeMillis()


    // -------------------------------------------------------------- writes

    fun saveSession(s: Session) {
        prefs.edit().putString(KEY_SESSION, s.toJson().toString()).apply()
        session.value = s
    }

    fun clearSession() {
        prefs.edit().remove(KEY_SESSION).apply()
        session.value = null
    }

    fun saveWhitelist(entries: List<WhitelistEntry>) {
        val arr = JSONArray()
        entries.forEach { arr.put(JSONObject().put("name", it.name).put("number", it.number)) }
        prefs.edit().putString(KEY_WHITELIST, arr.toString()).apply()
        whitelist.value = entries
    }

    fun saveBlockedApps(pkgs: Set<String>) {
        prefs.edit().putStringSet(KEY_BLOCKED, pkgs).apply()
        blockedApps.value = pkgs
    }

    fun saveBlockOutgoing(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BLOCK_OUTGOING, enabled).apply()
        blockOutgoing.value = enabled
    }

    fun addHistory(entry: HistoryEntry) {
        val next = (listOf(entry) + history.value).take(MAX_HISTORY)
        val arr = JSONArray()
        next.forEach {
            arr.put(
                JSONObject()
                    .put("mode", it.mode)
                    .put("durationMs", it.durationMs)
                    .put("heldMs", it.heldMs)
                    .put("endedAt", it.endedAt)
            )
        }
        prefs.edit().putString(KEY_HISTORY, arr.toString()).apply()
        history.value = next
    }

    // -------------------------------------------------------------- reads

    /**
     * Remaining milliseconds in the running session.
     *
     * While the device has not rebooted since the session started, the
     * monotonic clock (elapsedRealtime) is authoritative, so moving the system
     * clock forward cannot end a lockdown early. After a reboot the persisted
     * wall-clock end time is the only reference available.
     */
    fun remainingMs(s: Session? = session.value): Long {
        if (s == null) return 0L
        val elapsedNow = SystemClock.elapsedRealtime()
        val remaining = if (elapsedNow >= s.startElapsed) {
            (s.startElapsed + s.durationMs) - elapsedNow
        } else {
            s.endWall - System.currentTimeMillis()
        }
        return remaining.coerceAtLeast(0L)
    }

    /** True when a persisted session exists but its time is already up. */
    fun isExpired(): Boolean {
        val s = session.value ?: return false
        return remainingMs(s) <= 0L
    }

    private fun readSession(): Session? {
        val raw = prefs.getString(KEY_SESSION, null) ?: return null
        return try {
            val o = JSONObject(raw)
            Session(
                mode = Mode.valueOf(o.getString("mode")),
                startWall = o.getLong("startWall"),
                endWall = o.getLong("endWall"),
                startElapsed = o.getLong("startElapsed"),
                durationMs = o.getLong("durationMs"),
                blockedPackages = o.optJSONArray("blocked")
                    ?.let { arr -> (0 until arr.length()).map { arr.getString(it) }.toSet() }
                    ?: emptySet()
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun readWhitelist(): List<WhitelistEntry> {
        val raw = prefs.getString(KEY_WHITELIST, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                WhitelistEntry(o.getString("name"), o.getString("number"))
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun readHistory(): List<HistoryEntry> {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                HistoryEntry(
                    mode = o.getString("mode"),
                    durationMs = o.getLong("durationMs"),
                    heldMs = o.getLong("heldMs"),
                    endedAt = o.getLong("endedAt")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun Session.toJson(): JSONObject = JSONObject()
        .put("mode", mode.name)
        .put("startWall", startWall)
        .put("endWall", endWall)
        .put("startElapsed", startElapsed)
        .put("durationMs", durationMs)
        .put("blocked", JSONArray(blockedPackages.toList()))
}

/** Phone-number comparison: last 10 digits, ignoring +91/0 prefixes and spaces. */
fun normalizeNumber(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    val digits = raw.filter { it.isDigit() }
    if (digits.isEmpty()) return null
    return if (digits.length >= 10) digits.takeLast(10) else digits
}
