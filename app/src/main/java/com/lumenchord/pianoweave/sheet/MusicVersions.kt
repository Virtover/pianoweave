package com.lumenchord.pianoweave.sheet

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.lumenchord.pianoweave.cloud.SidecarSource
import com.lumenchord.pianoweave.cloud.SongContent
import com.lumenchord.pianoweave.cloud.SongSidecar
import com.lumenchord.pianoweave.cloud.SongSidecars

/** One level's music as it is shown: its [score] and chart ([chart], the chart's JSON as [ChartLookup]), and the revision of each. */
class LevelMusic(val score: SheetScore, val chart: ChartLookup, val revisions: Revisions, /** Names what is shown: the same id, the same music. */ val id: String)

/**
 * What there is to choose for a level: the parts whose newer version ([to]) would look different ([available]), those
 * of them not answered yet ([offered]), and those an update can be taken back of ([undoable]).
 */
data class MusicUpdates(val to: Revisions?, val available: Set<MusicPart> = emptySet(), val offered: Set<MusicPart> = emptySet(), val undoable: Set<MusicPart> = emptySet()) {
    companion object { val NONE = MusicUpdates(null) }
}

/**
 * The versions of a level's sheet music and chart. The first one kept stays as it is ([SheetMusicStore.Kind.SCORE],
 * [SheetMusicStore.Kind.CHART], MusicXML under the level's own key), in the store and in Drive, whatever is made later:
 * it is what an undo gives back, and all that older app versions know. A newer answer of the server is kept whole,
 * beside it, as one entry under a key of its own ([answerKey]); the song's [MusicChoice] alone decides which is shown.
 * So a crash at any moment leaves one whole version or another, never a mix.
 */
class MusicVersions(private val store: SheetMusicStore) {

    private class Answer(val json: String, val score: SheetScore, val revisions: Revisions) {
        val chart: ChartLookup by lazy { ChordChartParser.extract(json)?.let { ChartLookup.Found(it) } ?: ChartLookup.None }
    }

    /** The first version kept of level [key]; null when there is none that this app can draw. */
    private fun first(key: String): LevelMusic? {
        val json = store.read(key, SheetMusicStore.Kind.SCORE)?.toString(Charsets.UTF_8) ?: return null
        val score = (SheetScoreParser.parse(json) as? SheetParse.Ok)?.score
        if (score == null) {
            // Kept by an older app, or damaged in a way the checksum couldn't see: made again
            store.delete(key)
            return null
        }
        val chart = ChordCharts.lookup(store, key, json)
        return LevelMusic(score, chart, Revisions(revisionsOf(json).score, (chart as? ChartLookup.Found)?.let { ChordChartParser.revisionOf(it.json) } ?: 1), "first")
    }

    private fun answer(key: String, revisions: Revisions): Answer? {
        val json = store.read(answerKey(key, revisions), SheetMusicStore.Kind.SCORE)?.toString(Charsets.UTF_8) ?: return null
        return parse(json)?.takeIf { it.revisions == revisions }
    }

    private fun parse(json: String): Answer? = (SheetScoreParser.parse(json) as? SheetParse.Ok)?.let { Answer(json, it.score, revisionsOf(json)) }

    /**
     * Level [key] as [choice] has it shown; null when none of it is kept. Where the version chosen isn't on this device
     * (yet), or a chart has other bars than the sheet music shown, what is whole and fits is shown instead.
     */
    fun shown(key: String, choice: MusicChoice): LevelMusic? {
        val first = first(key)
        val scoreOf = choice[MusicPart.SCORE]?.shown?.takeIf { first == null || it.score > first.revisions.score }?.let { answer(key, it) }
        val chartOf = choice[MusicPart.CHART]?.shown?.takeIf { first == null || it.chart > first.revisions.chart }?.let { if (scoreOf?.revisions == it) scoreOf else answer(key, it) }
        val score = scoreOf?.score ?: first?.score ?: chartOf?.score ?: return null
        fun fits(of: SheetScore) = of === score || of.measures == score.measures
        val scoreId = scoreOf?.revisions?.id ?: "first"
        val scoreRevision = scoreOf?.revisions?.score ?: first?.revisions?.score ?: chartOf!!.revisions.score
        if (chartOf != null && chartOf.chart is ChartLookup.Found && fits(chartOf.score))
            return LevelMusic(score, chartOf.chart, Revisions(scoreRevision, chartOf.revisions.chart), "$scoreId/${chartOf.revisions.id}")
        if (first != null && fits(first.score)) return LevelMusic(score, first.chart, Revisions(scoreRevision, first.revisions.chart), "$scoreId/first")
        return LevelMusic(score, scoreOf?.chart ?: ChartLookup.None, scoreOf?.revisions ?: Revisions.FIRST, "$scoreId/$scoreId")
    }

    /** Whether what [choice] names for level [key] can be shown as chosen. */
    private fun isWhole(key: String, choice: MusicChoice): Boolean {
        val first = first(key)
        fun barsOf(part: MusicPart) = choice[part]?.shown?.let { r -> if (first != null && r.of(part) <= first.revisions.of(part)) first.score.measures else answer(key, r)?.score?.measures } ?: first?.score?.measures
        return barsOf(MusicPart.SCORE) == barsOf(MusicPart.CHART)
    }

    /** [change] made to [parts] of [choice], and to the other part too where the two would no longer have the same bars. */
    fun change(key: String, choice: MusicChoice, parts: Set<MusicPart>, change: (MusicChoice, Set<MusicPart>) -> MusicChoice): MusicChoice =
        change(choice, parts).takeIf { isWhole(key, it) } ?: change(choice, MusicPart.entries.toSet())

    /**
     * Keeps a newer [answer] for level [key] beside what is there. Checked as any answer, and it must say its revisions;
     * one that looks the same in every way as the first version and as what [choice] shows is only remembered as seen
     * (one that looks like the first only is kept: someone shown a later version is offered it). Returns its revisions,
     * or null for one not kept. Throws when the disk is full: then nothing has changed.
     */
    fun keep(key: String, answer: ByteArray, choice: MusicChoice = MusicChoice.NONE): Revisions? {
        val json = String(answer, Charsets.UTF_8)
        val new = parse(json) ?: return null
        if (!json.contains("\"revisions\"")) return null
        val first = first(key)
        val newMusic = LevelMusic(new.score, new.chart, new.revisions, "")
        fun sameAs(music: LevelMusic?) = music != null && music.score.looksLike(new.score) && looks(music, null) == looks(newMusic, null)
        val isSame = sameAs(first) && (choice.versions.isEmpty() || sameAs(shown(key, choice)))
        if (!isSame) store.write(answerKey(key, new.revisions), SheetMusicStore.Kind.SCORE, answer)
        val seen = seen(key)?.first
        if (seen == null || new.revisions.score >= seen.score && new.revisions.chart >= seen.chart)
            store.write(key, SheetMusicStore.Kind.SEEN, "${new.revisions.id} ${if (isSame) "same" else "new"}".toByteArray(Charsets.US_ASCII))
        return new.revisions
    }

    /** The newest answer asked for of level [key], and whether it was worth keeping. */
    private fun seen(key: String): Pair<Revisions, Boolean>? = store.read(key, SheetMusicStore.Kind.SEEN)?.toString(Charsets.US_ASCII)?.split(' ')
        ?.takeIf { it.size == 2 }?.let { (id, kept) -> Revisions.parse(id)?.let { it to (kept == "new") } }

    /** Whether the server, at [server] now, has something for level [key] that this device hasn't seen: then it is asked, once. */
    fun needsAnswer(key: String, choice: MusicChoice, server: Revisions): Boolean {
        val first = first(key) ?: return false
        // Chosen on another device, or lost here: the server still makes the same
        if (choice.versions.any { it == server && (it.score > first.revisions.score || it.chart > first.revisions.chart) && !store.contains(answerKey(key, it), SheetMusicStore.Kind.SCORE) } && seen(key) != (server to false)) return true
        val known = seen(key)?.first ?: first.revisions
        val shown = shown(key, choice)?.revisions ?: first.revisions
        return MusicPart.entries.any { server.of(it) > maxOf(known.of(it), shown.of(it)) }
    }

    /** What there is to choose for level [key], as the user's own [edits] have it look. */
    fun updates(key: String, choice: MusicChoice, layout: SectionLayout?, edits: ChordEdits?): MusicUpdates {
        val undoable = MusicPart.entries.filter { choice[it]?.canUndo == true }.toSet()
        val to = seen(key)?.takeIf { it.second }?.first ?: return MusicUpdates(null, undoable = undoable)
        val new = answer(key, to) ?: return MusicUpdates(null, undoable = undoable)
        val now = shown(key, choice) ?: return MusicUpdates(null, undoable = undoable)
        val available = MusicPart.entries.filter { part ->
            to.of(part) > now.revisions.of(part) && when (part) {
                MusicPart.SCORE -> !now.score.looksLike(new.score)
                MusicPart.CHART -> new.chart is ChartLookup.Found && looks(now, layout to edits) != looks(LevelMusic(new.score, new.chart, to, ""), layout to edits)
            }
        }.toSet()
        return MusicUpdates(to, available, available.filter { to.of(it) > (choice[it]?.declined ?: 0) }.toSet(), undoable)
    }

    /** Keeps what [choice] names from being the next to leave the store when it is full. */
    fun touch(key: String, choice: MusicChoice) {
        store.touch(key)
        for (r in choice.versions) store.touch(answerKey(key, r))
    }

    /** The ids of the answers [choice] names that are here, for the sync. */
    internal fun held(key: String, choice: MusicChoice): List<Revisions> = choice.versions.filter { store.contains(answerKey(key, it), SheetMusicStore.Kind.SCORE) }.sortedBy { it.id }

    internal fun read(key: String, revisions: Revisions): ByteArray? = store.read(answerKey(key, revisions), SheetMusicStore.Kind.SCORE)

    /** Keeps an answer from Drive, after the checks one from the server gets; false for one that isn't [revisions] of sheet music. */
    internal fun take(key: String, revisions: Revisions, data: ByteArray): Boolean {
        if (parse(String(data, Charsets.UTF_8))?.revisions != revisions) return false
        store.write(answerKey(key, revisions), SheetMusicStore.Kind.SCORE, data)
        return true
    }

    /** The store key of the MusicXML of level [key] as [shown]: the first version's is the level's own. */
    fun musicXmlKey(key: String, shown: LevelMusic): String = if (shown.id.removePrefix("first") == "/first") key else SheetMusicStore.keyFor("musicxml ${shown.id}\n$key".toByteArray(Charsets.US_ASCII))

    companion object {
        /** The store key of the server's answer of [revisions] for level [key]. */
        fun answerKey(key: String, revisions: Revisions): String = SheetMusicStore.keyFor("answer ${revisions.id}\n$key".toByteArray(Charsets.US_ASCII))

        /** An answer's `revisions`; [Revisions.FIRST] where it says none. */
        fun revisionsOf(json: String): Revisions = runCatching { Revisions.read(JsonParser.parseString(json).asJsonObject.get("revisions")) }.getOrNull() ?: Revisions.FIRST

        private fun SheetScore.looksLike(other: SheetScore) =
            fifths == other.fifths && isMinor == other.isMinor && divisions == other.divisions && measures == other.measures && events == other.events

        /** Everything of the chart a reader sees, with the user's own sections and chords ([edits]) on it. */
        private fun looks(music: LevelMusic, edits: Pair<SectionLayout?, ChordEdits?>?): List<Any?>? {
            val json = (music.chart as? ChartLookup.Found)?.json ?: return null
            val chart = ChordChartParser.parse(json, music.score.measures.size) ?: return null
            val shown = ChordChartLayout.shown(music.score, chart, edits?.first, edits?.second).first
            fun name(chord: Int?) = chord?.let { c -> shown.chart.chords.getOrNull(c) }
            return listOf(chart.metered, chart.key, chart.relative, chart.tempo?.let { if (it.steady) listOf(it.bpm) else listOf(it.bpm, it.min, it.max) }, chart.meter, shown.sections.map { it.copy(group = 0) },
                shown.bars.map { b -> listOf(b.cells.map { if (it < 0) it else name(it) }, b.starts.toList(), b.changed.toList()) },
                if (chart.metered) null else shown.chart.changes.map { listOf(it.ms, name(it.chord)) }, if (chart.metered) null else shown.chart.lines)
        }
    }
}

/**
 * The newer answers a song's [MusicChoice] names, as song sidecars: so the other device shows exactly what was chosen,
 * also once the server has moved on. A kind of its own, which older app versions leave in Drive as they find it, with
 * the first version under its own kinds untouched.
 */
class MusicVersionSidecars(private val store: SheetMusicStore, private val sheets: SheetSidecars, private val choices: UserSidecars<MusicChoice>) : SidecarSource {
    private val versions = MusicVersions(store)

    private fun choiceOf(song: SongContent) = choices.read(SongFileStore.keyOf(song))

    override fun owns(kind: String) = kind == KIND

    override fun ids(song: SongContent): List<String> {
        val choice = choiceOf(song)?.takeIf { it.versions.isNotEmpty() } ?: return emptyList()
        return sheets.levelKeys(song).flatMap { key -> versions.held(key, choice).map { "$KIND/$key.${it.id}/$VERSION" } }
    }

    override fun read(song: SongContent): List<SongSidecar> {
        val choice = choiceOf(song)?.takeIf { it.versions.isNotEmpty() } ?: return emptyList()
        return sheets.levelKeys(song).flatMap { key ->
            versions.held(key, choice).mapNotNull { r -> versions.read(key, r)?.let { SongSidecar.of(KIND, "$key.${r.id}", VERSION, choice.updatedAt, it) } }
        }
    }

    override fun take(song: SongContent, sidecar: SongSidecar): SongSidecars.Taken {
        if (sidecar.kind != KIND || sidecar.version != VERSION) return SongSidecars.Taken.FOREIGN
        val key = sidecar.name.substringBefore('.')
        val revisions = Revisions.parse(sidecar.name.substringAfter('.', ""))
        if (revisions == null || key !in sheets.levelKeys(song)) return SongSidecars.Taken.STALE
        if (versions.read(key, revisions) != null) return SongSidecars.Taken.HELD
        val data = sidecar.unpack()?.takeIf { it.size <= SheetMusicStore.MAX_ENTRY_BYTES } ?: return SongSidecars.Taken.STALE
        return try {
            if (versions.take(key, revisions, data)) SongSidecars.Taken.STORED else SongSidecars.Taken.STALE
        } catch (e: Exception) {
            // A full disk: not here, but still good in Drive
            SongSidecars.Taken.FOREIGN
        }
    }

    private companion object {
        const val KIND = "sheet-answer"
        val VERSION = SheetMusicStore.ENGRAVING.toString()
    }
}
