package com.lumenchord.pianoweave.update

import com.lumenchord.pianoweave.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import com.lumenchord.pianoweave.AppTextRule

class GithubReleasesTest {

    @get:Rule val text = AppTextRule()

    private fun release(vararg assets: Pair<String, Long>, draft: Boolean = false, prerelease: Boolean = false) = """
        {"tag_name": "v1.3", "name": "Piano Weave 1.3", "body": "Notes <b>here</b>", "draft": $draft,
         "prerelease": $prerelease, "assets": [${assets.joinToString(",") { (name, size) ->
            """{"name": "$name", "size": $size, "browser_download_url": "https://github.com/o/r/releases/download/v1.3/$name"}"""
         }}]}
    """.trimIndent()

    // --- Configuration ---

    @Test
    fun thisBuildIsAGithubBuildWithAValidRepository() {
        assertEquals("github", BuildConfig.UPDATE_SOURCE)
        assertNotNull(UpdateRepository.parse(BuildConfig.UPDATE_REPOSITORY))
    }

    @Test
    fun repositoriesAreOwnerSlashName() {
        assertEquals("Virtover/pianoweave", UpdateRepository.parse(" Virtover/pianoweave "))
        assertEquals("a-b/c.d_e", UpdateRepository.parse("a-b/c.d_e"))
        for (bad in listOf("", "Virtover", "Virtover/", "/pianoweave", "a/b/c", "-a/b", "a/..", "a/.", "a b/c",
            "a/b?x=1", "https://github.com/a/b", "a/b#c", "${"x".repeat(40)}/b")) {
            assertNull(bad, UpdateRepository.parse(bad))
        }
        assertEquals(
            "https://api.github.com/repos/Virtover/pianoweave/releases/latest",
            UpdateRepository.latestReleaseUrl("Virtover/pianoweave")
        )
    }

    // --- Releases and assets ---

    @Test
    fun parsesAReleaseAndIgnoresJunk() {
        val parsed = GithubReleases.parse(release("pianoweave-stripe-70.apk" to 100L))!!
        assertEquals("v1.3", parsed.tag)
        assertEquals("Notes <b>here</b>", parsed.notes)
        assertEquals(1, parsed.assets.size)
        assertNull(GithubReleases.parse("not json"))
        assertNull(GithubReleases.parse("[]"))
    }

    @Test
    fun assetVersionsBelongToOneBillingProvider() {
        assertEquals(70L, GithubReleases.assetVersion("pianoweave-stripe-70.apk", "stripe"))
        assertEquals(71L, GithubReleases.assetVersion("pianoweave-google_play-71.apk", "google_play"))
        assertNull(GithubReleases.assetVersion("pianoweave-google_play-71.apk", "stripe"))
        assertNull(GithubReleases.assetVersion("pianoweave-stripe-70.apk.sha256", "stripe"))
        assertNull(GithubReleases.assetVersion("pianoweave-stripe-x.apk", "stripe"))
        assertNull(GithubReleases.assetVersion("pianoweave-stripe-70.aab", "stripe"))
    }

    @Test
    fun picksTheNewestAssetForThisBillingAboveTheCurrentVersion() {
        val parsed = GithubReleases.parse(release(
            "pianoweave-stripe-70.apk" to 100L,
            "pianoweave-stripe-72.apk" to 100L,
            "pianoweave-google_play-90.apk" to 100L,
            "notes.txt" to 5L
        ))!!
        assertEquals(72L, GithubReleases.pickUpdate(parsed, "stripe", 69)!!.versionCode)
        assertEquals(90L, GithubReleases.pickUpdate(parsed, "google_play", 69)!!.versionCode)
        assertNull(GithubReleases.pickUpdate(parsed, "stripe", 72))
        assertNull(GithubReleases.pickUpdate(parsed, "stripe", 80))
    }

    @Test
    fun refusesOversizedEmptyPlainHttpDraftAndPrereleaseAssets() {
        val huge = GithubReleases.parse(release("pianoweave-stripe-70.apk" to MAX_UPDATE_BYTES + 1))!!
        assertNull(GithubReleases.pickUpdate(huge, "stripe", 69))
        val empty = GithubReleases.parse(release("pianoweave-stripe-70.apk" to 0L))!!
        assertNull(GithubReleases.pickUpdate(empty, "stripe", 69))
        val plain = GithubReleases.parse(release("pianoweave-stripe-70.apk" to 10L).replace("https://", "http://"))!!
        assertNull(GithubReleases.pickUpdate(plain, "stripe", 69))
        assertNull(GithubReleases.pickUpdate(GithubReleases.parse(release("pianoweave-stripe-70.apk" to 10L, draft = true))!!, "stripe", 69))
        assertNull(GithubReleases.pickUpdate(GithubReleases.parse(release("pianoweave-stripe-70.apk" to 10L, prerelease = true))!!, "stripe", 69))
    }

    // --- Schedule ---

    private val hour = 60L * 60 * 1000
    private val now = 1_800_000_000_000L

    @Test
    fun checksAtMostEverySixHours() {
        assertTrue(UpdateSchedule.shouldCheck(now, 0, 0))
        assertFalse(UpdateSchedule.shouldCheck(now, now - 5 * hour, 0))
        assertTrue(UpdateSchedule.shouldCheck(now, now - 6 * hour, 0))
        // A clock set back doesn't leave the check stuck
        assertTrue(UpdateSchedule.shouldCheck(now, now + 2 * hour, 0))
    }

    @Test
    fun waitsOutARateLimit() {
        val until = UpdateSchedule.afterRateLimit(now, 1, retryAfterSeconds = 120, resetEpochSeconds = null)
        assertEquals(now + 120_000, until)
        assertFalse(UpdateSchedule.shouldCheck(now + 60_000, 0, until))
        assertTrue(UpdateSchedule.shouldCheck(until, 0, until))
        // GitHub's reset time
        assertEquals(now + hour / 2, UpdateSchedule.afterRateLimit(now, 1, null, (now + hour / 2) / 1000))
        // Nothing named: 1 h doubling, at most a day
        assertEquals(now + hour, UpdateSchedule.afterRateLimit(now, 1, null, null))
        assertEquals(now + 4 * hour, UpdateSchedule.afterRateLimit(now, 3, null, null))
        assertEquals(now + 24 * hour, UpdateSchedule.afterRateLimit(now, 9, null, null))
        // Bounded both ways
        assertEquals(now + 60_000, UpdateSchedule.afterRateLimit(now, 1, 0, null))
        assertEquals(now + 24 * hour, UpdateSchedule.afterRateLimit(now, 1, 999_999, null))
        // A pause further away than a day (a clock change) is ignored
        assertTrue(UpdateSchedule.shouldCheck(now, 0, now + 48 * hour))
    }

    // --- The downloaded APK ---

    private val ours = setOf("AB12")

    private fun refuse(
        archivePackage: String? = "com.lumenchord.pianoweave",
        archiveVersion: Long = 70,
        archiveCertificates: Set<String> = ours,
        installedCertificates: Set<String> = ours
    ) = refuseArchive("com.lumenchord.pianoweave", 69, installedCertificates, 70, archivePackage, archiveVersion, archiveCertificates)

    @Test
    fun acceptsOnlyThisAppNewerAndSignedTheSame() {
        assertNull(refuse())
        assertNotNull(refuse(archivePackage = null))
        assertNotNull(refuse(archivePackage = "com.evil.app"))
        assertNotNull(refuse(archiveVersion = 69))
        assertNotNull(refuse(archiveVersion = 68))
        assertNotNull(refuse(archiveVersion = 71))
        assertNotNull(refuse(archiveCertificates = setOf("CD34")))
        assertNotNull(refuse(archiveCertificates = setOf("AB12", "CD34")))
        assertNotNull(refuse(archiveCertificates = emptySet()))
        assertNotNull(refuse(archiveCertificates = emptySet(), installedCertificates = emptySet()))
        assertNull(refuse(archiveCertificates = setOf("AB12", "CD34"), installedCertificates = setOf("CD34", "AB12")))
    }
}
