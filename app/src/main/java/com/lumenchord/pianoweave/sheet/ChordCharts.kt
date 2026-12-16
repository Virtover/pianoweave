package com.lumenchord.pianoweave.sheet

/** What the device knows of a level's chord chart ([ChordCharts.lookup]). */
sealed interface ChartLookup {
    /** Kept here: the chart's JSON. */
    data class Found(val json: String) : ChartLookup
    /** The server made this level's score without a chart lately: not asked again until [ChordCharts.NO_CHART_RETRY_MS]. */
    data object None : ChartLookup
    /** Not known: sheet music kept before charts existed, or none kept at all. One request gives both. */
    data object Missing : ChartLookup
}

/**
 * Chord charts in the [SheetMusicStore]. The chart comes inside the score's JSON, and is kept beside it on its own
 * as well ([SheetMusicStore.Kind.CHART]), so whether a level has one is a file check: a sync and the prefetch ask
 * that of every level. Sheet music kept before charts existed has none: it is asked of the server again (the chord
 * view, or the prefetch on its background budget), and the answer replaces the score. A score the server answers
 * without a chart (a file too long for one, an older server) is remembered by time, so it isn't asked again at
 * every open.
 */
object ChordCharts {
    /** How long an answer without a chart stands before the server is asked again (it may have been updated). */
    const val NO_CHART_RETRY_MS = 14L * 24 * 60 * 60 * 1000

    /**
     * The chart of level [key], from its own entry, else from the kept score ([scoreJson], when the caller read it
     * already; read here otherwise): a score kept with its chart inside (Drive, or an app before this one) gives it
     * at once, and it is kept on its own from then on.
     */
    fun lookup(store: SheetMusicStore, key: String, scoreJson: String? = null, now: Long = System.currentTimeMillis()): ChartLookup {
        store.read(key, SheetMusicStore.Kind.CHART)?.let { return ChartLookup.Found(String(it, Charsets.UTF_8)) }
        val score = scoreJson ?: store.read(key, SheetMusicStore.Kind.SCORE)?.toString(Charsets.UTF_8)
        if (score != null) ChordChartParser.extract(score)?.let { chart ->
            runCatching { store.write(key, SheetMusicStore.Kind.CHART, chart.toByteArray(Charsets.UTF_8)) }
            return ChartLookup.Found(chart)
        }
        return if (isNoneFresh(store, key, now)) ChartLookup.None else ChartLookup.Missing
    }

    /**
     * Whether level [key] may still need a request for its chart: no chart entry and no recent answer without one.
     * Cheap (no contents but the small marker): the prefetch asks it of every level, then [lookup] decides.
     */
    fun mayBeMissing(store: SheetMusicStore, key: String, now: Long = System.currentTimeMillis()): Boolean =
        !store.contains(key, SheetMusicStore.Kind.CHART) && !isNoneFresh(store, key, now)

    /**
     * Keeps a server's [answer] (a score that parsed) for level [key]: the score, replacing any kept (atomically, as
     * every store write), and its chart on its own, or the time it came without one. Throws as [SheetMusicStore.write].
     */
    fun keep(store: SheetMusicStore, key: String, answer: ByteArray, now: Long = System.currentTimeMillis()) {
        val json = String(answer, Charsets.UTF_8)
        val chart = ChordChartParser.extract(json)
        // Sheet music kept from before charts stays as it is shown: of a newer answer only the chart is taken, if it has the same bars
        val old = store.read(key, SheetMusicStore.Kind.SCORE)?.toString(Charsets.UTF_8)
        val isNewer = old != null && MusicVersions.revisionsOf(json).score > MusicVersions.revisionsOf(old).score
        fun bars(of: String) = (SheetScoreParser.parse(of) as? SheetParse.Ok)?.score?.measures
        if (!isNewer || chart == null || bars(old!!) != bars(json)) store.write(key, SheetMusicStore.Kind.SCORE, answer)
        if (chart != null) store.write(key, SheetMusicStore.Kind.CHART, chart.toByteArray(Charsets.UTF_8))
        else store.write(key, SheetMusicStore.Kind.NO_CHART, now.toString().toByteArray(Charsets.US_ASCII))
    }

    private fun isNoneFresh(store: SheetMusicStore, key: String, now: Long): Boolean {
        if (!store.contains(key, SheetMusicStore.Kind.NO_CHART)) return false
        val at = store.read(key, SheetMusicStore.Kind.NO_CHART)?.toString(Charsets.US_ASCII)?.trim()?.toLongOrNull() ?: return false
        return now - at in 0 until NO_CHART_RETRY_MS
    }
}
