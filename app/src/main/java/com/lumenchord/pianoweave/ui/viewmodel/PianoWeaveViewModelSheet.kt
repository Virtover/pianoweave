package com.lumenchord.pianoweave.ui.viewmodel

import androidx.annotation.StringRes
import com.lumenchord.pianoweave.plural
import com.lumenchord.pianoweave.str
import android.content.Context
import android.net.ConnectivityManager
import android.util.Log
import com.lumenchord.pianoweave.ui.components.PLACEHOLDER_ARTISTS
import com.lumenchord.pianoweave.api.PianoApiFactory
import com.lumenchord.pianoweave.api.isEnsembleKey
import com.lumenchord.pianoweave.api.ServerErrors
import com.lumenchord.pianoweave.cloud.CloudAccountCache
import com.lumenchord.pianoweave.cloud.SongSidecarSync
import com.lumenchord.pianoweave.cloud.sheetMusicStore
import com.lumenchord.pianoweave.midi.MidiExporter
import com.lumenchord.pianoweave.midi.MidiVariants
import com.lumenchord.pianoweave.midi.StoredMidi
import com.lumenchord.pianoweave.midi.MidiStorage
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.sheet.ChartLookup
import com.lumenchord.pianoweave.sheet.ChartText
import com.lumenchord.pianoweave.sheet.ChordChartLayout
import com.lumenchord.pianoweave.sheet.ChordChartPages
import com.lumenchord.pianoweave.sheet.ChordPosition
import com.lumenchord.pianoweave.sheet.ChordSymbols
import com.lumenchord.pianoweave.sheet.SheetLyrics
import com.lumenchord.pianoweave.sheet.LevelMusic
import com.lumenchord.pianoweave.sheet.LyricLine
import com.lumenchord.pianoweave.sheet.MusicPart
import com.lumenchord.pianoweave.sheet.MusicVersions
import com.lumenchord.pianoweave.sheet.MusicXmlChords
import com.lumenchord.pianoweave.sheet.SongLyrics
import com.lumenchord.pianoweave.sheet.PdfPages
import com.lumenchord.pianoweave.sheet.SheetPages
import kotlinx.coroutines.ensureActive
import com.lumenchord.pianoweave.sheet.PdfHeader
import com.lumenchord.pianoweave.sheet.ChordChart
import com.lumenchord.pianoweave.sheet.ChordChartParser
import com.lumenchord.pianoweave.sheet.ChordCharts
import com.lumenchord.pianoweave.sheet.SheetMusicStore
import com.lumenchord.pianoweave.sheet.SheetParse
import com.lumenchord.pianoweave.sheet.SheetScore
import com.lumenchord.pianoweave.sheet.SheetScoreParser
import com.lumenchord.pianoweave.sheet.SheetSidecars
import com.lumenchord.pianoweave.sheet.MidiTranspose
import com.lumenchord.pianoweave.sheet.transposed
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import retrofit2.HttpException
import java.io.File
import java.io.IOException

/**
 * Sheet music of the song in the piano roll. The server makes it once from the song's MIDI file
 * (`POST /api/sheet-music`); it is then kept on the device ([SheetMusicStore], by the file's hash, so a changed file
 * gets new sheet music) and drawn and exported offline. Nothing here throws: every failure is a [SheetMusicState.Failed]
 * with words for the user, and the falling notes keep working.
 */
sealed interface SheetMusicState {
    data object Loading : SheetMusicState
    /** [version] names the version shown ([LevelMusic.id]). */
    data class Ready(val score: SheetScore, val chart: ChartStatus = ChartStatus.Unchecked, val version: String = "first/first") : SheetMusicState
    data class Failed(val message: String, val canRetry: Boolean) : SheetMusicState
}

/** The chord chart of sheet music shown ([SheetMusicState.Ready]): asked of the server only for the chord view. */
sealed interface ChartStatus {
    data class Found(val chart: ChordChart) : ChartStatus
    /** The server made this score without a chart (lately: [ChordCharts.NO_CHART_RETRY_MS]). */
    data object None : ChartStatus
    /** Kept from before charts existed, and not asked again yet (only the sheet view wanted it). */
    data object Unchecked : ChartStatus
    /** Asked again, and the server couldn't answer now. */
    data class Failed(val message: String, val canRetry: Boolean) : ChartStatus
}

/** The server takes one level's MIDI up to 384 KB (app/sheet_music.py MAX_MIDI_BYTES). */
private const val MAX_MIDI_BYTES = SheetSidecars.MAX_MIDI_BYTES
/** A song's file holds all its levels ([MidiVariants]); larger than this is no song the app made. */
private const val MAX_SONG_FILE_BYTES = 16L * 1024 * 1024
/** An answer larger than this is not sheet music the app would draw. */
private const val MAX_ANSWER_BYTES = 48L * 1024 * 1024
/** Tries of one request the server asked to repeat (429, 503), and the longest wait between them. */
private const val FETCH_TRIES = 4
private const val MAX_RETRY_WAIT_MS = 15_000L

private fun sheetStore(context: Context) = sheetMusicStore(context)

private const val TAG = "SheetMusic"

/** Sheet music was kept on the device: Drive gets it with the song at the next sync (SongSidecarSync). */
private suspend fun PianoWeaveViewModel.keptSheetMusic(context: Context) {
    SongSidecarSync.markChanged(context)
    withContext(Dispatchers.Main) { catchUpCloudBackupImpl(context) }
}

/**
 * Sheet music of [variant] of [song] (the difficulty shown; null or unknown: the song's primary, as a plain file is
 * its own only variant). With [needChart] (the chord view, a chart's export), sheet music kept before charts existed
 * is asked of the server again for its chart, which replaces the kept score; without, its chart is [ChartStatus.Unchecked].
 */
internal suspend fun PianoWeaveViewModel.loadSheetMusicImpl(
    context: Context,
    song: StoredMidi,
    variant: String?,
    needChart: Boolean = false
): SheetMusicState =
    withContext(Dispatchers.IO) {
        try {
            loadSheetMusic(context, song, variant, needChart)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SheetMusicState.Failed(str(R.string.sheet_vm_failed, e.javaClass.simpleName), canRetry = true)
        } catch (e: OutOfMemoryError) {
            SheetMusicState.Failed(str(R.string.sheet_vm_too_large), canRetry = false)
        }
    }

private suspend fun PianoWeaveViewModel.loadSheetMusic(context: Context, song: StoredMidi, variant: String?, needChart: Boolean): SheetMusicState {
    val midi = when (val read = readMidi(song, variant)) {
        is ReadMidi.Ok -> read.bytes
        ReadMidi.TooLong -> return SheetMusicState.Failed(str(R.string.sheet_vm_song_too_long), canRetry = false)
        ReadMidi.Unreadable -> return SheetMusicState.Failed(str(R.string.sheet_vm_midi_unreadable), canRetry = false)
    }
    val key = SheetMusicStore.keyFor(midi)
    val store = sheetStore(context)
    val versions = MusicVersions(store)
    fun shown() = versions.shown(key, musicChoiceOf(context, song))
    var kept = shown()
    // Made on another device: it comes with the song from Drive, and the server isn't asked (nor for a chart Drive has)
    if ((kept == null || needChart && kept.chart == ChartLookup.Missing) && takeSidecarsFromDriveImpl(context, song)) {
        kept = shown() ?: kept
    }
    if (kept != null && (!needChart || kept.chart != ChartLookup.Missing)) return ready(kept.score, kept.chart, kept.id)
    val answer = when (val fetched = fetch(context, midi, song.metadata.title, "json", captionsOf(context, song))) {
        is Fetched.Bytes -> fetched.bytes
        // Sheet music kept, its chart not: the sheet music still shows, the chart's view says why it has none
        is Fetched.Refused -> return kept?.let { SheetMusicState.Ready(it.score, ChartStatus.Failed(fetched.message, fetched.canRetry), it.id) }
            ?: SheetMusicState.Failed(fetched.message, fetched.canRetry)
        is Fetched.Wait -> return kept?.let { SheetMusicState.Ready(it.score, ChartStatus.Failed(fetched.refused.message, fetched.refused.canRetry), it.id) }
            ?: SheetMusicState.Failed(fetched.refused.message, fetched.refused.canRetry)
    }
    return when (val parsed = SheetScoreParser.parse(String(answer, Charsets.UTF_8))) {
        is SheetParse.Ok -> {
            // A full disk loses only the copy: the sheet music is shown anyway. A score kept without its chart is replaced
            if (runCatching { ChordCharts.keep(store, key, answer) }.isSuccess) {
                keptSheetMusic(context)
                shown()?.let { return ready(it.score, it.chart, it.id) }
            }
            val chart = ChordChartParser.extract(String(answer, Charsets.UTF_8))
            ready(parsed.score, if (chart != null) ChartLookup.Found(chart) else ChartLookup.None, "first/first")
        }
        SheetParse.NewerVersion ->
            SheetMusicState.Failed(str(R.string.sheet_vm_needs_newer_app), canRetry = false)
        is SheetParse.Invalid ->
            SheetMusicState.Failed(str(R.string.sheet_vm_incomplete), canRetry = true)
    }
}

private fun ready(score: SheetScore, chart: ChartLookup, version: String) = SheetMusicState.Ready(
    score,
    when (chart) {
        // A chart that doesn't fit its score is as good as none: never drawn
        is ChartLookup.Found -> ChordChartParser.parse(chart.json, score.measures.size)?.let { ChartStatus.Found(it) } ?: ChartStatus.None
        ChartLookup.None -> ChartStatus.None
        ChartLookup.Missing -> ChartStatus.Unchecked
    },
    version
)

private sealed interface ReadMidi {
    class Ok(val bytes: ByteArray) : ReadMidi
    data object TooLong : ReadMidi
    data object Unreadable : ReadMidi
}

/**
 * The MIDI of [variant] of [song], alone: the server reads only a file's first song, so a file holding every level
 * would always be made into the primary's sheet music.
 */
private fun readMidi(song: StoredMidi, variant: String?): ReadMidi = readMidi(song.file, variant)

private fun readMidi(file: File, variant: String?): ReadMidi = try {
    // Checked before reading: never a whole huge file into memory
    if (file.length() !in 1..MAX_SONG_FILE_BYTES) ReadMidi.Unreadable
    else {
        val midi = MidiVariants.extract(file.readBytes(), variant)
        when {
            midi.isEmpty() -> ReadMidi.Unreadable
            midi.size > MAX_MIDI_BYTES -> ReadMidi.TooLong
            else -> ReadMidi.Ok(midi)
        }
    }
} catch (e: IOException) {
    ReadMidi.Unreadable
}

private sealed interface Fetched {
    class Bytes(val bytes: ByteArray) : Fetched
    class Refused(val message: String, val canRetry: Boolean) : Fetched
    /** Asked to wait [millis] and try again; [refused] once the tries are spent. */
    class Wait(val millis: Long, val refused: Refused) : Fetched
}

/**
 * The server's answer, asked again while it says to wait (busy for others, or this user's sheet music already under
 * way: an export of every level while the roll screen asks for one).
 */
private suspend fun PianoWeaveViewModel.fetch(context: Context, midi: ByteArray, title: String, format: String, captions: SongLyrics? = null): Fetched {
    var tries = 0
    while (true) {
        tries++
        when (val fetched = fetchOnce(context, midi, title, format, captions = captions)) {
            // A long wait (this user's limit) is shown, not waited out
            is Fetched.Wait -> if (tries >= FETCH_TRIES || fetched.millis > MAX_RETRY_WAIT_MS) return fetched.refused
                else delay(fetched.millis)
            else -> return fetched
        }
    }
}

/** One request; [background] for sheet music made ahead of need, which the server keeps on a budget of its own. */
private suspend fun PianoWeaveViewModel.fetchOnce(
    context: Context,
    midi: ByteArray,
    title: String,
    format: String,
    background: Boolean = false,
    /** The song's lyrics from its captions (never the user's words: the chart's lines are told by their places in these). */
    captions: SongLyrics? = null
): Fetched {
    val serverUrl = activeServerUrl
    // With its words the chart's sections follow them, as in a job's own; only servers that tell their revisions take them
    val request = captions?.takeIf { sheetRevisions != null && it.lines.isNotEmpty() }?.let { sheetMusicRequest(midi, it).toRequestBody("application/json".toMediaType()) }
        ?: midi.toRequestBody("audio/midi".toMediaType())
    // One line per request, so a log tells sheet music from the server from that from Drive
    Log.i(TAG, "Asking the server for sheet music ($format${if (background) ", ahead of need" else ""})")
    return try {
        val body = executeServerCallImpl(context, serverUrl) { authHeader ->
            PianoApiFactory.getApi(serverUrl).createSheetMusic(
                midi = request,
                format = format,
                title = title.take(200).ifBlank { null },
                background = if (background) true else null,
                authHeader = authHeader
            )
        }
        body.use { Fetched.Bytes(readCapped(it)) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: HttpException) {
        val text = ServerErrors.errorBody(e)
        when (e.code()) {
            404 -> Fetched.Refused(str(R.string.sheet_vm_server_too_old), canRetry = false)
            401, 403 -> Fetched.Refused(str(R.string.sheet_vm_sign_in), canRetry = true)
            413, 422 -> Fetched.Refused(ServerErrors.shownMessage(text) ?: str(R.string.sheet_vm_server_refused), canRetry = false)
            429, 503 -> {
                val refused = Fetched.Refused(ServerErrors.shownMessage(text) ?: str(R.string.sheet_vm_server_busy), canRetry = true)
                val seconds = e.response()?.headers()?.get("Retry-After")?.trim()?.toLongOrNull()
                Fetched.Wait(((seconds ?: 5L) * 1000).coerceIn(1000L, 60L * 60 * 1000), refused)
            }
            else -> Fetched.Refused(str(R.string.sheet_vm_server_error, e.code()), canRetry = true)
        }
    } catch (e: IOException) {
        Fetched.Refused(str(R.string.sheet_vm_first_time_offline), canRetry = true)
    }
}

/** What asking for newer music of a song brought. */
internal sealed interface NewerMusic {
    class Answer(val bytes: ByteArray) : NewerMusic
    /** Busy, unreachable, not signed in: worth another try, after [millis] where the server says. */
    class Later(val millis: Long?) : NewerMusic
    /** Not a song the server makes music of. */
    data object Never : NewerMusic
}

/** The server's music of [variant] of [song] as it makes it now, with the song's captions: one request, not urgent. */
internal suspend fun PianoWeaveViewModel.askForNewerMusic(context: Context, song: StoredMidi, variant: String?): NewerMusic {
    val midi = (readMidi(song, variant) as? ReadMidi.Ok)?.bytes ?: return NewerMusic.Never
    return when (val fetched = fetchOnce(context, midi, song.metadata.title, "json", background = true, captions = captionsOf(context, song))) {
        is Fetched.Bytes -> NewerMusic.Answer(fetched.bytes)
        is Fetched.Refused -> if (fetched.canRetry) NewerMusic.Later(null) else NewerMusic.Never
        is Fetched.Wait -> NewerMusic.Later(fetched.millis)
    }
}

/** The store key of [variant] of [song]; null when its file can't be read or is too long for sheet music. Blocking. */
internal fun levelKeyOf(song: StoredMidi, variant: String?): String? = (readMidi(song, variant) as? ReadMidi.Ok)?.let { SheetMusicStore.keyFor(it.bytes) }

private fun readCapped(body: ResponseBody): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(64 * 1024)
    body.byteStream().use { input ->
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            out.write(buffer, 0, read)
            if (out.size() > MAX_ANSWER_BYTES) throw IOException("Answer too large")
        }
    }
    return out.toByteArray()
}

/** What a sheet music export makes. */
enum class SheetExportFormat(val mimeType: String, val extension: String, val title: String, @StringRes private val hintRes: Int) {
    PDF("application/pdf", "pdf", "PDF", R.string.sheet_vm_hint_pdf),
    MUSICXML("application/vnd.recordare.musicxml+xml", "musicxml", "MusicXML", R.string.sheet_vm_hint_musicxml),
    /** The chord chart, as a printed chord sheet: its words are in string resources (R.string.export_chord_chart*). */
    CHORDS("application/pdf", "pdf", "PDF", 0);

    /** What the format is for, in a few words; empty for the chord chart. */
    val hint: String get() = if (hintRes == 0) "" else str(hintRes)
}

/** A file name for an export of [title]: its letters and digits, never a path. */
fun sheetExportFileName(title: String, format: SheetExportFormat): String {
    val name = title.replace(Regex("[^\\p{L}\\p{N} _\\-]+"), "").trim().take(80).ifBlank { str(R.string.sheet_vm_default_file_name) }
    return "$name.${format.extension}"
}

private sealed interface SheetFile {
    class Ok(val bytes: ByteArray) : SheetFile
    class Problem(val message: String) : SheetFile
}

/** Words for a transposition in a file's title: "up 2 semitones", "down 1 semitone"; empty for none. */
fun transpositionWords(semitones: Int): String = when {
    semitones == 0 -> ""
    semitones > 0 -> plural(R.plurals.transpose_up_semitones, semitones)
    else -> plural(R.plurals.transpose_down_semitones, -semitones)
}

/** What an export of a song's sheet music or chord chart is made with: its own, never the views' settings. */
data class SongExportOptions(
    val semitones: Int = 0,
    /** With the song's lyrics, where it has them (the user's own, else its captions'). */
    val lyrics: Boolean = true,
    val position: ChordPosition = ChordPosition.BESIDE,
    val simple: Boolean = false,
    val foldRepeats: Boolean = false
)

/** A song ready to be put on paper: its score and chart as this device has them, read once. */
internal class SongForExport(
    private val song: StoredMidi,
    private val score: SheetScore,
    private val chart: ChordChart?,
    private val edits: SongChartEdits?,
    private val lyrics: List<LyricLine>,
    private val level: String?
) {
    val hasLyrics: Boolean get() = lyrics.isNotEmpty()
    /** The lyrics on the sheet music's notes. */
    val sheetLyrics: SheetLyrics? by lazy { if (hasLyrics) SheetLyrics.of(score, lyrics) else null }
    /** Whether [format] writes the lyrics without having matched them all to its notes. */
    fun isApproximate(format: SheetExportFormat): Boolean = format == SheetExportFormat.PDF && sheetLyrics?.isMatched == false
    val isMetered: Boolean get() = chart?.metered == true
    /** Whether a section comes back, or is played more than once. */
    val hasRepeats: Boolean by lazy { chart?.let { shown(it, false).hasRepeats } == true }

    /** The chart as the chord view shows it: with the user's sections and chords. */
    private fun shown(chart: ChordChart, withLyrics: Boolean) =
        ChordChartLayout.shown(score, chart, edits?.layout, edits?.chords, if (withLyrics) lyrics else emptyList()).first

    /** The song's key moved [semitones]. */
    fun key(context: Context, semitones: Int): String =
        if (chart != null) ChartText.songKey(context, chart, semitones) else ChartText.scoreKey(context, score, semitones)

    /** That key as its chord is written: "C", "F♯m". */
    fun shortKey(semitones: Int): String =
        (chart?.let { ChordSymbols.key(it.key, semitones) } ?: ChartText.scoreKey(score, semitones)).let { it.tonic + if (it.isMinor) "m" else "" }

    /** Its pages: the PDF's, and its preview's. Off the main thread. */
    fun pages(context: Context, format: SheetExportFormat, options: SongExportOptions): PdfPages {
        val semitones = options.semitones
        // Key, tempo and the rest under the title, where a player looks for them
        val header = PdfHeader(
            title = song.metadata.title,
            artist = song.metadata.author.takeIf { it.isNotBlank() && it !in PLACEHOLDER_ARTISTS },
            facts = if (format == SheetExportFormat.CHORDS && chart != null) ChartText.chartFacts(context, score, chart, semitones)
                else ChartText.facts(context, score, chart, semitones, level),
            link = ChartText.sourceLink(song.videoUrl),
            madeBy = ChartText.madeBy(context)
        )
        return if (format == SheetExportFormat.CHORDS) ChordChartPages(context, shown(chart!!, options.lyrics), options.simple, options.foldRepeats, options.position, semitones, header)
            else SheetPages(context, score.transposed(semitones), header, sheetLyrics.takeIf { options.lyrics && format == SheetExportFormat.PDF })
    }
}

internal sealed interface SongToExport {
    class Ready(val song: SongForExport) : SongToExport
    class Problem(val message: String) : SongToExport
}

/** [variant] of [song] (null: its primary level) read for an export as [format]; its [level]'s name goes on the pages. */
internal suspend fun PianoWeaveViewModel.songToExportImpl(context: Context, song: StoredMidi, variant: String?, format: SheetExportFormat, level: String?): SongToExport =
    withContext(Dispatchers.IO) {
        try {
            val loaded = when (val loaded = loadSheetMusicImpl(context, song, variant, needChart = format != SheetExportFormat.MUSICXML)) {
                is SheetMusicState.Ready -> loaded
                is SheetMusicState.Failed -> return@withContext SongToExport.Problem(loaded.message)
                SheetMusicState.Loading -> return@withContext SongToExport.Problem(str(R.string.sheet_vm_not_ready))
            }
            val chart = (loaded.chart as? ChartStatus.Found)?.chart
            if (format == SheetExportFormat.CHORDS && chart == null) return@withContext SongToExport.Problem(
                (loaded.chart as? ChartStatus.Failed)?.message ?: context.getString(R.string.chords_none))
            SongToExport.Ready(SongForExport(song, loaded.score, chart, if (chart != null) chartEditsOf(context, song) else null, songLyricsOf(context, song), level))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SongToExport.Problem(str(R.string.sheet_vm_prepare_failed, e.javaClass.simpleName))
        } catch (e: OutOfMemoryError) {
            SongToExport.Problem(str(R.string.sheet_vm_too_large_export))
        }
    }

/** The levels an export of [song]'s sheet music makes a file of, in order, each with the name its pages give it. */
internal fun exportLevels(song: StoredMidi): List<Pair<String?, String?>> {
    val variants = MidiVariants.ordered(MidiVariants.read(song.file).keys)
    if (variants.isEmpty()) return listOf(null to null)
    return variants.map { v -> v to v.takeIf { variants.size > 1 }?.let { MidiVariants.label(it, song.videoUrl.isEnsembleKey) } }
}

/**
 * The file of [variant] of [song]'s sheet music as [format], as [options] say: PDF drawn on the device from the score
 * (moved on the device), MusicXML from the device's copy or, the first time, from the server (of the MIDI file moved
 * first, so it is kept by that file's hash as any other).
 */
private suspend fun PianoWeaveViewModel.sheetFile(
    context: Context,
    song: StoredMidi,
    variant: String?,
    format: SheetExportFormat,
    level: String?,
    options: SongExportOptions
): SheetFile = withContext(Dispatchers.IO) {
    try {
        if (format != SheetExportFormat.MUSICXML) return@withContext when (val read = songToExportImpl(context, song, variant, format, level)) {
            is SongToExport.Problem -> SheetFile.Problem(read.message)
            is SongToExport.Ready -> SheetFile.Ok(read.song.pages(context, format, options).write { ensureActive() })
        }
        when (val loaded = loadSheetMusicImpl(context, song, variant)) {
            is SheetMusicState.Ready -> Unit
            is SheetMusicState.Failed -> return@withContext SheetFile.Problem(loaded.message)
            SheetMusicState.Loading -> return@withContext SheetFile.Problem(str(R.string.sheet_vm_not_ready))
        }
        val semitones = options.semitones
        val original = (readMidi(song, variant) as? ReadMidi.Ok)?.bytes
            ?: return@withContext SheetFile.Problem(str(R.string.sheet_vm_midi_unreadable))
        val midi = MidiTranspose.transpose(original, semitones)
            ?: return@withContext SheetFile.Problem(str(R.string.sheet_vm_midi_untransposable))
        val store = sheetStore(context)
        val versions = MusicVersions(store)
        val level = SheetMusicStore.keyFor(original)
        val shown = versions.shown(level, musicChoiceOf(context, song)) ?: return@withContext SheetFile.Problem(str(R.string.sheet_vm_not_ready))
        // The file of the version shown: another version's is another file
        val key = versions.musicXmlKey(SheetMusicStore.keyFor(midi), shown)
        store.read(key, SheetMusicStore.Kind.MUSICXML)?.let { return@withContext SheetFile.Ok(it) }
        if (semitones == 0 && takeSidecarsFromDriveImpl(context, song)) {
            store.read(key, SheetMusicStore.Kind.MUSICXML)?.let { return@withContext SheetFile.Ok(it) }
        }
        val title = if (semitones == 0) song.metadata.title else "${song.metadata.title} (${transpositionWords(semitones)})"
        // The server writes only its newest: not of sheet music the user keeps as it was
        val newest = sheetRevisions
        if (newest != null && newest.score > shown.revisions.score && MusicPart.SCORE in musicUpdatesImpl(context, song, variant).available)
            return@withContext SheetFile.Problem(context.getString(R.string.music_xml_newer))
        when (val answer = fetch(context, midi, title, "musicxml", captionsOf(context, song))) {
            is Fetched.Bytes -> {
                // Its chord symbols are the newest chart's: the chart shown has its own
                val chart = (shown.chart as? ChartLookup.Found)?.takeIf { newest != null && newest.chart > shown.revisions.chart }
                    ?.let { ChordChartParser.parse(it.json, shown.score.measures.size) }
                val own = chart?.let { MusicXmlChords.with(String(answer.bytes, Charsets.UTF_8), shown.score, it, semitones) }
                val fetched = Fetched.Bytes(own?.toByteArray(Charsets.UTF_8) ?: answer.bytes)
                // In the song's key it goes to Drive with the song; a transposed one stays here
                val kept = runCatching { store.write(key, SheetMusicStore.Kind.MUSICXML, fetched.bytes) }.isSuccess
                if (kept && semitones == 0) keptSheetMusic(context)
                SheetFile.Ok(fetched.bytes)
            }
            is Fetched.Refused -> SheetFile.Problem(answer.message)
            is Fetched.Wait -> SheetFile.Problem(answer.refused.message)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        SheetFile.Problem(str(R.string.sheet_vm_prepare_failed, e.javaClass.simpleName))
    } catch (e: OutOfMemoryError) {
        SheetFile.Problem(str(R.string.sheet_vm_too_large_export))
    }
}

/** [song]'s title in a file's name: short enough that the level and key after it fit too (a name holds 255 bytes). */
private fun fileTitle(song: StoredMidi): String = shortFileTitle(song.metadata.title)

internal fun shortFileTitle(title: String, most: Int = 150): String {
    if (title.toByteArray().size <= most) return title
    var end = 0
    var bytes = 0
    while (end < title.length) {
        val next = title.offsetByCodePoints(end, 1)
        bytes += title.substring(end, next).toByteArray().size
        if (bytes > most) break
        end = next
    }
    return title.substring(0, end).trimEnd()
}

/** The level of [song] the piano roll shows (the one chosen there, else the usual), whose chart its chord PDF is; null: it has only one. Reads its file. */
internal fun shownLevel(context: Context, song: StoredMidi): String? =
    MidiVariants.choose(MidiStorage.readSelectedVariant(context, song), MidiVariants.read(song.file).keys.toList(), song.videoUrl.isEnsembleKey)

/** The chord chart of [song] at the level shown, as [options] say, as a PDF in Downloads ("Song - chords.pdf"). */
private fun PianoWeaveViewModel.exportChordChartToDownloadsImpl(context: Context, song: StoredMidi, options: SongExportOptions) {
    val moved = transpositionWords(options.semitones)
    val name = context.getString(R.string.export_chord_chart_file, fileTitle(song))
    launchExport(context, "${song.file.absolutePath}#chords${options.hashCode()}", song.metadata.title) {
        when (val file = sheetFile(context, song, withContext(Dispatchers.IO) { shownLevel(context, song) }, SheetExportFormat.CHORDS, null, options)) {
            is SheetFile.Ok -> MidiExporter.exportToDownloads(context, if (moved.isEmpty()) name else "$name ($moved)", "pdf",
                SheetExportFormat.CHORDS.mimeType) { file.bytes.inputStream() }
            is SheetFile.Problem -> Result.failure(IOException(file.message))
        }
    }
}

/**
 * The library's export of a song with difficulty levels: the sheet music of every level, one file each in Downloads
 * ("Song - easy.pdf"), as its MIDI export writes one per level. A level that can't be made is left out and named.
 */
internal fun PianoWeaveViewModel.exportSongSheetMusicToDownloadsImpl(
    context: Context,
    song: StoredMidi,
    format: SheetExportFormat,
    options: SongExportOptions
) {
    if (format == SheetExportFormat.CHORDS) return exportChordChartToDownloadsImpl(context, song, options)
    val moved = transpositionWords(options.semitones)
    launchExport(context, "${song.file.absolutePath}#sheet${options.semitones}${options.lyrics}.${format.extension}", song.metadata.title) {
        val isEnsemble = song.videoUrl.isEnsembleKey
        val levels = withContext(Dispatchers.IO) { exportLevels(song) }
        val saved = mutableListOf<String>()
        val failed = mutableListOf<String>()
        for ((variant, levelName) in levels) {
            val level = if (variant == null) fileTitle(song) else MidiVariants.exportTitle(fileTitle(song), variant, isEnsemble)
            // "Song - easy (up 2 semitones)": never mistaken for the song's own key
            val title = if (moved.isEmpty()) level else "$level ($moved)"
            when (val file = sheetFile(context, song, variant, format, levelName, options)) {
                is SheetFile.Ok -> MidiExporter.exportToDownloads(context, title, format.extension, format.mimeType) { file.bytes.inputStream() }
                    .onSuccess { saved += it }
                    .onFailure { failed += variant?.let { v -> MidiVariants.label(v, isEnsemble) } ?: title }
                is SheetFile.Problem -> {
                    // One song: its own words; a level among several: its name, so the rest still arrive
                    if (variant == null) return@launchExport Result.failure(IOException(file.message))
                    failed += MidiVariants.label(variant, isEnsemble)
                }
            }
        }
        when {
            saved.isEmpty() -> Result.failure(IOException(str(R.string.sheet_vm_export_none_made)))
            failed.isNotEmpty() -> Result.success(plural(R.plurals.sheet_vm_export_partial, saved.size, failed.joinToString()))
            saved.size == 1 -> Result.success(saved.single())
            else -> Result.success(plural(R.plurals.export_files_saved, saved.size, saved.first(), saved.last()))
        }
    }
}

/**
 * The sheet music of every level of a song just downloaded from job [jobId] ([songFile]), from the job itself
 * ([fetch], `GET /transcriptions/{id}/sheet-music`): outside the user's sheet music limits, so a new song never waits
 * behind a library being filled. Each level is kept by its MIDI's hash, as any other ([SheetMusicStore]); one already
 * kept is skipped. Best effort and never throws: a server from before it, a busy one, or no connection leave the
 * rest to the library's background making ([prefetchSheetMusicImpl]). Returns how many were kept.
 */
internal suspend fun fetchJobSheetMusic(
    context: Context,
    songFile: File,
    fetch: suspend (variant: String?) -> ResponseBody
): Int = withContext(Dispatchers.IO) {
    val store = sheetStore(context)
    val variants: List<String?> = MidiVariants.ordered(MidiVariants.read(songFile).keys).ifEmpty { listOf(null) }
    var kept = 0
    for (variant in variants) {
        val midi = (readMidi(songFile, variant) as? ReadMidi.Ok)?.bytes ?: continue
        val key = SheetMusicStore.keyFor(midi)
        if (store.contains(key, SheetMusicStore.Kind.SCORE)) continue
        try {
            val bytes = fetch(variant).use { readCapped(it) }
            // Kept only if this app can draw it
            if (SheetScoreParser.parse(String(bytes, Charsets.UTF_8)) is SheetParse.Ok) {
                ChordCharts.keep(store, key, bytes)
                kept++
                SongSidecarSync.markChanged(context)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            // A level the server can't make (too long) is skipped; anything else ends it here
            if (e.code() != 422) break
        } catch (e: Exception) {
            break
        }
    }
    kept
}

/** Pause between sheet music made ahead of need: it is never in a hurry, and the server's budget for it is small. */
private const val PREFETCH_PAUSE_MS = 3_000L

/**
 * Makes the sheet music of every level of every song in the library that has none on this device yet, or none with
 * a chord chart (kept before charts existed: asked again, once), ahead of need, so opening the sheet or chord view or
 * exporting needs no server. One request at a time, marked background so the server keeps
 * it on a budget of its own, waiting as long as the server asks. Only on an unmetered network (each level is about
 * 100 KB both ways), never past three quarters of the store ([SheetMusicStore.hasRoomToPrefetch]), and it stops
 * until the next start, a server change or a library change when the server can't (old server, not signed in,
 * offline). Called on every library and server-info refresh; a call while it runs makes it look again at the end.
 */
internal fun PianoWeaveViewModel.prefetchSheetMusicImpl(context: Context) {
    if (!supportsSheetMusic) return
    // Drive first: one listing per run, whose end calls this again ([hasSyncedLibraryThisRun])
    if (isCloudSyncEnabled && isGoogleSignedIn && !hasSyncedLibraryThisRun) {
        refreshCloudSyncImpl(context, showModalProgress = false)
        return
    }
    if (sheetPrefetchJob?.isActive == true) {
        sheetPrefetchAgain = true
        return
    }
    val appContext = context.applicationContext
    sheetPrefetchJob = viewModelScope.launch(Dispatchers.IO) {
        do {
            sheetPrefetchAgain = false
            if (!prefetchPass(appContext)) break
        } while (sheetPrefetchAgain)
    }
}

/** One pass over the library; false when the server can't make sheet music now (then it stops until called again). */
private suspend fun PianoWeaveViewModel.prefetchPass(context: Context): Boolean {
    val store = sheetStore(context)
    // Songs whose Drive copy brings sheet music this device hasn't taken yet wait for the sync, not the server
    val cloudById = if (isCloudSyncEnabled) cloudSongs.ifEmpty { CloudAccountCache.loadCloudSongs(context) }.associateBy { it.id } else emptyMap()
    var kept = false
    // Newest songs first: the likeliest to be opened
    for (song in songs.sortedByDescending { it.file.lastModified() }) {
        val done = "${song.file.absolutePath}:${song.file.lastModified()}"
        if (done in sheetPrefetchDone) continue
        if (cloudById[song.cloudFileId]?.let { SongSidecarSync.hasUntaken(context, it) } == true) continue
        val variants: List<String?> = MidiVariants.ordered(MidiVariants.read(song.file).keys).ifEmpty { listOf(null) }
        for (variant in variants) {
            val midi = (readMidi(song, variant) as? ReadMidi.Ok)?.bytes ?: continue
            val key = SheetMusicStore.keyFor(midi)
            // Kept already, with its chart (or the server's word that it has none): nothing to ask
            if (store.contains(key, SheetMusicStore.Kind.SCORE) &&
                (!ChordCharts.mayBeMissing(store, key) || ChordCharts.lookup(store, key) != ChartLookup.Missing)
            ) continue
            if (!isUnmetered(context) || !store.hasRoomToPrefetch()) {
                if (kept) keptSheetMusic(context)
                return false
            }
            while (true) {
                when (val fetched = fetchOnce(context, midi, song.metadata.title, "json", background = true, captions = captionsOf(context, song))) {
                    is Fetched.Bytes -> {
                        // Kept only if this app can draw it; a newer version's sheet music is made again by a newer app
                        if (SheetScoreParser.parse(String(fetched.bytes, Charsets.UTF_8)) is SheetParse.Ok) {
                            if (runCatching { ChordCharts.keep(store, key, fetched.bytes) }.isSuccess) {
                                kept = true
                                SongSidecarSync.markChanged(context)
                            }
                        }
                        break
                    }
                    // A file the server refuses (too long, not music) stays without, as it would when opened
                    is Fetched.Refused -> if (fetched.canRetry) {
                        if (kept) keptSheetMusic(context)
                        return false
                    } else break
                    is Fetched.Wait -> delay(fetched.millis)
                }
            }
            delay(PREFETCH_PAUSE_MS)
        }
        sheetPrefetchDone += done
    }
    if (kept) keptSheetMusic(context)
    return true
}

private fun isUnmetered(context: Context): Boolean {
    val connectivity = context.getSystemService(ConnectivityManager::class.java) ?: return false
    return connectivity.activeNetwork != null && !connectivity.isActiveNetworkMetered
}
