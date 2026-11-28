package com.lumenchord.pianoweave.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Progress kept with the Google account: moving older values in, and merging the account's copy both ways. */
class AccountProgressTest {

    private fun FakePrefs.flag(key: String, value: Boolean, at: Long) = apply {
        edit().putBoolean(key, value).putLong(key + AppPrefs.PROGRESS_CHANGED_AT_SUFFIX, at).apply()
    }

    private fun FakePrefs.count(key: String, value: Int, at: Long) = apply {
        edit().putInt(key, value).putLong(key + AppPrefs.PROGRESS_CHANGED_AT_SUFFIX, at).apply()
    }

    @Test
    fun aNewDeviceTakesEverythingFromTheAccount() {
        val account = FakePrefs()
            .flag(AppPrefs.HAS_SEEN_PIANO_ROLL_TUTORIAL, true, at = 10)
            .flag(AppPrefs.IS_LIGHT_THEME_UNLOCKED, true, at = 20)
            .count(AppPrefs.VERSE_OF_LIGHT_OPEN_COUNT, 2, at = 30)
        val device = FakePrefs()
        assertTrue(AccountProgress.mergeJson(device, AccountProgress.toJson(account)))
        assertTrue(device.getBoolean(AppPrefs.HAS_SEEN_PIANO_ROLL_TUTORIAL, false))
        assertTrue(device.getBoolean(AppPrefs.IS_LIGHT_THEME_UNLOCKED, false))
        assertEquals(2, device.getInt(AppPrefs.VERSE_OF_LIGHT_OPEN_COUNT, 0))
        // Merging again changes nothing
        assertFalse(AccountProgress.mergeJson(device, AccountProgress.toJson(account)))
    }

    @Test
    fun theLaterChangeWins() {
        // The walkthrough's path brought back here (Undo) after it was finished on another device
        val device = FakePrefs().flag(AppPrefs.HAS_SEEN_WELCOME_TUTORIAL, false, at = 200)
        val account = FakePrefs().flag(AppPrefs.HAS_SEEN_WELCOME_TUTORIAL, true, at = 100)
        assertFalse(AccountProgress.mergeJson(device, AccountProgress.toJson(account)))
        assertFalse(device.getBoolean(AppPrefs.HAS_SEEN_WELCOME_TUTORIAL, true))

        val later = FakePrefs().flag(AppPrefs.HAS_SEEN_WELCOME_TUTORIAL, true, at = 300)
        assertTrue(AccountProgress.mergeJson(device, AccountProgress.toJson(later)))
        assertTrue(device.getBoolean(AppPrefs.HAS_SEEN_WELCOME_TUTORIAL, false))
    }

    @Test
    fun countsOnlyGrow() {
        val device = FakePrefs().count(AppPrefs.VERSE_OF_LIGHT_OPEN_COUNT, 2, at = 500)
        val account = FakePrefs().count(AppPrefs.VERSE_OF_LIGHT_OPEN_COUNT, 1, at = 900)
        assertFalse(AccountProgress.mergeJson(device, AccountProgress.toJson(account)))
        assertEquals(2, device.getInt(AppPrefs.VERSE_OF_LIGHT_OPEN_COUNT, 0))
    }

    @Test
    fun aResetCountSurvivesTheMergeBothWays() {
        val key = AppPrefs.VERSE_OF_LIGHT_OPEN_COUNT
        // The account still has 2 opens from before; this device was reset after that
        val here = FakePrefs()
        here.edit().putInt(key, 2).putLong(key + AppPrefs.PROGRESS_CHANGED_AT_SUFFIX, 1_000L).commit()
        AccountProgress.resetCount(here, key, now = 2_000L)
        val account = """{"version":1,"values":{"$key":{"value":2,"at":1000}}}"""
        AccountProgress.mergeJson(here, account)
        assertEquals(0, here.getInt(key, -1))

        // Another device with 2 opens takes the reset from the account's copy
        val other = FakePrefs()
        other.edit().putInt(key, 2).putLong(key + AppPrefs.PROGRESS_CHANGED_AT_SUFFIX, 1_000L).commit()
        AccountProgress.mergeJson(other, AccountProgress.toJson(here))
        assertEquals(0, other.getInt(key, -1))

        // Opened again after the reset somewhere: the count grows as before
        val later = """{"version":1,"values":{"$key":{"value":1,"at":3000,"reset":2000}}}"""
        AccountProgress.mergeJson(here, later)
        assertEquals(1, here.getInt(key, -1))
    }

    @Test
    fun unknownOrBrokenFilesAreIgnored() {
        val device = FakePrefs().flag(AppPrefs.IS_LIGHT_THEME_UNLOCKED, true, at = 1)
        for (json in listOf("", "not json", "[]", """{"values": 3}""",
            """{"version": 9, "values": {"future_key": {"value": 1, "at": 5}, "is_light_theme_unlocked": {"value": "yes"}}}""")) {
            assertFalse(json, AccountProgress.mergeJson(device, json))
        }
        assertTrue(device.getBoolean(AppPrefs.IS_LIGHT_THEME_UNLOCKED, false))
    }

    @Test
    fun olderVersionsProgressMovesIntoItsOwnFile() {
        val main = FakePrefs()
        main.edit()
            .putBoolean(AppPrefs.HAS_SEEN_PIANO_ROLL_TUTORIAL, true)
            .putBoolean(AppPrefs.HAS_OPENED_VERSE_OF_LIGHT, true)
            .putString("selected_theme_id", "gold")
            .apply()
        val progress = FakePrefs()
        AccountProgress.migrate(main, progress)
        assertTrue(progress.getBoolean(AppPrefs.HAS_SEEN_PIANO_ROLL_TUTORIAL, false))
        assertEquals(1, progress.getInt(AppPrefs.VERSE_OF_LIGHT_OPEN_COUNT, 0))
        assertEquals(setOf("selected_theme_id"), main.all.keys)
        // Moved with the oldest date, so anything the account already has wins
        val account = FakePrefs().flag(AppPrefs.HAS_SEEN_PIANO_ROLL_TUTORIAL, false, at = 1)
        assertTrue(AccountProgress.mergeJson(progress, AccountProgress.toJson(account)))
    }

    @Test
    fun aNewUsersFirstLaunchWritesNoMainPreferences() {
        val main = FakePrefs()
        AccountProgress.migrate(main, FakePrefs())
        assertTrue(main.all.isEmpty())
    }

    @Test
    fun aNewUserGetsNothingWritten() {
        val newUser = FakePrefs()
        AccountProgress.migrate(FakePrefs(), newUser)
        assertTrue(newUser.all.isEmpty())
    }

    @Test
    fun hintsTravelWithTheAccount() {
        val account = FakePrefs().flag(AppPrefs.HINT_METRONOME, true, at = 10)
        val device = FakePrefs()
        assertTrue(AccountProgress.mergeJson(device, AccountProgress.toJson(account)))
        assertTrue(device.getBoolean(AppPrefs.HINT_METRONOME, false))
    }
}
