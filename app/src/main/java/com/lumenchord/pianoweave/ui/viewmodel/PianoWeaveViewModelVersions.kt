package com.lumenchord.pianoweave.ui.viewmodel

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.google.gson.JsonArray
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.lumenchord.pianoweave.cloud.SongSidecarSync
import com.lumenchord.pianoweave.cloud.musicChoices
import com.lumenchord.pianoweave.cloud.sheetMusicStore
import com.lumenchord.pianoweave.cloud.songLyrics
import com.lumenchord.pianoweave.midi.StoredMidi
import com.lumenchord.pianoweave.sheet.MusicChoice
import com.lumenchord.pianoweave.sheet.MusicPart
import com.lumenchord.pianoweave.sheet.MusicUpdates
import com.lumenchord.pianoweave.sheet.MusicVersions
import com.lumenchord.pianoweave.sheet.SongLyrics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Base64

// Newer versions of a song's sheet music and chords (MusicVersions): asked of the server quietly while the song is open,
// and shown only when the user says so. The choice is the user's, kept per song and synced as their edits are.

private const val TAG = "MusicVersions"

/** What the server takes of a song's lyrics (app/lyrics.py); more are left out. */
private const val MAX_CAPTION_LINES = 3_000
private const val MAX_CAPTION_TEXT = 200
/** How long after a failure the server is asked again at the earliest, and after several at the latest. */
private const val FIRST_RETRY_MS = 60_000L
private const val LAST_RETRY_MS = 60L * 60_000

/** The answer to an offer of newer music, or a change of mind from the settings. */
enum class MusicAnswer { UPDATE, KEEP, UNDO }

/** [song]'s choice of versions; none made yet, or the song unreadable: the first ones. Blocking. */
internal fun musicChoiceOf(context: Context, song: StoredMidi): MusicChoice = songKeyOf(song)?.let { musicChoices(context).read(it) } ?: MusicChoice.NONE

/** The lyrics [song]'s captions gave, for its chart to follow; null where it has none. Blocking. */
internal fun captionsOf(context: Context, song: StoredMidi): SongLyrics? = songKeyOf(song)?.let { songLyrics(context).read(it) }

/** The body of a sheet music request with the song's lyrics: `{"midi": base64, "lyrics": [[start, end, text], ...]}`, times in seconds. */
internal fun sheetMusicRequest(midi: ByteArray, captions: SongLyrics): ByteArray = JsonObject().apply {
    addProperty("midi", Base64.getEncoder().encodeToString(midi))
    add("lyrics", JsonArray().apply {
        for (line in captions.lines.take(MAX_CAPTION_LINES)) add(JsonArray().apply {
            add(line.startMs / 1000.0)
            line.endMs?.let { add(it / 1000.0) } ?: add(JsonNull.INSTANCE)
            add(line.text.take(MAX_CAPTION_TEXT))
        })
    })
}.toString().toByteArray(Charsets.UTF_8)

private fun updatesOf(context: Context, song: StoredMidi, key: String): MusicUpdates = chartEditsOf(context, song).let { edits ->
    MusicVersions(sheetMusicStore(context)).updates(key, musicChoiceOf(context, song), edits.layout, edits.chords)
}

/** What there is to choose for [variant] of [song], by what this device has: nothing is asked of the server. */
internal suspend fun PianoWeaveViewModel.musicUpdatesImpl(context: Context, song: StoredMidi, variant: String?): MusicUpdates = withContext(Dispatchers.IO) {
    try {
        levelKeyOf(song, variant)?.let { updatesOf(context, song, it) } ?: MusicUpdates.NONE
    } catch (e: OutOfMemoryError) {
        MusicUpdates.NONE
    }
}

/**
 * Asks the server for newer music of [variant] of [song], where it has some this device hasn't seen: one request, on the
 * server's budget for what isn't urgent. The answer is kept beside what is shown. Says nothing to the user, whatever
 * happens. Returns how long to wait before asking again (the server's own word, else longer with every [tries]); null
 * when there is nothing more to ask.
 */
internal suspend fun PianoWeaveViewModel.seekNewerMusicImpl(context: Context, song: StoredMidi, variant: String?, tries: Int): Long? = withContext(Dispatchers.IO) {
    val server = sheetRevisions ?: return@withContext null.also { Log.i(TAG, "No revisions from this server") }
    try {
        val key = levelKeyOf(song, variant) ?: return@withContext null
        val versions = MusicVersions(sheetMusicStore(context))
        if (!versions.needsAnswer(key, musicChoiceOf(context, song), server)) return@withContext null.also { Log.i(TAG, "Nothing newer to ask for (server at ${server.id})") }
        val wait = musicCheckAfter - SystemClock.uptimeMillis()
        if (wait > 0) return@withContext wait
        when (val asked = askForNewerMusic(context, song, variant)) {
            is NewerMusic.Answer -> {
                val kept = versions.keep(key, asked.bytes, musicChoiceOf(context, song))
                Log.i(TAG, "The server's newer music of '${song.metadata.title}': ${kept?.id ?: "not usable"}")
                null
            }
            NewerMusic.Never -> null
            is NewerMusic.Later -> {
                val pause = maxOf(asked.millis ?: 0L, (FIRST_RETRY_MS shl tries.coerceAtMost(10)).coerceAtMost(LAST_RETRY_MS))
                musicCheckAfter = SystemClock.uptimeMillis() + pause
                Log.i(TAG, "Newer music not to be had now; asking again in ${pause / 1000} s")
                pause
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // A full disk, above all: what is shown is untouched, and the next opening tries again
        Log.w(TAG, "Newer music not kept", e)
        null
    } catch (e: OutOfMemoryError) {
        null
    }
}

/**
 * Keeps the user's [answer] about [parts] of [song]: one small file, written whole, is all that changes. Returns whether
 * it was kept (not on a full disk: then all is as before).
 */
internal suspend fun PianoWeaveViewModel.chooseMusicImpl(context: Context, song: StoredMidi, variant: String?, answer: MusicAnswer, parts: Set<MusicPart>): Boolean {
    val kept = chartEditLock.withLock { withContext(Dispatchers.IO) {
        try {
            val songKey = songKeyOf(song) ?: return@withContext false
            val key = levelKeyOf(song, variant) ?: return@withContext false
            val versions = MusicVersions(sheetMusicStore(context))
            val before = musicChoices(context).read(songKey) ?: MusicChoice.NONE
            val to = updatesOf(context, song, key).to
            // Nothing newer to answer about (gone from the store meanwhile)
            if (to == null && answer != MusicAnswer.UNDO) return@withContext false
            val now = System.currentTimeMillis()
            val after = when (answer) {
                MusicAnswer.UPDATE -> versions.change(key, before, parts) { c, p -> c.updated(p, to!!, now) }
                MusicAnswer.KEEP -> before.kept(parts, to!!, now)
                MusicAnswer.UNDO -> versions.change(key, before, parts) { c, p -> c.undone(p, now) }
            }
            musicChoices(context).write(songKey, after)
            versions.touch(key, after)
            Log.i(TAG, "$answer of $parts of '${song.metadata.title}'")
            true
        } catch (e: Exception) {
            Log.w(TAG, "A choice of version wasn't kept", e)
            false
        }
    } }
    if (kept) {
        SongSidecarSync.markChanged(context)
        catchUpCloudBackupImpl(context)
    }
    return kept
}
