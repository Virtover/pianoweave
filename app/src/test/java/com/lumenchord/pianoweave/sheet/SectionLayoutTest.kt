package com.lumenchord.pianoweave.sheet

import com.lumenchord.pianoweave.cloud.SongContent
import com.lumenchord.pianoweave.cloud.SongSidecar
import com.lumenchord.pianoweave.cloud.SongSidecars
import com.lumenchord.pianoweave.cloud.SongSidecarsTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import kotlin.random.Random

/**
 * The user's sections: made from the chart's at the first edit, then shown instead of them and never replaced by a
 * chart made again (fitted to it when its bars differ, and said so); merged between devices (labels section by
 * section, other ranges by the later layout); reset as an edit that syncs, so no device brings old sections back.
 */
class SectionLayoutTest {
    private lateinit var dir: File

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("section-layout").toFile()
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    /** Intro, verse 1, chorus, verse 2 (one group with verse 1), in 16 bars. */
    private val chart = ChordChartParser.parse(
        """{"metered": true, "key": {"tonic": "C", "pc": 0, "mode": "major", "fifths": 0},
        "chords": [{"root": "C", "root_pc": 0, "quality": "", "simple": ""}],
        "changes": [{"measure": 0, "start": 0, "seconds": 0, "chord": 0}],
        "sections": [{"name": "intro", "number": 0, "group": 0, "start": 0, "end": 4},
                     {"name": "verse", "number": 1, "group": 1, "start": 4, "end": 8},
                     {"name": "chorus", "number": 1, "group": 2, "start": 8, "end": 12, "times": 2},
                     {"name": "verse", "number": 2, "group": 1, "start": 12, "end": 16, "repeat_of": 1}]}""", 16
    )!!
    private val numbered = { name: String, n: Int -> "$name $n" }
    private fun layout(at: Long = 1) = SectionLayout.of(chart, 16, at)

    private val song = SongSidecarsTest.PLAIN
    private val content get() = SongContent(null, song)
    private fun device(name: String) = sectionLayoutSidecars(SongFileStore(File(dir, name)))
    private val key = SongFileStore.songKey(song)

    private fun labels(l: SectionLayout?, units: Int = 16) = SectionLayout.sectionsFor(chart, units, l).first.map { it.label }

    @Test
    fun theUsersSectionsReplaceTheGuesses() {
        assertEquals(2, chart.sections[2].times)
        val named = layout().renamed(1, " Strophe\n", false, 10, numbered)
        assertEquals(listOf(null, "Strophe", null, null), labels(named))
        // The whole group, numbered in order
        val group = named.renamed(3, "Refrain", true, 20, numbered)
        assertEquals(listOf(null, "Refrain 1", null, "Refrain 2"), labels(group))
        // Blank: the guess again
        assertEquals(listOf(null, null, null, "Refrain 2"), labels(group.renamed(1, "", false, 30, numbered)))
        // Kept as the chart had them: repeats, times, guesses
        val shown = SectionLayout.sectionsFor(chart, 16, group).first
        assertEquals(1, shown[3].repeatOf)
        assertEquals(2, shown[2].times)
        assertEquals("chorus", shown[2].name)
        assertEquals(SectionLayout.MAX_LABEL, layout().renamed(0, "x".repeat(500), false, 1, numbered).sections[0].label.length)
    }

    @Test
    fun aChartMadeAgainKeepsTheLayoutFittedAndSaysSo() {
        val named = layout().renamed(3, "Outro", false, 5, numbered)
        val (same, cut) = SectionLayout.sectionsFor(chart, 16, named)
        assertFalse(cut)
        assertEquals("Outro", same[3].label)
        // Fewer bars now: the last section is cut to them, and that is said
        val (fewer, cutNow) = SectionLayout.sectionsFor(chart, 14, named)
        assertTrue(cutNow)
        assertEquals(14, fewer.last().end)
        val (shorter, _) = SectionLayout.sectionsFor(chart, 10, named)
        assertEquals(3, shorter.size)
    }

    @Test
    fun renamesOfDifferentSectionsOnTwoDevicesBothStay() {
        val a = layout(1).renamed(0, "Opening", false, 100, numbered)
        val b = layout(2).renamed(2, "Hook", false, 200, numbered)
        val merged = a.merge(b)
        assertEquals(listOf("Opening", null, "Hook", null), labels(merged))
        assertEquals(merged, b.merge(a))
        // One section on both: the later
        val c = layout(3).renamed(2, "Refrain", false, 300, numbered)
        assertEquals("Refrain", labels(b.merge(c))[2])
        assertEquals("Refrain", labels(c.merge(b))[2])
    }

    @Test
    fun otherRangesGoByTheLaterLayout() {
        val split = layout(1).withSections(layout(1).sections.take(2) + UserSection(8, 16, "chorus", 0, 2, 1, "Long", 5), at = 500)
        val renamed = layout(1).renamed(0, "Opening", false, 400, numbered)
        assertEquals(split, split.merge(renamed))
        assertEquals(split, renamed.merge(split))
    }

    @Test
    fun aResetSyncsAndOutlastsOlderLayouts() {
        val named = layout(1).renamed(1, "Strophe", false, 100, numbered)
        val reset = named.reset(200)
        assertEquals(listOf(null, null, null, null), labels(reset))
        // Another device's older layout doesn't bring it back, either way round
        assertTrue(reset.merge(named).isReset)
        assertTrue(named.merge(reset).isReset)
        // An edit after the reset starts again from the chart's sections
        val again = SectionLayout.editable(chart, 16, reset, 300).renamed(2, "Hook", false, 300, numbered)
        assertEquals(listOf(null, null, "Hook", null), labels(again))
        assertFalse(again.merge(reset).isReset)
        // Undone: the layout before the reset, newer than the reset wherever it went
        val undone = reset.restored(named, 400)
        assertEquals(listOf(null, "Strophe", null, null), labels(undone.merge(reset)))
        assertEquals(SectionLayout.parse(reset.toJson()), reset)
    }

    @Test
    fun layoutsMeetThroughDrive() {
        device("a").write(key, layout(1).renamed(0, "Opening", false, 100, numbered))
        device("b").write(key, layout(2).renamed(2, "Hook", false, 200, numbered))
        val fromA = SongSidecars.split(SongSidecars.attach(song, device("a").read(content)))
        assertEquals(listOf(SongSidecars.Taken.STORED), fromA.sidecars.map { device("b").take(content, it) })
        val union = SongSidecars.union(device("b").read(content), fromA.sidecars) { false }
        val drive = SongSidecars.split(SongSidecars.attach(song, union))
        assertEquals(listOf(SongSidecars.Taken.STORED), drive.sidecars.map { device("a").take(content, it) })
        for (side in listOf("a", "b")) assertEquals(listOf("Opening", null, "Hook", null), labels(device(side).read(key)))
        assertEquals(device("a").ids(content), device("b").ids(content))
        assertEquals(SongSidecars.Taken.HELD, device("a").take(content, drive.sidecars[0]))
        // A reset made on A reaches B and stays there
        device("a").write(key, device("a").read(key)!!.reset(System.currentTimeMillis()))
        val resetSidecar = device("a").read(content).single()
        assertEquals(SongSidecars.Taken.STORED, device("b").take(content, resetSidecar))
        assertTrue(device("b").read(key)!!.isReset)
    }

    @Test
    fun badLayoutsAreRejectedWithoutACrash() {
        val newer = SongSidecar.of("section-layout", UserSidecars.NAME, "v", 1, """{"version": 9}""".toByteArray())
        assertEquals(SongSidecars.Taken.FOREIGN, device("a").take(content, newer))
        val damaged = SongSidecar.of("section-layout", UserSidecars.NAME, "v", 1, "{".toByteArray())
        assertEquals(SongSidecars.Taken.STALE, device("a").take(content, damaged))
        assertEquals(SongSidecars.Taken.STALE, device("a").take(content, SongSidecar("section-layout", UserSidecars.NAME, "v", 1, byteArrayOf(1, 2))))
        // Overlapping or out-of-range sections: not a layout
        assertNull(SectionLayout.parse(layout().toJson().replace("\"end\":4", "\"end\":6")))
        assertNull(SectionLayout.parse(layout().toJson().replace("\"unit_count\":16", "\"unit_count\":10")))
        val random = Random(3)
        val text = layout().renamed(1, "Verse", true, 9, numbered).toJson()
        repeat(2_000) {
            val damagedText = StringBuilder(text)
            repeat(1 + random.nextInt(3)) { damagedText.setCharAt(random.nextInt(damagedText.length), "{}[]\":,0123456789aez".random(random)) }
            val parsed = SectionLayout.parse(damagedText.toString()) ?: return@repeat
            SectionLayout.sectionsFor(chart, 16, parsed)
        }
        // A file damaged on disk reads as none, and a temp file a crash left is never read
        File(dir, "a").mkdirs()
        File(File(dir, "a"), "$key.json").writeText("{\"version\":1,\"sect")
        File(File(dir, "a"), "$key.json.tmp-1").writeText(layout().toJson())
        assertNull(device("a").read(key))
        assertTrue(device("a").ids(content).isEmpty())
    }
}
