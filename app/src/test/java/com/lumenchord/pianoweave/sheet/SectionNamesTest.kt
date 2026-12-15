package com.lumenchord.pianoweave.sheet

import com.lumenchord.pianoweave.cloud.SongContent
import com.lumenchord.pianoweave.cloud.SongSidecar
import com.lumenchord.pianoweave.cloud.SongSidecars
import com.lumenchord.pianoweave.cloud.SongSidecarsTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * Section names the user writes: kept apart from the chart, so a chart made again keeps them; matched by a section's
 * first bar and group; merged between devices entry by entry (the later edit of a section wins, edits of different
 * sections both stay), through the song's Drive file as a sidecar of their own.
 */
class SectionNamesTest {
    private lateinit var dir: File

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("section-names").toFile()
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    /** Intro, verse 1, chorus, verse 2 (same chords as verse 1: one group). */
    private val chart = ChordChartParser.parse(
        """{"metered": true, "key": {"tonic": "C", "pc": 0, "mode": "major", "fifths": 0},
        "chords": [{"root": "C", "root_pc": 0, "quality": "", "simple": ""}],
        "changes": [{"measure": 0, "start": 0, "seconds": 0, "chord": 0}],
        "sections": [{"name": "intro", "number": 0, "group": 0, "start": 0, "end": 4},
                     {"name": "verse", "number": 1, "group": 1, "start": 4, "end": 8},
                     {"name": "chorus", "number": 1, "group": 2, "start": 8, "end": 12},
                     {"name": "verse", "number": 2, "group": 1, "start": 12, "end": 16, "repeat_of": 1}]}""", 16
    )!!

    private val song = SongSidecarsTest.PLAIN
    private val content get() = SongContent(null, song)
    private fun device(name: String) = SectionNameSidecars(SectionNameStore(File(dir, name)))
    private fun store(name: String) = SectionNameStore(File(dir, name))
    private val key = SectionNameStore.songKey(song)

    @Test
    fun aSectionTakesItsOwnNameOrItsGroups() {
        var names = SectionNames.EMPTY.renamed(chart, 1, "  Strophe A\n", wholeGroup = false, at = 10)
        assertEquals(SectionNames.UserName("Strophe A", 0), names.nameOf(chart, 1))
        assertNull(names.nameOf(chart, 3))
        // The whole group: numbered in order, and a section's own name gives way
        names = names.renamed(chart, 3, "Refrain", wholeGroup = true, at = 20)
        assertEquals(SectionNames.UserName("Refrain", 1), names.nameOf(chart, 1))
        assertEquals(SectionNames.UserName("Refrain", 2), names.nameOf(chart, 3))
        // A group of one is not numbered
        names = names.renamed(chart, 2, "Hook", wholeGroup = true, at = 30)
        assertEquals(SectionNames.UserName("Hook", 0), names.nameOf(chart, 2))
        // Blank: the guess again
        names = names.renamed(chart, 2, " ", wholeGroup = true, at = 40)
        assertNull(names.nameOf(chart, 2))
        assertEquals(SectionNames.MAX_NAME, SectionNames.EMPTY.renamed(chart, 0, "x".repeat(500), false, 1).entries[0].name.length)
    }

    @Test
    fun aChartMadeAgainKeepsTheNames() {
        val names = SectionNames.EMPTY.renamed(chart, 2, "Hook", wholeGroup = false, at = 1)
        // Another server's chart: other names guessed, other sections after it, the same section at bar 8 in group 2
        val again = ChordChartParser.parse(
            """{"metered": true, "key": {"tonic": "C", "pc": 0, "mode": "major", "fifths": 0},
            "chords": [], "changes": [],
            "sections": [{"name": "intro", "number": 0, "group": 0, "start": 0, "end": 8},
                         {"name": "bridge", "number": 1, "group": 2, "start": 8, "end": 16}]}""", 16
        )!!
        assertEquals("Hook", names.nameOf(again, 1)?.name)
        assertNull(names.nameOf(again, 0))
    }

    @Test
    fun editsOfDifferentSectionsOnTwoDevicesBothStay() {
        val a = SectionNames.EMPTY.renamed(chart, 0, "Opening", false, at = 100)
        val b = SectionNames.EMPTY.renamed(chart, 2, "Hook", false, at = 200)
        val merged = a.merge(b)
        assertEquals("Opening", merged.nameOf(chart, 0)?.name)
        assertEquals("Hook", merged.nameOf(chart, 2)?.name)
        assertEquals(merged, b.merge(a))
    }

    @Test
    fun ofTwoEditsOfOneSectionTheLaterWins() {
        val older = SectionNames.EMPTY.renamed(chart, 2, "Hook", false, at = 100)
        val newer = SectionNames.EMPTY.renamed(chart, 2, "Refrain", false, at = 200)
        assertEquals("Refrain", older.merge(newer).nameOf(chart, 2)?.name)
        assertEquals("Refrain", newer.merge(older).nameOf(chart, 2)?.name)
        // A name given back to the guess later wins too, and stays as an edit so it reaches the other device
        val reset = newer.renamed(chart, 2, "", false, at = 300)
        assertNull(reset.merge(older).nameOf(chart, 2))
        assertNull(older.merge(reset).nameOf(chart, 2))
        // The same moment on both: the same choice on each device
        val tieA = SectionNames.EMPTY.renamed(chart, 2, "A", false, at = 5)
        val tieB = SectionNames.EMPTY.renamed(chart, 2, "B", false, at = 5)
        assertEquals(tieA.merge(tieB), tieB.merge(tieA))
    }

    @Test
    fun namesSurviveTheirJsonAndNeverThrowOnGarbage() {
        val names = SectionNames.EMPTY.renamed(chart, 1, "Verse \"one\"", true, 7).renamed(chart, 2, "Hook", false, 8)
        assertEquals(names, (SectionNames.parse(names.toJson()) as SectionNamesParse.Ok).names)
        assertEquals(SectionNamesParse.Newer, SectionNames.parse("""{"version": 2, "names": []}"""))
        for (text in listOf("", "[]", "{}", "{\"version\": 1}", "{\"version\": \"x\", \"names\": []}", "{\"version\": 0, \"names\": []}")) {
            assertEquals(text, SectionNamesParse.Invalid, SectionNames.parse(text))
        }
        // A damaged entry is left out, the rest kept
        val partly = SectionNames.parse("""{"version": 1, "names": [{"start": 1}, {"start": 8, "group": 2, "name": "Hook", "at": 3}]}""")
        assertEquals(1, (partly as SectionNamesParse.Ok).names.entries.size)
    }

    @Test
    fun theStoreKeepsNamesPerSong() {
        val names = SectionNames.EMPTY.renamed(chart, 2, "Hook", false, 1)
        store("a").write(key, names)
        assertEquals(names, store("a").read(key))
        assertEquals(names.version, store("a").version(key))
        assertNull(store("a").read("0".repeat(64)))
        // Not a key: never a path
        store("a").write("../x", names)
        assertNull(store("a").read("../x"))
        store("a").delete(key)
        assertNull(store("a").read(key))
        assertTrue(File(dir, "a").listFiles().orEmpty().isEmpty())
    }

    @Test
    fun renamesOnTwoDevicesMeetThroughDrive() {
        store("a").write(key, SectionNames.EMPTY.renamed(chart, 0, "Opening", false, 100))
        store("b").write(key, SectionNames.EMPTY.renamed(chart, 2, "Hook", false, 200))
        // A uploads; B downloads, takes Drive's (merged into its own), and uploads the union
        val fromA = SongSidecars.split(SongSidecars.attach(song, device("a").read(content)))
        assertEquals(listOf(SongSidecars.Taken.STORED), fromA.sidecars.map { device("b").take(content, it) })
        val union = SongSidecars.union(device("b").read(content), fromA.sidecars) { false }
        assertEquals(1, union.size)
        val drive = SongSidecars.split(SongSidecars.attach(song, union))
        // A takes it: both names on both devices, and the two name the same set (nothing more to sync)
        assertEquals(listOf(SongSidecars.Taken.STORED), drive.sidecars.map { device("a").take(content, it) })
        for (side in listOf("a", "b")) {
            val names = store(side).read(key)!!
            assertEquals("Opening", names.nameOf(chart, 0)?.name)
            assertEquals("Hook", names.nameOf(chart, 2)?.name)
        }
        assertEquals(device("a").ids(content), device("b").ids(content))
        assertEquals(SongSidecars.Taken.HELD, device("a").take(content, drive.sidecars[0]))
        assertTrue(device("a").ids(content).single().startsWith("section-names/song/"))
    }

    @Test
    fun drivesNamesThatCantBeReadAreLeftAlone() {
        val newer = SongSidecar.of(SectionNameSidecars.KIND, SectionNameSidecars.NAME, "v", 1, """{"version": 9, "names": []}""".toByteArray())
        assertEquals(SongSidecars.Taken.FOREIGN, device("a").take(content, newer))
        val damaged = SongSidecar.of(SectionNameSidecars.KIND, SectionNameSidecars.NAME, "v", 1, "{".toByteArray())
        assertEquals(SongSidecars.Taken.STALE, device("a").take(content, damaged))
        val broken = SongSidecar(SectionNameSidecars.KIND, SectionNameSidecars.NAME, "v", 1, byteArrayOf(1, 2, 3))
        assertEquals(SongSidecars.Taken.STALE, device("a").take(content, broken))
        assertTrue(device("a").ids(content).isEmpty())
    }
}
