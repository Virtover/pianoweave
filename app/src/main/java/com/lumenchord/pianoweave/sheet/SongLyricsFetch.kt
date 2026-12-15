package com.lumenchord.pianoweave.sheet

import android.content.Context
import android.util.Log
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.lumenchord.pianoweave.api.PianoApiFactory
import com.lumenchord.pianoweave.api.executeServerCall
import com.lumenchord.pianoweave.cloud.SongContent
import com.lumenchord.pianoweave.cloud.SongSidecarSync
import com.lumenchord.pianoweave.cloud.songLyrics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ResponseBody
import retrofit2.HttpException
import java.io.File

/**
 * A song's lyrics from its job (`GET /api/transcriptions/{id}/lyrics`), fetched with its sheet music as it is
 * downloaded, and kept per song ([songLyrics], synced with the song). Where that fetch couldn't finish (no connection,
 * a busy server), the job is remembered with the song ([SongJobs]) and asked once more when the song's sheet music or
 * chords are opened; a job without lyrics, or gone from its server, is never asked again. Songs from before this have
 * no job to ask: they get none, and the user may type or paste their own.
 */
object SongLyricsFetch {
    private const val TAG = "SongLyrics"
    private const val MAX_BYTES = 2 * 1024 * 1024

    /** What is known of a song's job: where to ask, and whether its lyrics are still to be asked for. */
    class Job(val jobId: String, val serverUrl: String, val pending: Boolean)

    /** The jobs songs came from, by song key (small files, written whole). */
    fun jobs(context: Context) = SongFileStore(File(context.filesDir, "song_jobs"))

    fun readJob(context: Context, songKey: String): Job? = runCatching {
        val o = JsonParser.parseString(jobs(context).read(songKey) ?: return null).asJsonObject
        Job(o.get("job").asString, o.get("server").asString, o.get("pending").asBoolean)
    }.getOrNull()

    private fun writeJob(context: Context, songKey: String, job: Job) = runCatching {
        jobs(context).write(songKey, JsonObject().apply {
            addProperty("job", job.jobId)
            addProperty("server", job.serverUrl)
            addProperty("pending", job.pending)
        }.toString())
    }

    /**
     * The lyrics of the song just saved as [songFile] from job [jobId] of [serverUrl], whose status said [hasLyrics]
     * (null: an older server, which has none). Never throws; returns whether lyrics were kept.
     */
    suspend fun fetchForNewSong(
        context: Context,
        songFile: File,
        jobId: String,
        serverUrl: String,
        hasLyrics: Boolean?,
        fetch: suspend () -> ResponseBody
    ): Boolean = withContext(Dispatchers.IO) {
        val key = runCatching { SongFileStore.keyOf(SongContent(songFile)) }.getOrNull() ?: return@withContext false
        writeJob(context, key, Job(jobId, serverUrl, pending = hasLyrics == true))
        if (hasLyrics != true) return@withContext false
        fetchNow(context, key, fetch)
    }

    /** Once more for a song whose lyrics fetch didn't finish (see [SongJobs]); nothing for any other. Never throws. */
    suspend fun retryIfPending(context: Context, songFile: File): Boolean = withContext(Dispatchers.IO) {
        val key = runCatching { SongFileStore.keyOf(SongContent(songFile)) }.getOrNull() ?: return@withContext false
        val job = readJob(context, key)?.takeIf { it.pending } ?: return@withContext false
        if (songLyrics(context).read(key) != null) {
            writeJob(context, key, Job(job.jobId, job.serverUrl, pending = false))
            return@withContext false
        }
        fetchNow(context, key) {
            executeServerCall(context, job.serverUrl) { header -> PianoApiFactory.getApi(job.serverUrl).jobLyrics(job.jobId, header) }
        }
    }

    private suspend fun fetchNow(context: Context, key: String, fetch: suspend () -> ResponseBody): Boolean {
        val job = readJob(context, key)
        fun settle() = job?.let { writeJob(context, key, Job(it.jobId, it.serverUrl, pending = false)) }
        return try {
            val bytes = fetch().use { body ->
                body.byteStream().use { input ->
                    // At most one byte past the cap is read: a larger answer is refused, never held whole
                    val out = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(16 * 1024)
                    while (out.size() <= MAX_BYTES) {
                        val n = input.read(buffer, 0, minOf(buffer.size, MAX_BYTES + 1 - out.size()))
                        if (n < 0) break
                        out.write(buffer, 0, n)
                    }
                    out.toByteArray()
                }
            }
            if (bytes.size > MAX_BYTES) { settle(); return false }
            val lyrics = SongLyrics.fromServer(String(bytes, Charsets.UTF_8))
            settle()
            if (lyrics == null || lyrics.lines.isEmpty()) return false
            songLyrics(context).write(key, lyrics)
            SongSidecarSync.markChanged(context)
            Log.i(TAG, "Kept ${lyrics.lines.size} lyric lines (${if (lyrics.automatic) "automatic" else "uploader's"} captions)")
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            // No lyrics, or the job is gone: never asked again. Busy or failing: asked again on the next open
            if (e.code() == 404 || e.code() == 403 || e.code() == 410) settle()
            Log.i(TAG, "Lyrics not fetched: HTTP ${e.code()}")
            false
        } catch (e: Exception) {
            Log.i(TAG, "Lyrics not fetched now: ${e.javaClass.simpleName}")
            false
        }
    }
}
