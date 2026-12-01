package com.lumenchord.pianoweave.billing

import com.lumenchord.pianoweave.api.CheckoutResponse
import com.lumenchord.pianoweave.api.CheckoutStatusResponse
import com.lumenchord.pianoweave.api.httpError
import com.lumenchord.pianoweave.util.FakePrefs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

private const val SERVER = "https://s.example/"
private const val PAGE = "https://checkout.stripe.com/c/pay/cs_1"
private const val HOUR = 3_600_000L

/** Payments through crashes, lost answers, other accounts and time. */
class CheckoutsTest {

    private val prefs = FakePrefs()
    private var now = 1_000_000_000_000L
    private var ids = 0
    private val store = PendingCheckoutStore(prefs) { now }

    private var onCheckout: (PendingCheckout) -> CheckoutResponse = { CheckoutResponse("cs_1", PAGE) }
    private var onStatus: (PendingCheckout) -> CheckoutStatusResponse = { CheckoutStatusResponse("open") }
    private val sentIds = mutableListOf<String>()

    private val server = object : CheckoutServer {
        override suspend fun checkout(entry: PendingCheckout): CheckoutResponse {
            sentIds += entry.requestId
            return onCheckout(entry)
        }
        override suspend fun status(entry: PendingCheckout) = onStatus(entry)
    }

    /** A new process over the same preferences. */
    private fun checkouts() = Checkouts(PendingCheckoutStore(prefs) { now }, server, { now }, { "id-${++ids}" })

    private fun start(product: String = "credits_100", account: String = "a", currency: String? = null) = runBlocking {
        checkouts().start(product, isPlan = false, serverUrl = SERVER, account = account, currency = currency)
    }

    private fun check() = runBlocking { checkouts().check(store.all().single()) }

    @Test
    fun theRequestIdIsStoredBeforeTheServerIsAsked() {
        onCheckout = { entry ->
            assertEquals(listOf(entry), store.all())
            CheckoutResponse("cs_1", PAGE)
        }
        assertEquals(CheckoutStart.Open(PAGE), start())
        assertEquals("cs_1", store.all().single().sessionId)
    }

    @Test
    fun aRetryAfterALostAnswerOrACrashRepeatsTheRequestId() {
        onCheckout = { throw IOException("connection lost") }
        assertTrue(start() is CheckoutStart.Failed)
        onCheckout = { CheckoutResponse("cs_1", PAGE) }
        assertEquals(CheckoutStart.Open(PAGE), start())
        assertEquals(listOf("id-1", "id-1"), sentIds)
    }

    private val expiredRequest = """{"detail":{"message":"m","error_code":"request_expired"}}"""

    @Test
    fun anExpiredRequestIsReplacedOnceItsPageIsClosed() {
        assertEquals(CheckoutStart.Open(PAGE), start())
        var closed = false
        onCheckout = { entry ->
            if (entry.requestId == "id-1") { closed = true; throw httpError(409, expiredRequest) }
            CheckoutResponse("cs_2", PAGE)
        }
        onStatus = { CheckoutStatusResponse(if (closed) "expired" else "open") }
        assertEquals(CheckoutStart.Open(PAGE), start())
        assertEquals(listOf("id-1", "id-1", "id-2"), sentIds)
        assertEquals("cs_2", store.all().single().sessionId)
    }

    @Test
    fun anExpiredRequestPaidJustBeforeIsNotBoughtAgain() {
        start()
        var asked = 0
        onCheckout = { throw httpError(409, expiredRequest) }
        onStatus = { CheckoutStatusResponse(if (asked++ == 0) "open" else "paid") }
        assertTrue(start() is CheckoutStart.AlreadyPaid)
        assertEquals(listOf("id-1", "id-1"), sentIds)
    }

    @Test
    fun aServerThatAlwaysSaysExpiredIsAskedTwice() {
        onCheckout = { throw httpError(409, expiredRequest) }
        assertTrue(start() is CheckoutStart.Failed)
        assertEquals(listOf("id-1", "id-2"), sentIds)
        assertTrue(store.all().isEmpty())
    }

    @Test
    fun busyAndFailingServersKeepTheRequestIdAndRefusalsDropIt() {
        for (code in listOf(401, 429, 500, 502, 503)) {
            onCheckout = { throw httpError(code, "") }
            assertTrue(start() is CheckoutStart.Failed)
            assertEquals("$code", 1, store.all().size)
        }
        assertEquals(setOf("id-1"), sentIds.toSet())
        onCheckout = { throw httpError(409, """{"detail": {"error_code": "subscription_elsewhere"}}""") }
        assertTrue(start() is CheckoutStart.Failed)
        assertTrue(store.all().isEmpty())
    }

    @Test
    fun aVeryOldUnansweredRequestIsNotRepeated() {
        onCheckout = { throw IOException() }
        start()
        now += 23 * HOUR
        start()
        assertEquals(listOf("id-1", "id-2"), sentIds)
    }

    @Test
    fun anOpenSessionIsReopenedRatherThanMadeTwice() {
        start()
        assertEquals(CheckoutStart.Open(PAGE), start())
        assertEquals(listOf("id-1", "id-1"), sentIds)
        assertEquals(1, store.all().size)
    }

    @Test
    fun aPaidOrProcessingPaymentIsNeverPaidAgain() {
        start()
        onStatus = { CheckoutStatusResponse("processing") }
        assertEquals(CheckoutStart.Processing, start())
        onStatus = { CheckoutStatusResponse("paid", 100) }
        assertTrue(start() is CheckoutStart.AlreadyPaid)
        assertTrue(store.all().isEmpty())
        assertEquals(1, sentIds.size)
    }

    @Test
    fun anExpiredSessionIsReplacedByANewRequest() {
        start()
        onStatus = { CheckoutStatusResponse("expired") }
        assertEquals(CheckoutStart.Open(PAGE), start())
        assertEquals(listOf("id-1", "id-2"), sentIds)
    }

    @Test
    fun withoutAnAnswerAboutTheEarlierPaymentNothingIsStarted() {
        start()
        onStatus = { throw IOException() }
        assertTrue(start() is CheckoutStart.Failed)
        assertEquals(1, sentIds.size)
        assertEquals(1, store.all().size)
    }

    @Test
    fun anotherProductOrAccountIsItsOwnPayment() {
        start()
        start(product = "credits_500")
        start(account = "b")
        assertEquals(listOf("id-1", "id-2", "id-3"), sentIds)
        assertEquals(2, store.of(SERVER, "a").size)
        assertEquals(1, store.of(SERVER, "b").size)
        assertTrue(store.of("https://other.example/", "a").isEmpty())
    }

    @Test
    fun theCurrencyIsPartOfTheRequest() {
        val sent = mutableListOf<String?>()
        onCheckout = { entry -> sent += entry.currency; throw IOException("connection lost") }
        start(currency = "eur")
        // A retry repeats the same request in the same currency
        start(currency = "eur")
        assertEquals("eur", store.all().single().currency)
        // The region's currency changed meanwhile: another request, never the old id in a new currency
        start(currency = "pln")
        assertEquals(listOf("id-1", "id-1", "id-2"), sentIds)
        assertEquals(listOf("eur", "eur", "pln"), sent)
        assertEquals(setOf("eur", "pln"), store.all().map { it.currency }.toSet())
    }

    @Test
    fun entriesOfOlderBuildsLoadWithoutACurrency() {
        prefs.edit().putString(
            "pending_checkouts",
            """[{"requestId":"old","productId":"credits_100","isPlan":false,"serverUrl":"$SERVER","account":"a","createdAt":$now,"sessionId":"cs_0"}]"""
        ).commit()
        val old = store.all().single()
        assertNull(old.currency)
        assertEquals(old, store.find("credits_100", SERVER, "a"))
        assertNull(store.find("credits_100", SERVER, "a", "eur"))
    }

    @Test
    fun aPageElsewhereIsNotOpened() {
        for (bad in listOf(CheckoutResponse("cs_1", "https://evil.example/"), CheckoutResponse("cs_1", null), CheckoutResponse(null, PAGE))) {
            onCheckout = { bad }
            assertEquals(CheckoutStart.UntrustedPage, start())
            assertTrue(store.all().isEmpty())
        }
    }

    @Test
    fun onlyTheServersWordEndsAPayment() {
        start()
        for (status in listOf("open", "processing", "something_new", null)) {
            onStatus = { CheckoutStatusResponse(status) }
            assertEquals(CheckoutCheck.Waiting(processing = status == "processing"), check())
        }
        for (e in listOf(IOException(), httpError(401, ""), httpError(429, ""), httpError(503, ""), httpError(404, "<html>proxy</html>"))) {
            onStatus = { throw e }
            assertTrue(check() is CheckoutCheck.NoAnswer)
        }
        assertEquals(1, store.all().size)
        onStatus = { CheckoutStatusResponse("paid", 100) }
        assertTrue(check() is CheckoutCheck.Paid)
        assertTrue(store.all().isEmpty())
    }

    @Test
    fun unknownAndExpiredPaymentsAreForgotten() {
        start()
        onStatus = { throw httpError(404, """{"detail": "Unknown session"}""") }
        assertEquals(CheckoutCheck.Gone, check())
        start()
        onStatus = { CheckoutStatusResponse("expired") }
        assertEquals(CheckoutCheck.Gone, check())
        assertTrue(store.all().isEmpty())
    }

    @Test
    fun anotherAccountsTokenLeavesThePaymentForItsOwner() {
        start()
        onStatus = { throw OtherAccountException() }
        assertEquals(CheckoutCheck.OtherAccount, check())
        assertEquals(1, store.all().size)
    }

    @Test
    fun paymentsAreFollowedForThreeDaysAtMost() {
        start()
        now += 72 * HOUR
        assertEquals(1, store.all().size)
        now += 1
        assertTrue(store.all().isEmpty())
        assertNull(store.find("credits_100", SERVER, "a"))
    }

    @Test
    fun theStoreIsBoundedAndSurvivesUnreadableEntries() {
        repeat(30) { start(product = "p$it") }
        assertEquals(20, store.all().size)
        assertNotNull(store.find("p29", SERVER, "a"))
        for (bad in listOf("not json", "null", "{}", """[null, {"a": "renamed"}]""")) {
            prefs.values["pending_checkouts"] = bad
            assertTrue(bad, store.all().isEmpty())
        }
        assertEquals(CheckoutStart.Open(PAGE), start())
        assertFalse(store.all().isEmpty())
    }
}
