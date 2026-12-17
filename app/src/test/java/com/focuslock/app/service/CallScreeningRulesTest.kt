package com.focuslock.app.service

import com.focuslock.app.lockdown.Mode
import com.focuslock.app.lockdown.Session
import com.focuslock.app.lockdown.WhitelistEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallScreeningRulesTest {

    private val now = 1_700_000_000_000L
    private val end = now + 30 * 60_000L
    private val session = Session(
        mode = Mode.FULL,
        startWall = now,
        endWall = end,
        startElapsed = now,
        durationMs = 30L * 60_000L
    )
    private val whitelist = setOf("9876543210")

    @Test
    fun `no session allows every call`() {
        assertTrue(
            CallScreeningRules.isAllowed(null, incoming = true, number = null, whitelist = whitelist, blockOutgoing = true)
        )
    }

    @Test
    fun `incoming from whitelist number is allowed during a session`() {
        assertTrue(
            CallScreeningRules.isAllowed(session, incoming = true, number = "9876543210", whitelist = whitelist, blockOutgoing = true)
        )
    }

    @Test
    fun `incoming from non-whitelist number is blocked during a session`() {
        assertFalse(
            CallScreeningRules.isAllowed(session, incoming = true, number = "9112345678", whitelist = whitelist, blockOutgoing = true)
        )
    }

    @Test
    fun `incoming from unknown number is blocked during a session`() {
        assertFalse(
            CallScreeningRules.isAllowed(session, incoming = true, number = null, whitelist = whitelist, blockOutgoing = true)
        )
    }

    @Test
    fun `short emergency code always passes during a session`() {
        assertTrue(
            CallScreeningRules.isAllowed(session, incoming = true, number = "112", whitelist = whitelist, blockOutgoing = true)
        )
    }

    @Test
    fun `outgoing is allowed when block outgoing is off`() {
        assertTrue(
            CallScreeningRules.isAllowed(session, incoming = false, number = null, whitelist = whitelist, blockOutgoing = false)
        )
    }

    @Test
    fun `outgoing is blocked when block outgoing is on and number is not whitelisted`() {
        assertFalse(
            CallScreeningRules.isAllowed(session, incoming = false, number = "9112345678", whitelist = whitelist, blockOutgoing = true)
        )
    }

    @Test
    fun `outgoing from whitelist number is allowed when block outgoing is on`() {
        assertTrue(
            CallScreeningRules.isAllowed(session, incoming = false, number = "9876543210", whitelist = whitelist, blockOutgoing = true)
        )
    }

    @Test
    fun `whitelistNumbers normalizes stored entries`() {
        val entries = listOf(WhitelistEntry(name = "A", number = "+91 98765 43210"))
        assertEquals(setOf("9876543210"), CallScreeningRules.whitelistNumbers(entries))
    }
}
