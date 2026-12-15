package com.lumenchord.pianoweave.sheet

import com.lumenchord.pianoweave.cloud.SongContent
import com.lumenchord.pianoweave.cloud.SongSidecar
import com.lumenchord.pianoweave.cloud.SongSidecars
import com.lumenchord.pianoweave.cloud.SongSidecarsTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * Charts kept on the device, and when one is asked of the server: sheet music kept before charts existed has none and
 * is asked once more (the answer replacing the score), a song with neither gets both from one request, and a score the
 * server made without a chart isn't asked again for a while. Charts travel to the other device through Drive as a kind
 * of their own, so it draws them without asking the server.
 */
class ChordChartsTest {
    private lateinit var dir: File

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("chord-charts").toFile()
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    private fun store(name: String = "a") = SheetMusicStore(File(dir, name))
    private val song = SongSidecarsTest.PLAIN
    private val key = SheetMusicStore.keyFor(song)
    private val content get() = SongContent(null, song)

    /** The server's answer before charts, and with one (a two-bar chart for the fixture's two bars). */
    private val oldAnswer = SheetScoreParserTest.FIXTURE.toByteArray()
    private val chartJson = """{"metered":true,"key":{"tonic":"C","pc":0,"mode":"major","fifths":0},""" +
            """"chords":[{"root":"C","root_pc":0,"quality":"","simple":""}],""" +
            """"changes":[{"measure":0,"start":0,"seconds":0,"chord":0}]}"""
    private val newAnswer = SheetScoreParserTest.FIXTURE.replaceFirst("{", "{\"chart\":$chartJson,").toByteArray()
    private val now = 1_000_000_000_000L

    @Test
    fun sheetMusicKeptBeforeChartsIsAskedOnceMoreAndReplaced() {
        val s = store()
        s.write(key, SheetMusicStore.Kind.SCORE, oldAnswer)
        assertTrue(ChordCharts.mayBeMissing(s, key, now))
        assertEquals(ChartLookup.Missing, ChordCharts.lookup(s, key, now = now))
        // The answer replaces the score and keeps its chart on its own
        ChordCharts.keep(s, key, newAnswer, now)
        assertArrayEquals(newAnswer, s.read(key, SheetMusicStore.Kind.SCORE))
        val found = ChordCharts.lookup(s, key, now = now) as ChartLookup.Found
        assertTrue(ChordChartParser.parse(found.json, 2)!!.metered)
        assertFalse(ChordCharts.mayBeMissing(s, key, now))
    }

    @Test
    fun aSongWithNeitherGetsBothFromOneAnswer() {
        val s = store()
        assertEquals(ChartLookup.Missing, ChordCharts.lookup(s, key, now = now))
        ChordCharts.keep(s, key, newAnswer, now)
        assertTrue(s.contains(key, SheetMusicStore.Kind.SCORE))
        assertTrue(s.contains(key, SheetMusicStore.Kind.CHART))
    }

    @Test
    fun anAnswerWithoutAChartIsNotAskedAgainForAWhile() {
        val s = store()
        ChordCharts.keep(s, key, oldAnswer, now)
        assertEquals(ChartLookup.None, ChordCharts.lookup(s, key, now = now + 1000))
        assertFalse(ChordCharts.mayBeMissing(s, key, now + 1000))
        // After the wait (the server may have been updated): asked again
        val later = now + ChordCharts.NO_CHART_RETRY_MS
        assertEquals(ChartLookup.Missing, ChordCharts.lookup(s, key, now = later))
        assertTrue(ChordCharts.mayBeMissing(s, key, later))
        // A clock set back is no reason to wait for ever
        assertEquals(ChartLookup.Missing, ChordCharts.lookup(s, key, now = now - 1))
        // A chart arriving later (Drive, or another answer) wins over the memory
        ChordCharts.keep(s, key, newAnswer, later)
        assertTrue(ChordCharts.lookup(s, key, now = later) is ChartLookup.Found)
    }

    @Test
    fun aScoreKeptWithItsChartInsideNeedsNoRequest() {
        // Kept by the app before this one from a server that already sent charts, or a score taken from Drive
        val s = store()
        s.write(key, SheetMusicStore.Kind.SCORE, newAnswer)
        assertTrue(ChordCharts.mayBeMissing(s, key, now))
        assertTrue(ChordCharts.lookup(s, key, now = now) is ChartLookup.Found)
        // Kept on its own from then on
        assertTrue(s.contains(key, SheetMusicStore.Kind.CHART))
    }

    @Test
    fun theChartReachesTheOtherDeviceThroughDrive() {
        // B has the old score from Drive already; A asked again and has the chart
        store("b").write(key, SheetMusicStore.Kind.SCORE, oldAnswer)
        ChordCharts.keep(store("a"), key, newAnswer, now)
        val a = SheetSidecars(store("a"))
        val b = SheetSidecars(store("b"))
        // The memory of a missing chart never travels; the chart does, and changes what Drive names
        assertTrue(a.ids(content).none { it.startsWith("sheet-nochart") })
        assertTrue(a.ids(content).any { it.startsWith("sheet-chart/") })
        assertNotEquals(SongSidecars.digest(a.ids(content)), SongSidecars.digest(b.ids(content)))
        val drive = SongSidecars.split(SongSidecars.attach(song, a.read(content)))
        val taken = drive.sidecars.associate { it.kind to b.take(content, it) }
        assertEquals(SongSidecars.Taken.STORED, taken["sheet-chart"])
        assertEquals(SongSidecars.Taken.HELD, taken["sheet-score"])
        assertTrue(ChordCharts.lookup(store("b"), key, now = now) is ChartLookup.Found)
        assertEquals(SongSidecars.digest(a.ids(content)), SongSidecars.digest(b.ids(content)))
    }

    @Test
    fun aDamagedChartFromDriveIsNotKept() {
        val b = SheetSidecars(store("b"))
        val damaged = SongSidecar.of("sheet-chart", key, SheetMusicStore.ENGRAVING.toString(), 1, "{\"key\":".toByteArray())
        assertEquals(SongSidecars.Taken.STALE, b.take(content, damaged))
        val none = SongSidecar.of("sheet-nochart", key, SheetMusicStore.ENGRAVING.toString(), 1, "1".toByteArray())
        assertFalse(b.owns(none.kind))
        assertFalse(store("b").contains(key, SheetMusicStore.Kind.CHART))
    }
}
