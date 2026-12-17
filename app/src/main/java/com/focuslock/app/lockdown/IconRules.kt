package com.focuslock.app.lockdown

/**
 * Pure rules for Focus's own launcher icon, kept free of Android APIs so they
 * can be unit tested without a device.
 *
 * Why this exists: the icon is the one component a normal (non-Device-Owner)
 * install can genuinely disable. Getting it wrong is user-visible in two
 * directions — the icon stays in the drawer during a session (block feels
 * fake), or it never comes back after a session (the app "disappears").
 */
internal object IconRules {

    /** How long the icon stays hidden after a FULL lockdown finishes. */
    const val POST_LOCK_HIDE_MS: Long = 5L * 60_000L

    /** Release reasons that must NOT open the impulse-hide window. */
    const val REASON_UNINSTALL = "uninstall"
    const val REASON_VOICE_RESCUE = "voice-rescue"

    /**
     * True while the drawer entry must be disabled: a live session always
     * hides it, and after a FULL lockdown the 5-minute window keeps it hidden.
     */
    fun mustHide(hasLiveSession: Boolean, postLockUntil: Long, nowWall: Long): Boolean =
        hasLiveSession || postLockUntil > nowWall

    /**
     * Timestamp the post-lock window should end at when a session is released.
     *
     * Only a FULL lockdown opens the 5-minute window (impulse peak: the moment
     * a user would uninstall). An app block ends in a normal, openable app —
     * its icon is restored immediately, even if a window from an earlier phone
     * lock was still running, because "timer over, app should just open" is
     * what users expect. Manual exits hide nothing.
     *
     * Returns 0 when the icon should be visible right away.
     */
    fun windowEndOnRelease(
        mode: Mode,
        reason: String,
        nowWall: Long
    ): Long {
        if (reason == REASON_UNINSTALL || reason == REASON_VOICE_RESCUE) return 0L
        return if (mode == Mode.FULL) nowWall + POST_LOCK_HIDE_MS else 0L
    }

    /**
     * Caps a window end so a corrupt preference or a wall-clock jump cannot
     * hold the icon hostage for hours. A legitimate window never ends more
     * than [POST_LOCK_HIDE_MS] from the moment it opens.
     */
    fun clampWindowEnd(untilMs: Long, nowWall: Long): Long {
        if (untilMs <= 0L) return 0L
        val max = nowWall + POST_LOCK_HIDE_MS
        return if (untilMs > max) max else untilMs
    }

    enum class WindowAction {
        /** Alarm/heartbeat fired early: re-arm for the rest of the window. */
        REARM,

        /** Window is over (or a session owns the icon again): stop holding. */
        EXPIRE
    }

    /**
     * What the 5-minute alarm — or the accessibility-service heartbeat acting
     * as its backup — should do when it fires.
     */
    fun windowAction(
        hasLiveSession: Boolean,
        postLockUntil: Long,
        nowWall: Long
    ): WindowAction =
        if (!hasLiveSession && postLockUntil > 0L && nowWall < postLockUntil) {
            WindowAction.REARM
        } else {
            WindowAction.EXPIRE
        }
}
