package com.lumenchord.pianoweave.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.lumenchord.pianoweave.api.PianoApiFactory
import com.lumenchord.pianoweave.api.ServerErrors
import com.lumenchord.pianoweave.midi.StoredMidi
import com.lumenchord.pianoweave.sheet.SheetMusicStore
import com.lumenchord.pianoweave.sheet.SheetParse
import com.lumenchord.pianoweave.sheet.SheetPdf
import com.lumenchord.pianoweave.sheet.SheetScore
import com.lumenchord.pianoweave.sheet.SheetScoreParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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
    data class Ready(val score: SheetScore) : SheetMusicState
    data class Failed(val message: String, val canRetry: Boolean) : SheetMusicState
}

/** The server takes MIDI files up to 1 MB (app/sheet_music.py MAX_MIDI_BYTES). */
private const val MAX_MIDI_BYTES = 1024 * 1024
/** An answer larger than this is not sheet music the app would draw. */
private const val MAX_ANSWER_BYTES = 48L * 1024 * 1024

private fun sheetStore(context: Context) =
    // Not backed up: it is only a copy the server makes again
    SheetMusicStore(File(context.noBackupFilesDir, "sheet_music"))

internal suspend fun PianoWeaveViewModel.loadSheetMusicImpl(context: Context, song: StoredMidi): SheetMusicState =
    withContext(Dispatchers.IO) {
        try {
            loadSheetMusic(context, song)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SheetMusicState.Failed("Sheet music couldn't be made: ${e.javaClass.simpleName}", canRetry = true)
        } catch (e: OutOfMemoryError) {
            SheetMusicState.Failed("This song's sheet music is too large for this device.", canRetry = false)
        }
    }

private suspend fun PianoWeaveViewModel.loadSheetMusic(context: Context, song: StoredMidi): SheetMusicState {
    if (song.file.length() > MAX_MIDI_BYTES) {
        return SheetMusicState.Failed("This song is too long to make sheet music of.", canRetry = false)
    }
    val midi = readMidi(song) ?: return SheetMusicState.Failed("This song's MIDI file can't be read.", canRetry = false)
    val key = SheetMusicStore.keyFor(midi)
    val store = sheetStore(context)
    store.read(key, SheetMusicStore.Kind.SCORE)?.let { cached ->
        val parsed = SheetScoreParser.parse(String(cached, Charsets.UTF_8))
        if (parsed is SheetParse.Ok) return SheetMusicState.Ready(parsed.score)
        // Kept by an older app, or damaged in a way the checksum couldn't see: made again
        store.delete(key)
    }
    val answer = when (val fetched = fetch(context, midi, song.metadata.title, "json")) {
        is Fetched.Bytes -> fetched.bytes
        is Fetched.Refused -> return SheetMusicState.Failed(fetched.message, fetched.canRetry)
    }
    return when (val parsed = SheetScoreParser.parse(String(answer, Charsets.UTF_8))) {
        is SheetParse.Ok -> {
            // A full disk loses only the copy: the sheet music is shown anyway
            runCatching { store.write(key, SheetMusicStore.Kind.SCORE, answer) }
            SheetMusicState.Ready(parsed.score)
        }
        SheetParse.NewerVersion ->
            SheetMusicState.Failed("This server's sheet music needs a newer Piano Weave. Update the app to see it.", canRetry = false)
        is SheetParse.Invalid ->
            SheetMusicState.Failed("The server's sheet music arrived incomplete. Try again.", canRetry = true)
    }
}

/** The song's MIDI bytes; null if the file is missing, empty, over the limit or unreadable. */
private fun readMidi(song: StoredMidi): ByteArray? = try {
    // Checked before reading: never a whole huge file into memory
    if (song.file.length() in 1..MAX_MIDI_BYTES.toLong()) song.file.readBytes().takeIf { it.size <= MAX_MIDI_BYTES }
    else null
} catch (e: IOException) {
    null
}

private sealed interface Fetched {
    class Bytes(val bytes: ByteArray) : Fetched
    class Refused(val message: String, val canRetry: Boolean) : Fetched
}

private suspend fun PianoWeaveViewModel.fetch(context: Context, midi: ByteArray, title: String, format: String): Fetched {
    val serverUrl = activeServerUrl
    return try {
        val body = executeServerCallImpl(context, serverUrl) { authHeader ->
            PianoApiFactory.getApi(serverUrl).createSheetMusic(
                midi = midi.toRequestBody("audio/midi".toMediaType()),
                format = format,
                title = title.take(200).ifBlank { null },
                authHeader = authHeader
            )
        }
        body.use { Fetched.Bytes(readCapped(it)) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: HttpException) {
        val text = ServerErrors.errorBody(e)
        when (e.code()) {
            404 -> Fetched.Refused("This server can't make sheet music yet. Its owner needs to update it.", canRetry = false)
            401, 403 -> Fetched.Refused("Sign in to the server to make sheet music.", canRetry = true)
            413, 422 -> Fetched.Refused(ServerErrors.detailMessage(text) ?: "The server couldn't make sheet music of this song.", canRetry = false)
            503 -> Fetched.Refused(ServerErrors.detailMessage(text) ?: "The server is busy. Try again in a moment.", canRetry = true)
            else -> Fetched.Refused("The server couldn't make sheet music (error ${e.code()}). Try again later.", canRetry = true)
        }
    } catch (e: IOException) {
        Fetched.Refused("The server makes the sheet music the first time. Check your connection and try again.", canRetry = true)
    }
}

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
enum class SheetExportFormat(val mimeType: String, val extension: String, val title: String, val hint: String) {
    PDF("application/pdf", "pdf", "PDF", "To print or share"),
    MUSICXML("application/vnd.recordare.musicxml+xml", "musicxml", "MusicXML", "For MuseScore, Sibelius or Finale")
}

/** A file name for an export of [title]: its letters and digits, never a path. */
fun sheetExportFileName(title: String, format: SheetExportFormat): String {
    val name = title.replace(Regex("[^\\p{L}\\p{N} _\\-]+"), "").trim().take(80).ifBlank { "Sheet music" }
    return "$name.${format.extension}"
}

/**
 * Writes the sheet music of [song] to [uri] (a document the user picked) as [format]. PDF is drawn on the device;
 * MusicXML comes from the device's copy or, the first time, from the server. Returns null when done, else words for
 * the user. A write cut off (no room, the app stopped) removes the half-written document rather than leave it.
 */
internal suspend fun PianoWeaveViewModel.exportSheetMusicImpl(
    context: Context,
    song: StoredMidi,
    score: SheetScore,
    format: SheetExportFormat,
    uri: Uri
): String? = withContext(Dispatchers.IO) {
    val bytes = try {
        when (format) {
            SheetExportFormat.PDF -> SheetPdf.render(context, score, song.metadata.title)
            SheetExportFormat.MUSICXML -> {
                val midi = readMidi(song) ?: return@withContext "This song's MIDI file can't be read."
                val key = SheetMusicStore.keyFor(midi)
                val store = sheetStore(context)
                store.read(key, SheetMusicStore.Kind.MUSICXML) ?: when (val fetched = fetch(context, midi, song.metadata.title, "musicxml")) {
                    is Fetched.Bytes -> fetched.bytes.also { runCatching { store.write(key, SheetMusicStore.Kind.MUSICXML, it) } }
                    is Fetched.Refused -> return@withContext fetched.message
                }
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        return@withContext "The sheet music couldn't be prepared: ${e.javaClass.simpleName}"
    } catch (e: OutOfMemoryError) {
        return@withContext "This song's sheet music is too large to export on this device."
    }
    try {
        val out = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("No stream")
        out.use {
            it.write(bytes)
            it.flush()
        }
        null
    } catch (e: Exception) {
        runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }
        "The file couldn't be saved there. Check the free space and try again."
    }
}

/**
 * The library's export: the sheet music of [song] from the device's copy or the server, then written to [uri] as
 * [format]. Returns null when done, else words for the user; nothing is left at [uri] when it fails.
 */
internal suspend fun PianoWeaveViewModel.exportSongSheetMusicImpl(
    context: Context,
    song: StoredMidi,
    format: SheetExportFormat,
    uri: Uri
): String? = when (val loaded = loadSheetMusicImpl(context, song)) {
    is SheetMusicState.Ready -> exportSheetMusicImpl(context, song, loaded.score, format, uri)
    is SheetMusicState.Failed -> {
        withContext(Dispatchers.IO) { runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) } }
        loaded.message
    }
    SheetMusicState.Loading -> null
}
