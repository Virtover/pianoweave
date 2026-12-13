package com.lumenchord.pianoweave.ui

import com.lumenchord.pianoweave.api.DeveloperAd
import com.lumenchord.pianoweave.api.DeveloperAdsResponse
import com.lumenchord.pianoweave.ui.components.developer.DeveloperAdFiles
import com.lumenchord.pianoweave.ui.components.developer.readAds
import kotlinx.coroutines.runBlocking
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest

class DeveloperAdStoreTest {
    private lateinit var dir: File

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("developer_ads").toFile()
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    private fun sha(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    private fun httpError(code: Int) = HttpException(Response.error<Any>(code, "".toResponseBody()))
    private val png = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 1, 2, 3)

    @Test
    fun anOldServerOrAnAccountNoLongerADevelopersHasNoAds() = runBlocking {
        assertEquals(emptyList<DeveloperAd>(), readAds { throw httpError(404) })
        assertEquals(emptyList<DeveloperAd>(), readAds { throw httpError(403) })
        // Offline or a server error: the ads read last stay
        assertNull(readAds { throw httpError(503) })
        assertNull(readAds { throw java.io.IOException("offline") })
    }

    @Test
    fun adsWithAMalformedImageIdAreLeftOut() = runBlocking {
        val good = DeveloperAd(id = "a", images = listOf(sha(png)))
        val bad = DeveloperAd(id = "b", images = listOf("../../secret"))
        assertEquals(listOf(good), readAds { DeveloperAdsResponse(ads = listOf(good, bad)) })
    }

    @Test
    fun imagesAreStoredOnlyWhenTheyMatchTheirIdAndUnusedOnesGo() = runBlocking {
        val files = DeveloperAdFiles(dir)
        val id = sha(png)
        val wrong = "0".repeat(64)
        val ad = DeveloperAd(id = "a", images = listOf(id, wrong))
        File(dir, "f".repeat(64)).writeText("old")

        val problem = files.sync(listOf(ad)) { png.toResponseBody() }

        assertNotNull(problem)
        assertTrue(files.file(id).isFile)
        assertFalse(files.file(wrong).exists())
        assertFalse(files.ready(ad))
        assertEquals(setOf(id), dir.listFiles()!!.map { it.name }.toSet())
        assertTrue(files.ready(DeveloperAd(id = "c", images = listOf(id))))
    }

    @Test
    fun anImageOverOneMebibyteIsRefused() = runBlocking {
        val big = ByteArray(1024 * 1024 + 1)
        val files = DeveloperAdFiles(dir)
        assertNotNull(files.sync(listOf(DeveloperAd(id = "a", images = listOf(sha(big))))) { big.toResponseBody() })
        assertFalse(files.file(sha(big)).exists())
    }
}

class DeveloperAdSafetyTest {
    @Test
    fun textsAreCutAndCleaned() = runBlocking {
        val ad = DeveloperAd(
            id = "a", product = "x".repeat(100), headline = "Spin‮evil​", body = "One\ntwo\u0007",
            cta = "Go\nnow", colors = listOf("red", "#000000"), images = List(9) { "%064x".format(it) }
        )
        val read = readAds { DeveloperAdsResponse(ads = listOf(ad)) }!!.single()
        org.junit.Assert.assertEquals(40, read.product.length)
        org.junit.Assert.assertEquals("Spinevil", read.headline)
        org.junit.Assert.assertEquals("One\ntwo", read.body)
        org.junit.Assert.assertEquals("Gonow", read.cta)
        org.junit.Assert.assertNull(read.colors)
        org.junit.Assert.assertEquals(6, read.images!!.size)
    }

    @Test
    fun aBadIdOrTooManyAdsAreLeftOut() = runBlocking {
        val ads = List(40) { DeveloperAd(id = "ad-$it") } + DeveloperAd(id = "../x")
        org.junit.Assert.assertEquals(30, readAds { DeveloperAdsResponse(ads = ads) }!!.size)
    }

    @Test
    fun aListOver256KibIsRefused() {
        val huge = ("{\"ads\":[" + "{\"id\":\"a\"},".repeat(30_000) + "{\"id\":\"b\"}]}").toByteArray()
        val failed = runCatching { com.lumenchord.pianoweave.ui.components.developer.parseDeveloperAds(huge.toResponseBody()) }
        org.junit.Assert.assertTrue(failed.isFailure)
    }
}
