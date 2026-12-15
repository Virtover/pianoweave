package com.lumenchord.pianoweave.util

import com.google.gson.JsonParser
import com.lumenchord.pianoweave.api.placeholderMetadata
import com.lumenchord.pianoweave.midi.StoredMidi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The Learn screen's "Recent" songs: the order, the times kept by song key, pruning, and the merge with the account's copy. */
class RecentSongsTest {

    private fun song(key: String, addedAt: Long, deleted: Boolean = false) = StoredMidi(
        file = File("$key.mid".replace('/', '_').replace(':', '_')),
        videoUrl = key,
        metadata = placeholderMetadata(key),
        isDeleted = deleted,
        addedAt = addedAt
    )

    private val a = song("https://youtu.be/a", addedAt = 100)
    private val b = song("https://youtu.be/b", addedAt = 200)
    private val c = song("https://youtu.be/b#ensemble", addedAt = 300)
    private val library = listOf(c, b, a)

    private fun keys(vararg songs: StoredMidi) = songs.map { it.videoUrl }

    @Test
    fun songsComeByTheLaterOfAddedAndOpened() {
        assertEquals(keys(c, b, a), keys(*RecentSongs.ordered(library, emptyMap(), null, 3).toTypedArray()))
        // Opened after c was added: first; opened before b was added: as if never opened
        val uses = mapOf(a.videoUrl to 400L, b.videoUrl to 150L)
        assertEquals(keys(a, c, b), keys(*RecentSongs.ordered(library, uses, null, 3).toTypedArray()))
    }

    @Test
    fun eachSongOnceWithoutTheReadyOneOrDeletedOnesAndAtMostTheLimit() {
        val gone = song("https://youtu.be/gone", addedAt = 900, deleted = true)
        val ordered = RecentSongs.ordered(library + gone, mapOf(gone.videoUrl to 1000L, a.videoUrl to 500L), exclude = c, limit = 5)
        assertEquals(keys(a, b), keys(*ordered.toTypedArray()))
        assertEquals(1, RecentSongs.ordered(library, emptyMap(), null, 1).size)
    }

    @Test
    fun openingASongMovesItToTheTopAndKeepsOneTimePerSong() {
        val prefs = FakePrefs()
        RecentSongs.recordUse(prefs, a, library, now = 1_000)
        val uses = RecentSongs.recordUse(prefs, a, library, now = 2_000)
        assertEquals(mapOf(a.videoUrl to 2_000L), uses)
        assertEquals(uses, RecentSongs.read(prefs))
        assertEquals(a, RecentSongs.ordered(library, uses, null, 3).first())
    }

    @Test
    fun songsNoLongerInTheLibraryArePruned() {
        val prefs = FakePrefs()
        RecentSongs.recordUse(prefs, a, library, now = 1_000)
        RecentSongs.recordUse(prefs, b, library, now = 2_000)
        assertEquals(mapOf(b.videoUrl to 2_000L), RecentSongs.prune(prefs, listOf(b, c)))
        assertEquals(mapOf(b.videoUrl to 2_000L), RecentSongs.read(prefs))
    }

    @Test
    fun atMostMaxEntriesTheLatestKept() {
        val many = (1..RecentSongs.MAX_ENTRIES + 10).associate { "k$it" to it.toLong() }
        val kept = RecentSongs.pruned(many, many.keys)
        assertEquals(RecentSongs.MAX_ENTRIES, kept.size)
        assertFalse("k1" in kept)
        assertTrue("k${RecentSongs.MAX_ENTRIES + 10}" in kept)
    }

    @Test
    fun mergePerSongTheLaterTimeWinsAndDeletedSongsGoOnBothSides() {
        val here = FakePrefs()
        RecentSongs.recordUse(here, a, library, now = 5_000)
        RecentSongs.recordUse(here, b, library, now = 1_000)
        // The other device: b opened later, a earlier, and a song this device deleted (no longer in its library)
        val there = JsonParser.parseString(
            """{"${a.videoUrl}": 3000, "${b.videoUrl}": 4000, "https://youtu.be/deleted": 9000}"""
        ).asJsonObject
        assertTrue(RecentSongs.merge(here, there, keys(*library.toTypedArray()).toSet()))
        val merged = mapOf(a.videoUrl to 5_000L, b.videoUrl to 4_000L)
        assertEquals(merged, RecentSongs.read(here))
        // What goes up is the merged, pruned copy; merging the same again changes nothing
        assertEquals(merged, RecentSongs.fromJson(RecentSongs.toJson(merged, forAccount = true)))
        assertFalse(RecentSongs.merge(here, there, keys(*library.toTypedArray()).toSet()))
    }

    @Test
    fun theAccountCopyRoundTripsThroughProgressAndIgnoresBadEntries() {
        val device = FakePrefs()
        RecentSongs.recordUse(device, a, library, now = 7_000)
        val legacyImport = song("file://song.mid", addedAt = 50)
        RecentSongs.recordUse(device, legacyImport, library + legacyImport, now = 8_000)
        val json = AccountProgress.toJson(device)
        // A legacy shared key names different songs on different devices: it stays here
        assertFalse("file://" in json)

        val other = FakePrefs()
        val libraryKeys = keys(*library.toTypedArray()).toSet()
        assertTrue(AccountProgress.mergeJson(other, json, libraryKeys))
        assertEquals(mapOf(a.videoUrl to 7_000L), RecentSongs.read(other))

        // Broken or foreign entries are skipped; a file of an older version (no "recent") leaves the times alone
        val broken = """{"version":1,"values":{},"recent":{"${b.videoUrl}":"soon","":5,"${c.videoUrl}":-1,"x":[1]}}"""
        assertFalse(AccountProgress.mergeJson(other, broken, libraryKeys))
        assertFalse(AccountProgress.mergeJson(other, """{"version":1,"values":{}}""", libraryKeys))
        assertEquals(mapOf(a.videoUrl to 7_000L), RecentSongs.read(other))
        // Without the library's keys (as in the older callers) the times are not touched
        assertFalse(AccountProgress.mergeJson(FakePrefs(), json))
    }
}
