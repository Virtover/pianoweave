package com.lumenchord.pianoweave.update

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/** GitHub's API without a token, and the APK download. Blocking: call from an IO thread. */
internal object GithubClient {
    private const val MAX_RELEASE_JSON = 512 * 1024

    sealed interface LatestResult {
        data class Fresh(val json: String, val etag: String?) : LatestResult
        data object NotModified : LatestResult
        data class RateLimited(val retryAfterSeconds: Long?, val resetEpochSeconds: Long?) : LatestResult
        /** No release (404), an error answer, or no connection: silent, tried again later. */
        data class Failed(val reason: String) : LatestResult
    }

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            // Asset links redirect to GitHub's storage; never from HTTPS to plain HTTP
            .followSslRedirects(false)
            .build()
    }

    fun latestRelease(repository: String, etag: String?): LatestResult {
        val request = Request.Builder()
            .url(UpdateRepository.latestReleaseUrl(repository))
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "PianoWeave-Android")
            .apply { if (!etag.isNullOrBlank()) header("If-None-Match", etag) }
            .build()
        return try {
            client.newCall(request).execute().use { response ->
                val remaining = response.header("x-ratelimit-remaining")?.toLongOrNull()
                when {
                    response.code == 304 -> LatestResult.NotModified
                    response.code == 429 || (response.code == 403 && (remaining == 0L || response.header("retry-after") != null)) ->
                        LatestResult.RateLimited(
                            response.header("retry-after")?.trim()?.toLongOrNull(),
                            response.header("x-ratelimit-reset")?.trim()?.toLongOrNull()
                        )
                    !response.isSuccessful -> LatestResult.Failed("HTTP ${response.code}")
                    else -> {
                        val body: ResponseBody = bodyOf(response) ?: return LatestResult.Failed("no body")
                        if (body.contentLength() > MAX_RELEASE_JSON) return LatestResult.Failed("release too large")
                        val text = body.source().let { source ->
                            source.request(MAX_RELEASE_JSON + 1L)
                            if (source.buffer.size > MAX_RELEASE_JSON) return LatestResult.Failed("release too large")
                            source.buffer.readUtf8()
                        }
                        LatestResult.Fresh(text, response.header("ETag"))
                    }
                }
            }
        } catch (e: IOException) {
            LatestResult.Failed(e.javaClass.simpleName)
        }
    }

    /**
     * Downloads [asset] into [target] over HTTPS, at most [MAX_UPDATE_BYTES] and exactly the size GitHub listed,
     * reporting progress (0..1). Throws on any failure; [cancelled] stops it between chunks.
     */
    fun download(asset: ReleaseAsset, target: File, cancelled: () -> Boolean, progress: (Float) -> Unit) {
        val request = Request.Builder().url(asset.url).header("User-Agent", "PianoWeave-Android").build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            if (!response.request.url.isHttps) throw IOException("not HTTPS")
            val body = bodyOf(response) ?: throw IOException("no body")
            val length = body.contentLength()
            if (length > MAX_UPDATE_BYTES || (length > 0 && length != asset.size)) throw IOException("unexpected size $length")
            var written = 0L
            body.byteStream().use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        if (cancelled()) throw IOException("cancelled")
                        val read = input.read(buffer)
                        if (read < 0) break
                        written += read
                        if (written > asset.size || written > MAX_UPDATE_BYTES) throw IOException("larger than listed")
                        output.write(buffer, 0, read)
                        progress(written.toFloat() / asset.size)
                    }
                }
            }
            if (written != asset.size) throw IOException("incomplete: $written of ${asset.size}")
        }
    }

    // Nullable in OkHttp 4, not in 5: either way through a nullable type
    private fun bodyOf(response: Response): ResponseBody? = response.body
}
