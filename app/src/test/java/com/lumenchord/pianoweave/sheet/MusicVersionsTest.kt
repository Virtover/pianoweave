package com.lumenchord.pianoweave.sheet

import com.google.gson.JsonParser
import com.lumenchord.pianoweave.cloud.SidecarSource
import com.lumenchord.pianoweave.cloud.SongContent
import com.lumenchord.pianoweave.cloud.SongSidecars
import com.lumenchord.pianoweave.cloud.SongSidecarsTest
import com.lumenchord.pianoweave.ui.viewmodel.sheetMusicRequest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.Base64

/**
 * Newer versions of a song's sheet music and chords: offered only where they look different, shown only when the user
 * says so, undone exactly, and the same on every device in the end, whatever was interrupted.
 */
class MusicVersionsTest {
    private lateinit var dir: File

    @Before fun setUp() { dir = Files.createTempDirectory("music-versions").toFile() }
    @After fun tearDown() { dir.deleteRecursively() }

    private val midi = SongSidecarsTest.PLAIN
    private val content get() = SongContent(null, midi)
    private val key = SheetMusicStore.keyFor(midi)
    private val json = javaClass.getResource("/sheet/four-bars.json")!!.readText()

    /** The fixture as the server makes it at [score].[chart] (null: before it told), its first chord [chord], its third note's bar other notes. */
    private fun answer(score: Int?, chart: Int?, chord: String = "C", isMinorKey: Boolean = false): ByteArray = JsonParser.parseString(json).asJsonObject.apply {
        remove("revisions")
        if (score != null) add("revisions", JsonParser.parseString("""{"score":$score,"chart":$chart}"""))
        getAsJsonObject("chart").getAsJsonArray("chords")[0].asJsonObject.addProperty("root", chord)
        if (isMinorKey) getAsJsonObject("key").addProperty("mode", "minor")
    }.toString().toByteArray()

    private inner class Device(name: String, val isOld: Boolean = false) {
        val store = SheetMusicStore(File(dir, "$name/sheets"))
        val versions = MusicVersions(store)
        val choices = musicChoiceSidecars(SongFileStore(File(dir, "$name/choices")))
        val sheets = SheetSidecars(store)
        val sources: List<SidecarSource> = if (isOld) listOf(sheets) else listOf(choices, sheets, MusicVersionSidecars(store, sheets, choices))
        private val songKey = SongFileStore.songKey(midi)
        var choice: MusicChoice
            get() = choices.read(songKey) ?: MusicChoice.NONE
            set(value) = choices.write(songKey, value)
        fun updates(layout: SectionLayout? = null, edits: ChordEdits? = null) = versions.updates(key, choice, layout, edits)
        fun chord() = (versions.shown(key, choice)!!.chart as ChartLookup.Found).json.let { ChordChartParser.parse(it)!!.chords[0].root }
        fun update(now: Long, parts: Set<MusicPart> = setOf(MusicPart.CHART)) { val to = updates().to!!; choice = versions.change(key, choice, parts) { c, p -> c.updated(p, to, now) } }
        fun undo(now: Long, parts: Set<MusicPart> = setOf(MusicPart.CHART)) { choice = versions.change(key, choice, parts) { c, p -> c.undone(p, now) } }

        /** One sync with [drive], as SongSidecarSync does it; Drive's file after it. */
        fun sync(drive: ByteArray): ByteArray {
            val split = SongSidecars.split(drive)
            val stale = HashSet<String>()
            for (s in split.sidecars) if (sources.firstOrNull { it.owns(s.kind) }?.take(content, s) == SongSidecars.Taken.STALE) stale += s.id
            if (!SongSidecars.needsUpload(sources.flatMap { it.ids(content) }, split.sidecars.map { it.id })) return drive
            return SongSidecars.attach(split.midi, SongSidecars.union(sources.flatMap { it.read(content) }, split.sidecars) { it.id in stale })
        }
    }

    private fun device(name: String, first: ByteArray? = answer(null, null)) = Device(name).also { d -> first?.let { ChordCharts.keep(d.store, key, it) } }
    private val server = Revisions(1, 2)

    @Test
    fun `a newer chart that looks different is offered, and nothing changes until it is chosen`() {
        val d = device("a")
        assertTrue(d.versions.needsAnswer(key, d.choice, server))
        assertEquals(server, d.versions.keep(key, answer(1, 2, "D")))
        assertFalse(d.versions.needsAnswer(key, d.choice, server))
        assertEquals("C", d.chord())
        val offer = d.updates()
        assertEquals(setOf(MusicPart.CHART), offer.available)
        assertEquals(setOf(MusicPart.CHART), offer.offered)
        assertEquals(emptySet<MusicPart>(), offer.undoable)

        d.update(10)
        assertEquals("D", d.chord())
        assertEquals(setOf(MusicPart.CHART), d.updates().undoable)
        assertEquals(emptySet<MusicPart>(), d.updates().available)
    }

    @Test
    fun `a newer version that looks the same is remembered and never mentioned`() {
        val d = device("a")
        assertEquals(server, d.versions.keep(key, answer(1, 2)))
        assertEquals(MusicUpdates.NONE, d.updates())
        assertFalse(d.versions.needsAnswer(key, d.choice, server))
        assertFalse("not kept twice", d.store.contains(MusicVersions.answerKey(key, server), SheetMusicStore.Kind.SCORE))
        // Till the server is newer still
        assertTrue(d.versions.needsAnswer(key, d.choice, Revisions(1, 3)))
    }

    @Test
    fun `a difference the user's own edits hide is not offered, and is once they are gone`() {
        val d = device("a")
        d.versions.keep(key, answer(1, 2, "D"))
        val edits = ChordEdits(true, listOf(ChordEdit(0, EditedChord(0, "", null), 5)))
        assertEquals(emptySet<MusicPart>(), d.updates(edits = edits).offered)
        assertEquals(setOf(MusicPart.CHART), d.updates(edits = null).offered)
    }

    @Test
    fun `kept as it is, it isn't offered again, stays there to choose, and the next one is offered`() {
        val d = device("a")
        d.versions.keep(key, answer(1, 2, "D"))
        d.choice = d.choice.kept(setOf(MusicPart.CHART), server, 10)
        assertEquals("C", d.chord())
        assertEquals(emptySet<MusicPart>(), d.updates().offered)
        assertEquals(setOf(MusicPart.CHART), d.updates().available)
        assertTrue(d.versions.needsAnswer(key, d.choice, Revisions(1, 3)))
        d.versions.keep(key, answer(1, 3, "E"))
        assertEquals(setOf(MusicPart.CHART), d.updates().offered)
    }

    @Test
    fun `an undo brings back exactly what was shown, after any number of updates`() {
        val d = device("a")
        val first = d.versions.shown(key, d.choice)!!
        d.versions.keep(key, answer(1, 2, "D"))
        d.update(10)
        d.undo(20)
        val back = d.versions.shown(key, d.choice)!!
        assertEquals((first.chart as ChartLookup.Found).json, (back.chart as ChartLookup.Found).json)
        assertEquals(first.id, back.id)
        assertEquals(first.score.events, back.score.events)
        // Gone back from, not offered; still there
        assertEquals(emptySet<MusicPart>(), d.updates().offered)
        assertEquals(setOf(MusicPart.CHART), d.updates().available)
        assertEquals(emptySet<MusicPart>(), d.updates().undoable)

        d.update(30)
        d.versions.keep(key, answer(1, 3, "E"))
        d.update(40)
        assertEquals("E", d.chord())
        d.undo(50)
        assertEquals("D", d.chord())
    }

    @Test
    fun `a newer version that looks like the first is offered to someone shown another`() {
        val d = device("a")
        d.versions.keep(key, answer(1, 2, "D"))
        d.update(10)
        assertEquals("D", d.chord())
        // The next revision goes back to what the first said: it differs from what is shown, so it is offered
        assertTrue(d.versions.needsAnswer(key, d.choice, Revisions(1, 3)))
        d.versions.keep(key, answer(1, 3, "C"), d.choice)
        assertEquals(setOf(MusicPart.CHART), d.updates().offered)
        d.update(20)
        assertEquals("C", d.chord())
        d.undo(30)
        assertEquals("D", d.chord())
    }

    @Test
    fun `sheet music and chords are chosen apart`() {
        val d = device("a")
        d.versions.keep(key, answer(2, 2, "D", isMinorKey = true))
        assertEquals(MusicPart.entries.toSet(), d.updates().offered)
        d.update(10, setOf(MusicPart.SCORE))
        assertTrue(d.versions.shown(key, d.choice)!!.score.isMinor)
        assertEquals("C", d.chord())
        assertEquals(setOf(MusicPart.CHART), d.updates().offered)
        d.update(20)
        d.undo(30, setOf(MusicPart.SCORE))
        assertFalse(d.versions.shown(key, d.choice)!!.score.isMinor)
        assertEquals("D", d.chord())
    }

    @Test
    fun `a chart with other bars than the sheet music comes and goes with it`() {
        val d = device("a")
        val moved = JsonParser.parseString(String(answer(2, 2, "D"))).asJsonObject.apply { getAsJsonArray("measures")[1].asJsonObject.addProperty("seconds", 2.5) }.toString().toByteArray()
        d.versions.keep(key, moved)
        d.update(10)
        assertEquals("D", d.chord())
        assertEquals(2, d.versions.shown(key, d.choice)!!.revisions.score)
        d.undo(20)
        assertEquals("first/first", d.versions.shown(key, d.choice)!!.id)
    }

    @Test
    fun `answers that aren't whole sheet music, or say no revision, are never kept`() {
        val d = device("a")
        val whole = String(answer(1, 2, "D"))
        for (cut in listOf(1, 100, whole.length - 1)) assertNull(d.versions.keep(key, whole.take(cut).toByteArray()))
        assertNull(d.versions.keep(key, answer(null, null, "D")))
        assertEquals(MusicUpdates.NONE, d.updates())
        for (bad in listOf("1", "1.2.3", "-1.2", "0.1", "a.b", "", "99999999999.1")) assertNull(bad, Revisions.parse(bad))
        for (bad in listOf("null", "3", "{}", "[1,2]", """{"score":"x","chart":2}""", """{"score":1}""")) assertNull(bad, Revisions.read(JsonParser.parseString(bad)))
    }

    @Test
    fun `stopped at any write, the old version or the new one is whole`() {
        val d = device("a")
        d.store.beforeCommit = { throw IOException("disk full") }
        runCatching { d.versions.keep(key, answer(1, 2, "D")) }
        assertEquals("C", d.chord())
        assertEquals(MusicUpdates.NONE, d.updates())
        // Stopped between the answer and the note of it: asked again
        var writes = 0
        d.store.beforeCommit = { if (++writes == 2) throw IOException("off") }
        runCatching { d.versions.keep(key, answer(1, 2, "D")) }
        assertEquals("C", d.chord())
        assertTrue(d.versions.needsAnswer(key, d.choice, server))
        d.store.beforeCommit = null
        d.versions.keep(key, answer(1, 2, "D"))
        // The newer one lost (the store's room, a damaged file): the first is shown, and the newer asked for again
        d.update(10)
        d.store.delete(MusicVersions.answerKey(key, server))
        assertEquals("C", d.chord())
        assertTrue(d.versions.needsAnswer(key, d.choice, server))
    }

    @Test
    fun `sheet music from before charts keeps its look when its chart is fetched`() {
        val d = device("a", null)
        val old = JsonParser.parseString(String(answer(null, null))).asJsonObject.apply { remove("chart") }.toString().toByteArray()
        d.store.write(key, SheetMusicStore.Kind.SCORE, old)
        ChordCharts.keep(d.store, key, answer(2, 2, "D", isMinorKey = true))
        assertArrayEquals(old, d.store.read(key, SheetMusicStore.Kind.SCORE))
        assertEquals("D", d.chord())
    }

    @Test
    fun `a choice on one device is shown on the other, also with an older app in between`() {
        val a = device("a")
        val b = device("b")
        val old = Device("old", isOld = true).also { ChordCharts.keep(it.store, key, answer(null, null)) }
        var drive = a.sync(midi)
        a.versions.keep(key, answer(1, 2, "D"))
        a.update(10)
        drive = a.sync(drive)
        drive = old.sync(drive)
        drive = b.sync(drive)
        assertEquals("D", b.chord())
        assertEquals("the older app goes on as it was", 3, SheetMusicStore.ENGRAVING)
        assertEquals("C", (ChordCharts.lookup(old.store, key) as ChartLookup.Found).let { ChordChartParser.parse(it.json)!!.chords[0].root })
        // Undone there, and it is undone here; an old copy never brings anything back
        b.undo(20)
        drive = old.sync(b.sync(drive))
        a.sync(drive)
        assertEquals("C", a.chord())
        assertEquals(emptySet<MusicPart>(), a.updates().offered)
        assertEquals(a.choice, b.choice)
        assertEquals("nothing more to send", drive.size, b.sync(a.sync(drive)).size)
    }

    @Test
    fun `chosen on both while offline, the later choice wins on both`() {
        for ((updateAt, keepAt) in listOf(10L to 20L, 20L to 10L, 15L to 15L)) {
            val a = device("a$updateAt")
            val b = device("b$updateAt")
            for (d in listOf(a, b)) d.versions.keep(key, answer(1, 2, "D"))
            a.update(updateAt)
            b.choice = b.choice.kept(setOf(MusicPart.CHART), server, keepAt)
            var drive = a.sync(midi)
            drive = b.sync(drive)
            a.sync(drive)
            assertEquals(a.choice, b.choice)
            assertEquals(a.chord(), b.chord())
            if (updateAt != keepAt) assertEquals(if (updateAt > keepAt) "D" else "C", a.chord())
        }
    }

    @Test
    fun `what comes from Drive is checked as the server's answers are`() {
        val a = device("a")
        a.versions.keep(key, answer(1, 2, "D"))
        a.update(10)
        val good = a.sources.last().read(content).single()
        val b = device("b")
        val source = b.sources.last()
        fun named(name: String, data: ByteArray) = com.lumenchord.pianoweave.cloud.SongSidecar.of(good.kind, name, good.version, 1, data)
        assertEquals(SongSidecars.Taken.STALE, source.take(content, named(good.name, "{}".toByteArray())))
        assertEquals(SongSidecars.Taken.STALE, source.take(content, named("$key.1.3", answer(1, 2, "D"))))
        assertEquals(SongSidecars.Taken.STALE, source.take(content, named("0".repeat(64) + ".1.2", answer(1, 2, "D"))))
        assertEquals(SongSidecars.Taken.STALE, source.take(content, named("$key.x", answer(1, 2, "D"))))
        assertEquals(SongSidecars.Taken.STORED, source.take(content, good))
        // The choice itself: damaged is dropped, a newer app's stays in Drive
        val choices = b.sources.first()
        fun choice(text: String) = com.lumenchord.pianoweave.cloud.SongSidecar.of("sheet-choice", "song", "x", 1, text.toByteArray())
        assertEquals(SongSidecars.Taken.STALE, choices.take(content, choice("""{"version":1,"chart":{"shown":"../x","at":1}}""")))
        assertEquals(SongSidecars.Taken.FOREIGN, choices.take(content, choice("""{"version":2}""")))
        assertEquals(MusicChoice.NONE, b.choice)
    }

    @Test
    fun `a choice is written and read as it is, and a clock set back never loses the later one`() {
        val c = MusicChoice.NONE.updated(setOf(MusicPart.CHART), server, 100).kept(setOf(MusicPart.SCORE), Revisions(2, 2), 100).undone(setOf(MusicPart.CHART), 50)
        assertEquals(c, MusicChoice.parse(c.toJson()))
        assertTrue(c[MusicPart.CHART]!!.at > 100)
        assertNotEquals(c.version, MusicChoice.NONE.version)
        assertEquals(c, c.merge(MusicChoice.NONE))
        assertEquals("nothing to undo changes nothing", c, c.undone(setOf(MusicPart.SCORE), 200))
    }

    @Test
    fun `MusicXML has the chords of the version shown`() {
        val xml = javaClass.getResource("/sheet/four-bars.musicxml")!!.readText()
        val score = (SheetScoreParser.parse(json) as SheetParse.Ok).score
        val chart = ChordChartParser.parse(ChordChartParser.extract(json)!!, 4)!!
        assertEquals("the server's own, written again, is the same file", xml, MusicXmlChords.with(xml, score, chart, 0))
        val other = ChordChartParser.parse(ChordChartParser.extract(String(answer(1, 1, "D")))!!, 4)!!
        val changed = MusicXmlChords.with(xml, score, other, 0)!!
        assertNotEquals(xml, changed)
        assertEquals(Regex("<note>.*?</note>").findAll(xml).map { it.value }.toList(), Regex("<note>.*?</note>").findAll(changed).map { it.value }.toList())
        assertTrue(SheetSidecars.isWholeMusicXml(changed.toByteArray()))
        assertNull("another song's", MusicXmlChords.with(xml.replace("<measure number=\"4\"", "<bar number=\"4\""), score, chart, 0))
        val d = device("a")
        d.versions.keep(key, answer(1, 2, "D"))
        assertEquals(key, d.versions.musicXmlKey(key, d.versions.shown(key, d.choice)!!))
        d.update(10)
        assertNotEquals(key, d.versions.musicXmlKey(key, d.versions.shown(key, d.choice)!!))
    }

    @Test
    fun `a request carries the captions as they came`() {
        val body = JsonParser.parseString(String(sheetMusicRequest(midi, SongLyrics("captions", false, "en", listOf(LyricLine(1_500, "Zażółć \"gęślą\"", 2_000), LyricLine(3_000, "x".repeat(300), null)))))).asJsonObject
        assertArrayEquals(midi, Base64.getDecoder().decode(body.get("midi").asString))
        val lines = body.getAsJsonArray("lyrics")
        assertEquals("""[1.5,2.0,"Zażółć \"gęślą\""]""", lines[0].toString())
        assertTrue(lines[1].asJsonArray[1].isJsonNull)
        assertEquals(200, lines[1].asJsonArray[2].asString.length)
    }
}

class SongFileStoreTest {
    @Test
    fun `what a cut-off write left behind is cleared by the next write, never what one may still be writing`() {
        val dir = Files.createTempDirectory("song-files").toFile()
        try {
            val store = SongFileStore(dir)
            val key = "a".repeat(64)
            val old = File(dir, "$key.json.tmp-1").apply { writeText("half"); setLastModified(System.currentTimeMillis() - 3_600_000) }
            val fresh = File(dir, "$key.json.tmp-2").apply { writeText("half") }
            store.write(key, "{}")
            assertFalse(old.exists())
            assertTrue(fresh.exists())
            assertEquals("{}", store.read(key))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun aChoiceTimedInTheFutureCantWinEveryLaterSync() {
        val far = MusicChoice.NONE.updated(setOf(MusicPart.CHART), Revisions(1, 2), Long.MAX_VALUE - 1)
        val read = MusicChoice.parse(far.toJson())!!
        assertTrue(read[MusicPart.CHART]!!.at <= System.currentTimeMillis() + MusicChoice.MAX_AHEAD_MS)
        // A choice made after it, here, wins, and no time wraps around
        val later = read.kept(setOf(MusicPart.CHART), Revisions(1, 3), System.currentTimeMillis())
        assertEquals(later[MusicPart.CHART], read.merge(later)[MusicPart.CHART])
        assertTrue(later[MusicPart.CHART]!!.at > 0)
    }
}
