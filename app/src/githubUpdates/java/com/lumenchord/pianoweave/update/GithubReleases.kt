package com.lumenchord.pianoweave.update

import com.lumenchord.pianoweave.str
import com.lumenchord.pianoweave.R
import com.google.gson.JsonObject
import com.google.gson.JsonParser

/** The largest APK an update may download; a bigger asset or response is refused. */
internal const val MAX_UPDATE_BYTES = 400L * 1024 * 1024

/** owner/repo as GitHub allows them; app/build.gradle.kts checks UPDATE_REPOSITORY with the same pattern. */
internal object UpdateRepository {
    private val pattern = Regex("[A-Za-z0-9][A-Za-z0-9-]{0,38}/[A-Za-z0-9._-]{1,100}")

    fun parse(value: String): String? = value.trim().takeIf {
        pattern.matches(it) && it.substringAfter('/') != "." && it.substringAfter('/') != ".."
    }

    fun latestReleaseUrl(repository: String) = "https://api.github.com/repos/$repository/releases/latest"
}

data class ReleaseAsset(val name: String, val url: String, val size: Long)

internal data class Release(
    val tag: String,
    val title: String,
    val notes: String,
    val draft: Boolean,
    val prerelease: Boolean,
    val assets: List<ReleaseAsset>
)

/** A newer version of this build's APK in a release. */
data class UpdateCandidate(
    val versionCode: Long,
    val tag: String,
    val title: String,
    val notes: String,
    val asset: ReleaseAsset
)

internal object GithubReleases {
    /** Release notes shown at most this long: the body is plain text to us, and may be long. */
    private const val MAX_NOTES = 4000

    /** A release from GitHub's JSON, or null when it isn't one. */
    fun parse(json: String): Release? = runCatching {
        val release = JsonParser.parseString(json).asJsonObject
        Release(
            tag = release.string("tag_name").orEmpty(),
            title = release.string("name").orEmpty(),
            notes = release.string("body").orEmpty().take(MAX_NOTES),
            draft = release.get("draft")?.takeIf { it.isJsonPrimitive }?.asBoolean ?: false,
            prerelease = release.get("prerelease")?.takeIf { it.isJsonPrimitive }?.asBoolean ?: false,
            assets = release.getAsJsonArray("assets")?.mapNotNull { element ->
                val asset = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
                ReleaseAsset(
                    name = asset.string("name") ?: return@mapNotNull null,
                    url = asset.string("browser_download_url") ?: return@mapNotNull null,
                    size = asset.get("size")?.takeIf { it.isJsonPrimitive }?.asLong ?: 0
                )
            }.orEmpty()
        )
    }.getOrNull()

    /** The versionCode in an asset named `pianoweave-<billing>-<versionCode>.apk`, or null for another build's asset. */
    fun assetVersion(name: String, billing: String): Long? =
        Regex("pianoweave-${Regex.escape(billing)}-(\\d{1,15})\\.apk").matchEntire(name)?.groupValues?.get(1)?.toLongOrNull()

    /**
     * The newest asset for this build's [billing] provider with a versionCode above [currentVersionCode]: an HTTPS
     * link and a size within [MAX_UPDATE_BYTES]. Drafts and prereleases never count (`releases/latest` already
     * leaves them out).
     */
    fun pickUpdate(release: Release, billing: String, currentVersionCode: Long): UpdateCandidate? {
        if (release.draft || release.prerelease) return null
        return release.assets
            .mapNotNull { asset -> assetVersion(asset.name, billing)?.let { it to asset } }
            .filter { (version, asset) ->
                version > currentVersionCode && asset.url.startsWith("https://") && asset.size in 1..MAX_UPDATE_BYTES
            }
            .maxByOrNull { it.first }
            ?.let { (version, asset) ->
                UpdateCandidate(version, release.tag, release.title.ifBlank { release.tag }, release.notes, asset)
            }
    }

    private fun JsonObject.string(name: String): String? =
        get(name)?.takeIf { it.isJsonPrimitive }?.asString
}

/**
 * When to ask GitHub again: at most every [INTERVAL_MS]; after a rate limit (403/429) not before the time GitHub
 * names, else an exponential pause; after another failure, [FAILURE_PAUSE_MS].
 */
internal object UpdateSchedule {
    const val INTERVAL_MS = 6L * 60 * 60 * 1000
    const val FAILURE_PAUSE_MS = 30L * 60 * 1000
    private const val FIRST_BACKOFF_MS = 60L * 60 * 1000
    private const val MIN_WAIT_MS = 60L * 1000
    private const val MAX_WAIT_MS = 24L * 60 * 60 * 1000

    fun shouldCheck(now: Long, lastCheckAt: Long, notBefore: Long): Boolean {
        if (now < notBefore && notBefore - now <= MAX_WAIT_MS) return false
        // A clock set back counts as due rather than leaving the check stuck
        return lastCheckAt <= 0 || now < lastCheckAt || now - lastCheckAt >= INTERVAL_MS
    }

    /**
     * The time before which no request is made after the [strikes]-th rate limit in a row (1 for the first):
     * GitHub's `Retry-After` (seconds) or `x-ratelimit-reset` (epoch seconds) when given, else 1 h doubling.
     * Always between a minute and a day.
     */
    fun afterRateLimit(now: Long, strikes: Int, retryAfterSeconds: Long?, resetEpochSeconds: Long?): Long {
        val named = when {
            retryAfterSeconds != null -> retryAfterSeconds * 1000
            resetEpochSeconds != null -> resetEpochSeconds * 1000 - now
            else -> null
        }
        val wait = named ?: (FIRST_BACKOFF_MS shl (strikes - 1).coerceIn(0, 5))
        return now + wait.coerceIn(MIN_WAIT_MS, MAX_WAIT_MS)
    }
}

/**
 * Whether a downloaded APK may be installed over this app: [null] when it may, else why not. The same package,
 * the versionCode its asset named and above the installed one, and exactly the installed app's signing
 * certificates (their SHA-256 digests).
 */
internal fun refuseArchive(
    packageName: String,
    installedVersion: Long,
    installedCertificates: Set<String>,
    expectedVersion: Long,
    archivePackage: String?,
    archiveVersion: Long,
    archiveCertificates: Set<String>
): String? = when {
    archivePackage == null -> str(R.string.update_refusal_not_package)
    archivePackage != packageName -> str(R.string.update_refusal_other_app, archivePackage)
    archiveVersion <= installedVersion -> str(R.string.update_refusal_not_newer, archiveVersion)
    archiveVersion != expectedVersion -> str(R.string.update_refusal_wrong_version, archiveVersion, expectedVersion)
    installedCertificates.isEmpty() || archiveCertificates.isEmpty() -> str(R.string.update_refusal_no_certificate)
    archiveCertificates != installedCertificates -> str(R.string.update_refusal_other_signer)
    else -> null
}
