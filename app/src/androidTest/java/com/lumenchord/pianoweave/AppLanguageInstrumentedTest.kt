package com.lumenchord.pianoweave

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.text.format.DateFormat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lumenchord.pianoweave.sheet.ChartText
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Currency
import java.util.Date
import java.util.Locale

/**
 * English words and numbers on this device, whatever its language, while its region (the currency) and its clock stay its
 * own: in a process just started, and after its screen was made again.
 */
@RunWith(AndroidJUnit4::class)
class AppLanguageInstrumentedTest {
    private val phone: Locale = Resources.getSystem().configuration.locales[0]

    private fun check(context: Context, on: String) {
        assertEquals("$on: words", "en", context.resources.configuration.locales[0].language)
        assertEquals("$on: numbers", "1.5", "%.1f".format(1.5))
        assertEquals("$on: dates", "Piano Weave · Dec 16, 2026", ChartText.madeBy(context, Date(1_797_422_400_000)))
        assertEquals("$on: the phone's own locale", phone, AppLanguage.phone())
        assertEquals("$on: the region's currency", Currency.getInstance(Locale.Builder().setRegion(phone.country).build()), Currency.getInstance(AppLanguage.phone()))
        // What a context that nothing changed says
        val plain = InstrumentationRegistry.getInstrumentation().context.createConfigurationContext(Configuration().apply { setLocale(phone) })
        assertEquals("$on: the phone's clock", DateFormat.is24HourFormat(plain), AppLanguage.is24Hour(context))
    }

    @Test
    fun englishWithThePhonesRegionAndClock() {
        check(InstrumentationRegistry.getInstrumentation().targetContext.applicationContext, "started")
        ActivityScenario.launch(MainActivity::class.java as Class<out Activity>).use { screen ->
            screen.onActivity { check(it, "opened") }
            screen.recreate()
            screen.onActivity { check(it, "made again"); check(it.applicationContext, "the app then") }
        }
    }
}
