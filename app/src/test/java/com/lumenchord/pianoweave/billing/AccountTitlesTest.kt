package com.lumenchord.pianoweave.billing

import com.lumenchord.pianoweave.AppTextRule
import com.google.gson.Gson
import com.lumenchord.pianoweave.api.UserBalanceResponse
import com.lumenchord.pianoweave.ui.screens.learn.videoMinutesText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AccountTitlesTest {
    @get:Rule val text = AppTextRule()


    @Test
    fun emptyAnswerIsNoTitle() {
        assertNull(AccountTitle.of(null, null, null))
        assertNull(AccountTitle.of("  ", "", false))
        assertNull(Gson().fromJson("{}", AccountTitleResponse::class.java).toTitle())
    }

    @Test
    fun unlimitedWithoutTitleIsATitle() {
        val t = AccountTitle.of(null, null, true)!!
        assertNull(t.title)
        assertTrue(t.unlimited)
    }

    @Test
    fun answerIsParsed() {
        val json = """{"title":" Founding pianist ","title_reason":"Here from day one","granted_unlimited":true}"""
        val t = Gson().fromJson(json, AccountTitleResponse::class.java).toTitle()
        assertEquals(AccountTitle("Founding pianist", "Here from day one", true), t)
    }

    @Test
    fun balanceCarriesTheTitle() {
        val json = """{"user_id":"u","minutes":3,"title":"Friend","granted_unlimited":false}"""
        val b = Gson().fromJson(json, UserBalanceResponse::class.java)
        assertEquals(AccountTitle("Friend", null, false), AccountTitle.of(b.title, b.titleReason, b.grantedUnlimited))
        val old = Gson().fromJson("""{"user_id":"u","minutes":3}""", UserBalanceResponse::class.java)
        assertNull(old.grantedUnlimited)
    }

    @Test
    fun rememberedTitleShowsOnlyToItsAccount() {
        val r = RememberedAccountTitle.after("A@example.com", AccountTitle("Friend", null, false))!!
        assertEquals("Friend", r.shownTo("a@example.com")?.title)
        assertNull(r.shownTo("b@example.com"))
        assertNull(r.shownTo(""))
    }

    @Test
    fun rememberedTitleSurvivesARestart() {
        val r = RememberedAccountTitle.after("a@example.com", AccountTitle("Friend", "Kind words", true))!!
        val back = RememberedAccountTitle.fromJson(r.toJson())
        assertEquals(AccountTitle("Friend", "Kind words", true), back?.shownTo("a@example.com"))
        assertNull(RememberedAccountTitle.fromJson("not json"))
        assertNull(RememberedAccountTitle.fromJson("""{"title":"No owner"}"""))
        assertNull(RememberedAccountTitle.fromJson(null))
    }

    @Test
    fun emptyAnswerClearsAndAnotherAccountReplaces() {
        assertNull(RememberedAccountTitle.after("a@example.com", null))
        assertNull(RememberedAccountTitle.after("", AccountTitle("Friend", null, false)))
        val b = RememberedAccountTitle.after("b@example.com", AccountTitle("Patron", null, false))!!
        assertNull(b.shownTo("a@example.com"))
        assertEquals("Patron", b.shownTo("b@example.com")?.title)
    }

    @Test
    fun videoMinutesAreSaidPlainly() {
        assertEquals("45 minutes", videoMinutesText(45f))
        assertEquals("1 minute", videoMinutesText(1f))
        assertEquals("1.5 minutes", videoMinutesText(1.5f))
        assertFalse(videoMinutesText(90f).contains("."))
    }
}
