package com.focuslock.app.service

import com.focuslock.app.lockdown.Session
import com.focuslock.app.lockdown.WhitelistEntry
import com.focuslock.app.lockdown.normalizeNumber

/**
 * Pure decision logic for the emergency-call gate, extracted from
 * CallScreeningServiceImpl so the rules can be unit-tested without the
 * Android framework (no Robolectric in this project).
 *
 * Rules while a session is running:
 *  - short codes (112, 100, 108 …) always pass;
 *  - incoming calls pass only from the whitelist;
 *  - outgoing calls pass unless "block outgoing" is on, in which case
 *    only whitelist numbers pass.
 * Outside a session everything passes.
 */
object CallScreeningRules {

    fun isAllowed(
        session: Session?,
        incoming: Boolean,
        number: String?,
        whitelist: Set<String>,
        blockOutgoing: Boolean
    ): Boolean {
        if (session == null) return true
        // Short emergency codes always pass.
        if (number != null && number.length <= 5) return true
        val inWhitelist = number != null && whitelist.contains(number)
        return if (incoming) inWhitelist else (!blockOutgoing || inWhitelist)
    }

    fun whitelistNumbers(entries: List<WhitelistEntry>): Set<String> =
        entries.mapNotNull { normalizeNumber(it.number) }.toSet()
}
