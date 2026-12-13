package com.lumenchord.pianoweave.ui.components.developer

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.gson.Gson
import com.lumenchord.pianoweave.api.DeveloperAd
import com.lumenchord.pianoweave.api.DeveloperAdsResponse
import com.lumenchord.pianoweave.util.AppPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ResponseBody
import retrofit2.HttpException
import java.io.File
import java.security.MessageDigest

/**
 * The developer ads of the selected server (GET api/developer/ads), kept so they show offline: the list in
 * preferences with the server it came from, each image as filesDir/developer_ads/<sha256>, checked against its
 * name when downloaded. An ad shows only once all its images are here. A server from before developer ads (404)
 * has none, and the app shows only its own: nothing breaks either way.
 */
object DeveloperAdStore {
    private const val TAG = "DeveloperAds"
    private const val REFRESH_MS = 10 * 60_000L

    /** Ads ready to show: all their images stored. */
    var ads by mutableStateOf<List<DeveloperAd>>(emptyList())
        private set
    private var server: String? = null
    private var lastRefreshAt = 0L

    fun imageFile(context: Context, id: String) = File(File(context.filesDir, "developer_ads"), id)

    /** The cached list, if it is the selected server's. */
    fun load(context: Context, serverUrl: String) {
        val prefs = AppPrefs.get(context)
        server = serverUrl
        ads = if (prefs.getString(AppPrefs.DEVELOPER_ADS_SERVER, null) != serverUrl) emptyList() else
            parse(prefs.getString(AppPrefs.DEVELOPER_ADS_JSON, null)).filter { ready(context, it) }
    }

    /**
     * Reads the server's ads and fetches the images missing, at most every 10 minutes unless [force].
     * [fetchList] and [fetchImage] call the server with the account's sign-in.
     */
    suspend fun refresh(
        context: Context,
        serverUrl: String,
        force: Boolean,
        fetchList: suspend () -> DeveloperAdsResponse,
        fetchImage: suspend (String) -> ResponseBody
    ) {
        val now = SystemClock.elapsedRealtime()
        if (server != serverUrl) load(context, serverUrl)
        if (!force && lastRefreshAt != 0L && now - lastRefreshAt < REFRESH_MS) return
        lastRefreshAt = now
        val fresh = readAds(fetchList) ?: return
        val files = DeveloperAdFiles(File(context.filesDir, "developer_ads"))
        withContext(Dispatchers.IO) {
            files.sync(fresh, fetchImage)?.let { Log.w(TAG, "Couldn't fetch every image: $it") }
        }
        AppPrefs.get(context).edit()
            .putString(AppPrefs.DEVELOPER_ADS_JSON, Gson().toJson(DeveloperAdsResponse(ads = fresh)))
            .putString(AppPrefs.DEVELOPER_ADS_SERVER, serverUrl)
            .apply()
        if (server == serverUrl) ads = fresh.filter { files.ready(it) }
    }

    /** Signing out or another server: their ads go with them. */
    fun clear() {
        ads = emptyList()
        lastRefreshAt = 0L
    }

    private fun ready(context: Context, ad: DeveloperAd) = DeveloperAdFiles(File(context.filesDir, "developer_ads")).ready(ad)

    private fun parse(json: String?): List<DeveloperAd> = try {
        json?.let { Gson().fromJson(it, DeveloperAdsResponse::class.java)?.ads }.orEmpty()
    } catch (e: Exception) {
        emptyList()
    }
}

/**
 * The ads in the server's answer, with any of a malformed image ID left out; empty when the server has no developer
 * ads (404, from before them) or the account is no longer a developer's (403); null when it couldn't be asked, so
 * the ads read last stay.
 */
internal suspend fun readAds(fetchList: suspend () -> DeveloperAdsResponse): List<DeveloperAd>? = try {
    // Any server may be chosen, the developer's own too: nothing it sends is trusted further than the official one's
    fetchList().ads.orEmpty()
        .filter { ad -> ID.matches(ad.id) && ad.images.orEmpty().all { IMAGE_ID.matches(it) } }
        .take(MAX_ADS)
        .map { ad ->
            ad.copy(
                product = clean(ad.product, 40, false),
                headline = clean(ad.headline, 80, false),
                body = clean(ad.body, 300, true),
                cta = clean(ad.cta, 24, false),
                colors = ad.colors?.takeIf { colors -> colors.size == 2 && colors.all { COLOR.matches(it) } },
                images = ad.images.orEmpty().distinct().take(MAX_IMAGES)
            )
        }
} catch (e: HttpException) {
    if (e.code() == 404 || e.code() == 403) emptyList() else null
} catch (e: kotlinx.coroutines.CancellationException) {
    throw e
} catch (e: Exception) {
    null
}

private val IMAGE_ID = Regex("[0-9a-f]{64}")
private val ID = Regex("[a-z0-9][a-z0-9-]{0,63}")
private val COLOR = Regex("#[0-9a-fA-F]{6}")
private const val MAX_IMAGE_BYTES = 1024 * 1024
private const val MAX_LIST_BYTES = 256 * 1024
private const val MAX_ADS = 30
private const val MAX_IMAGES = 6

/** At most [length] characters, without control or invisible formatting characters (a line break kept in [multiline]). */
internal fun clean(text: String?, length: Int, multiline: Boolean): String =
    text.orEmpty().filter { character ->
        (multiline && character == '\n') || when (Character.getType(character).toByte()) {
            Character.CONTROL, Character.FORMAT, Character.SURROGATE, Character.PRIVATE_USE, Character.UNASSIGNED,
            Character.LINE_SEPARATOR, Character.PARAGRAPH_SEPARATOR -> false
            else -> true
        }
    }.trim().take(length)

/** The answer of GET api/developer/ads, read only up to 256 KiB: the server's list is far smaller. */
internal fun parseDeveloperAds(body: ResponseBody): DeveloperAdsResponse = body.use { response ->
    val bytes = response.byteStream().use { input ->
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            out.write(buffer, 0, read)
            if (out.size() > MAX_LIST_BYTES) throw IllegalStateException("developer ads over 256 KiB")
        }
        out.toByteArray()
    }
    Gson().fromJson(String(bytes, Charsets.UTF_8), DeveloperAdsResponse::class.java) ?: DeveloperAdsResponse()
}

/** The ads' images in [dir], each named by the SHA-256 of its bytes. */
internal class DeveloperAdFiles(private val dir: File) {
    fun file(id: String) = File(dir, id)

    fun ready(ad: DeveloperAd) = ad.images.orEmpty().all { file(it).isFile }

    /**
     * Fetches the images [ads] need that aren't here and deletes those none needs. Returns the first problem, if
     * any image couldn't be fetched; the ads it belongs to then wait for the next refresh.
     */
    suspend fun sync(ads: List<DeveloperAd>, fetchImage: suspend (String) -> ResponseBody): String? {
        val used = ads.flatMap { it.images.orEmpty() }.toSet()
        var problem: String? = null
        for (id in used) {
            if (file(id).isFile) continue
            try {
                download(id, fetchImage(id))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                problem = problem ?: "$id: ${e.message}"
            }
        }
        dir.listFiles()?.forEach { if (it.name !in used) it.delete() }
        return problem
    }

    /** Written whole and checked against its name before it takes the name, so a cut-off image never shows. */
    private fun download(id: String, body: ResponseBody) {
        dir.mkdirs()
        val temp = File(dir, "$id.part")
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0
        try {
            body.use { response ->
                response.byteStream().use { input ->
                    temp.outputStream().use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            total += read
                            if (total > MAX_IMAGE_BYTES) throw IllegalStateException("over 1 MiB")
                            digest.update(buffer, 0, read)
                            output.write(buffer, 0, read)
                        }
                    }
                }
            }
            val hex = digest.digest().joinToString("") { "%02x".format(it) }
            if (hex != id) throw IllegalStateException("doesn't match its ID")
            if (!temp.renameTo(file(id))) throw IllegalStateException("couldn't be stored")
        } finally {
            temp.delete()
        }
    }
}
