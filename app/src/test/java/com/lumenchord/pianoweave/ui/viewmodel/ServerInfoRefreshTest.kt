package com.lumenchord.pianoweave.ui.viewmodel

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Server-info read again while the app stays open, so a server updated meanwhile (newer sheet music) is noticed. */
class ServerInfoRefreshTest {

    @Test
    fun oldServerInfoIsReadAgainOnReturn() {
        val readAt = 1_000_000L
        // Fresh: the balance is enough
        assertFalse(serverInfoNeedsReading(stale = false, readAt = readAt, now = readAt + 60_000L))
        assertFalse(serverInfoNeedsReading(stale = false, readAt = readAt, now = readAt + SERVER_INFO_MAX_AGE_MS - 1))
        // Old: a server restarted meanwhile may make newer sheet music
        assertTrue(serverInfoNeedsReading(stale = false, readAt = readAt, now = readAt + SERVER_INFO_MAX_AGE_MS))
        // The last read failed: read again however recent
        assertTrue(serverInfoNeedsReading(stale = true, readAt = readAt, now = readAt + 1))
        // Never read: the start's own check is under way
        assertFalse(serverInfoNeedsReading(stale = false, readAt = 0L, now = SERVER_INFO_MAX_AGE_MS * 10))
    }

    @Test
    fun aRestartThatEndedReloadsServerInfoEvenWhenNothingFailed() {
        // The announced restart happened and the server answers without a notice: its new code may offer more
        assertTrue(reloadsAfterMaintenance(hadStarted = true, noticeLeft = false, online = true))
        // Announced, not yet begun: nothing new to read
        assertFalse(reloadsAfterMaintenance(hadStarted = false, noticeLeft = false, online = true))
        // Still restarting
        assertFalse(reloadsAfterMaintenance(hadStarted = true, noticeLeft = true, online = true))
        // Marked offline meanwhile: everything that failed is reloaded, as before
        assertTrue(reloadsAfterMaintenance(hadStarted = false, noticeLeft = true, online = false))
    }
}
