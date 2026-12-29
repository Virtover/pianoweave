package com.lumenchord.pianoweave.ui

import android.net.Uri
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumenchord.pianoweave.Language
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.api.VideoMetadata
import com.lumenchord.pianoweave.api.config.AppConfig
import com.lumenchord.pianoweave.api.config.ServerConfig
import com.lumenchord.pianoweave.midi.MidiStorage
import com.lumenchord.pianoweave.str
import com.lumenchord.pianoweave.ui.screens.LearnScreen
import com.lumenchord.pianoweave.ui.theme.PianoWeaveTheme
import com.lumenchord.pianoweave.ui.viewmodel.PianoWeaveViewModel
import com.lumenchord.pianoweave.ui.viewmodel.SelectedMediaFile
import com.lumenchord.pianoweave.ui.viewmodel.TranscriptionSource
import androidx.work.WorkManager
import com.lumenchord.pianoweave.worker.ActiveJobStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/** Too few credits, on the real Learn screen against a small billed server on the device itself. */
@RunWith(AndroidJUnit4::class)
class CreditsInstrumentedTest {
    @get:Rule val rule = createComposeRule()
    @get:Rule val app = AppSpeaks()

    /** A billed server's answers: the balance, a link's cost, and what it says to a submission. */
    private class BilledServer {
        @Volatile var balance = 0
        @Volatile var cost = 5
        @Volatile var submission = 429 to """{"detail": "Too many"}"""
        /** How long a submission takes to be answered, and what its job then says of itself. */
        @Volatile var submissionMs = 0L
        @Volatile var jobStatus = "queued"
        /** So many requests about the job get no proper answer first, as while the connection or the server is gone. */
        val outages = AtomicInteger(0)
        val submissions = CopyOnWriteArrayList<String>()
        val deletions = CopyOnWriteArrayList<String>()
        val failures = CopyOnWriteArrayList<String>()
        private val socket = ServerSocket(0, 20, InetAddress.getByName("127.0.0.1"))
        val url = "http://127.0.0.1:${socket.localPort}/"

        init {
            thread(isDaemon = true) { while (!socket.isClosed) runCatching { socket.accept() }.onSuccess { thread(isDaemon = true) { runCatching { answer(it) } } } }
        }

        private fun answer(client: java.net.Socket) = client.use {
            val input = it.getInputStream().bufferedReader()
            val request = input.readLine() ?: return
            var length = 0
            while (true) {
                val header = input.readLine().orEmpty()
                if (header.isEmpty()) break
                if (header.startsWith("content-length:", ignoreCase = true)) length = header.substringAfter(':').trim().toInt()
            }
            repeat(length) { input.read() }
            val (status, body) = when {
                request.startsWith("POST") -> submission.also { submissions += request; Thread.sleep(submissionMs) }
                JOB in request && outages.getAndUpdate { maxOf(0, it - 1) } > 0 -> (502 to "bad gateway").also { failures += request }
                request.startsWith("DELETE") -> (200 to """{"job_id": "$JOB", "status": "cancelled", "minutes": $balance}""").also { deletions += request }
                "transcriptions/$JOB" in request -> 200 to """{"job_id": "$JOB", "status": "$jobStatus", "progress": 0.5}"""
                "billing/balance" in request -> 200 to """{"user_id": "tester", "minutes": $balance}"""
                "billing/cost" in request -> 200 to """{"duration_seconds": ${cost * 60}, "cost_minutes": $cost}"""
                else -> 404 to "{}"
            }
            it.getOutputStream().write("HTTP/1.1 $status X\r\nContent-Type: application/json\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n$body".toByteArray())
        }

        fun close() = socket.close()
    }

    private val server = BilledServer()
    private val data by lazy { TestData(app.context) }
    private val vm = PianoWeaveViewModel()
    private val before = AppConfig.getConfigOrNull()

    @Before
    fun setUp() {
        app.speak(Language.ENGLISH)
        AppConfig.setBaseForTest(ServerConfig(server.url, "Test"))
        rule.runOnUiThread {
            vm.appContext = data
            vm.defaultServerUrl = server.url
            vm.billingProviders = setOf("google_play")
            vm.googleToken = "a token only this test's server gets"
            vm.maxUploadSizeMb = 100f
        }
        rule.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides LocalActivityResultRegistryOwner.current!!, LocalContext provides data) {
                PianoWeaveTheme { LearnScreen(vm, data) }
            }
        }
    }

    @After
    fun tearDown() {
        // The real app's background work, which must not go on asking a server that is gone
        for (work in listOf("transcription_$JOB", "cancel_$JOB")) WorkManager.getInstance(app.context).cancelUniqueWork(work).result.get()
        server.close()
        AppConfig.setBaseForTest(before)
        data.delete()
    }

    /** A link of [cost] credits is pasted by someone whose app remembers [remembered] credits. */
    private fun paste(cost: Int, remembered: Int) {
        server.cost = cost
        rule.runOnUiThread {
            vm.userCredits = remembered
            vm.updateUrl(LINK)
        }
        rule.waitUntil(5_000) { vm.estimatedCostCredits == cost }
    }

    private fun transcribe() {
        rule.runOnUiThread { vm.startTranscription(data) }
        rule.waitUntil(8_000) { !vm.isLoading && (vm.showNotEnoughCreditsDialog || vm.transcriptionError != null || vm.readySong != null) }
        rule.waitForIdle()
    }

    private fun assertOffered(text: String) {
        assertTrue(rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty())
        // Nothing failed: the link is still there to try again once there are credits
        assertNull(vm.transcriptionError)
        assertFalse(vm.isLoading)
    }

    @Test
    fun tooFewCredits_sayHowManyAreMissing_andOpenTheShop() {
        server.balance = 3
        paste(cost = 5, remembered = 3)
        transcribe()
        assertOffered("requires 5 credits (1 credit = 1 minute), but you only have 3 credits")
        assertEquals("nothing was sent to be transcribed", 0, server.submissions.size)
        rule.onNodeWithText(str(R.string.credits_needed_buy)).performClick()
        rule.runOnIdle {
            assertTrue(vm.showShopDialog)
            assertFalse(vm.showNotEnoughCreditsDialog)
            assertEquals(LINK, vm.videoUrl)
        }
    }

    @Test
    fun creditsBoughtOnAnotherDevice_areAskedFor_beforeAnythingIsRefused() {
        server.balance = 9
        paste(cost = 5, remembered = 3)
        transcribe()
        assertEquals("the server was asked to transcribe", 1, server.submissions.size)
        assertFalse(vm.showNotEnoughCreditsDialog)
        assertEquals(9, vm.userCredits)
    }

    @Test
    fun theServersOwnCost_isTheOneShown() {
        server.balance = 5
        server.submission = 402 to """{"detail": {"message": "Insufficient transcription minutes", "error_code": "insufficient_minutes", "required_minutes": 6}}"""
        paste(cost = 5, remembered = 5)
        transcribe()
        assertOffered("requires 6 credits (1 credit = 1 minute), but you only have 5 credits")
    }

    @Test
    fun creditsSpentOnAnotherDevice_showTheBalanceLeft() {
        server.balance = 1
        server.submission = 402 to """{"detail": {"message": "Insufficient transcription minutes", "error_code": "insufficient_minutes", "required_minutes": 5}}"""
        paste(cost = 5, remembered = 20)
        transcribe()
        assertOffered("requires 5 credits (1 credit = 1 minute), but you only have 1 credit ")
    }

    @Test
    fun aSongAlreadyInTheLibrary_opensWithoutCredits() {
        MidiStorage.saveBytes(data, LINK, VideoMetadata(title = "Song", duration = 60f), LanguageScreens.MIDI)
        server.balance = 0
        paste(cost = 5, remembered = 0)
        transcribe()
        assertFalse(vm.showNotEnoughCreditsDialog)
        assertTrue(vm.readySong != null)
        assertEquals(0, server.submissions.size)
    }

    @Test
    fun aFile_isNotUploadedWithoutTheCredits() {
        server.balance = 2
        server.cost = 4
        val file = File(data.filesDir, "song.mp3").apply { writeBytes(ByteArray(1_000)) }
        rule.runOnUiThread {
            vm.userCredits = 2
            vm.transcriptionSource = TranscriptionSource.File
            vm.selectedMediaFile = SelectedMediaFile(Uri.fromFile(file), "song.mp3", 1_000, 230f)
        }
        transcribe()
        assertOffered("requires 4 credits (1 credit = 1 minute), but you only have 2 credits")
        assertEquals(0, server.submissions.size)
        assertTrue("the file is kept", vm.selectedMediaFile != null)
    }

    @Test
    fun aJobCancelledOnTheServer_endsHereToo() {
        server.balance = 9
        server.submission = ACCEPTED
        server.jobStatus = "cancelled"
        paste(cost = 5, remembered = 9)
        transcribe()
        assertEquals(str(R.string.vm_status_cancelled), vm.transcriptionError)
        assertNull(vm.currentJobId)
        assertFalse(vm.isLoading)
    }

    @Test
    fun aJobQueuedOnlyAfterItWasCancelled_isDeleted() {
        server.balance = 9
        server.submission = ACCEPTED
        // Longer than cancelling waits for the job's id
        server.submissionMs = 13_000
        paste(cost = 5, remembered = 9)
        rule.runOnUiThread { vm.startTranscription(data) }
        rule.waitUntil(5_000) { server.submissions.size == 1 }
        rule.runOnUiThread { vm.cancelTranscription(data) }
        rule.waitUntil(12_000) { !vm.isLoading }
        assertEquals("not yet: the server has not answered", 0, server.deletions.size)
        rule.waitUntil(8_000) { server.deletions.size == 1 }
        assertFalse(vm.isLoading)
        assertNull(vm.currentJobId)
    }

    @Test
    fun aJobCancelledWithoutAConnection_isDeletedOnceThereIsOne() {
        server.balance = 9
        server.submission = ACCEPTED
        paste(cost = 5, remembered = 9)
        rule.runOnUiThread { vm.startTranscription(data) }
        rule.waitUntil(5_000) { vm.currentJobId == JOB }
        server.outages.set(1_000)
        rule.runOnUiThread { vm.cancelTranscription(data) }
        rule.waitUntil(8_000) { !vm.isLoading && server.failures.any { it.startsWith("DELETE") } }
        assertEquals(0, server.deletions.size)
        server.outages.set(0)
        // The background work tries again by itself, after WorkManager's first wait of 30 s
        rule.waitUntil(50_000) { server.deletions.size == 1 }
    }

    @Test
    fun aLostConnection_isWaitedOut() {
        server.balance = 9
        server.submission = ACCEPTED
        server.outages.set(4)
        server.jobStatus = "failed"
        paste(cost = 5, remembered = 9)
        rule.runOnUiThread { vm.startTranscription(data) }
        rule.waitUntil(5_000) { server.failures.isNotEmpty() }
        assertTrue("still waiting for its job", vm.isLoading)
        assertNull(vm.transcriptionError)
        rule.waitUntil(20_000) { vm.transcriptionError != null }
        assertFalse(vm.isLoading)
    }

    @Test
    fun aJobThatFailedWhileTheAppWasClosed_isSaidWhenItIsOpenedAgain() {
        ActiveJobStore.save(data, JOB, LINK)
        server.jobStatus = "failed"
        rule.runOnUiThread { vm.resumeActiveJobIfAny(data) }
        rule.waitUntil(8_000) { vm.transcriptionError != null }
        assertEquals("the link is there to try again", LINK, vm.videoUrl)
        assertNull("said once", ActiveJobStore.load(data))
    }

    private companion object {
        const val JOB = "a-test-job"
        val ACCEPTED = 202 to """{"job_id": "$JOB", "status": "queued", "minutes": 4}"""
        const val LINK = "https://example.invalid/watch"
    }
}
