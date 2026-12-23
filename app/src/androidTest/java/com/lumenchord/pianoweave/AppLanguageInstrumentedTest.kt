package com.lumenchord.pianoweave

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Bitmap
import android.text.format.DateFormat
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lumenchord.pianoweave.sheet.ChartText
import com.lumenchord.pianoweave.ui.languageRow
import com.lumenchord.pianoweave.util.AppPrefs
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Currency
import java.util.Date
import java.util.Locale

/**
 * The app's words, numbers and dates are in the phone's language if the app has it, else in English, or in the one chosen
 * in its settings, while the phone's region (the currency) and its clock stay its own: in a process just started, after
 * the screen was made again, and after the choice. The language chosen before the test is put back.
 */
@RunWith(AndroidJUnit4::class)
class AppLanguageInstrumentedTest {
    /** Before any screen opens: the app's own start would ask the server. */
    @get:Rule val offline = NoNetwork()

    @get:Rule val rule = createEmptyComposeRule()

    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as PianoWeaveApp
    private val phones = Resources.getSystem().configuration.locales.let { all -> (0 until all.size()).map(all::get) }
    /** The settings the test changes: the language, and what a sync without a network leaves. */
    private val touched = listOf(AppPrefs.LANGUAGE, AppPrefs.HAS_CLOUD_SYNC_ERROR, AppPrefs.CLOUD_SYNC_ERROR)
    private lateinit var before: Map<String, Any?>

    /** A word, "1.5" and a date as each language writes them. */
    private val written = mapOf(
        Language.ENGLISH to Triple("Done", "1.5", "Dec 16, 2026"),
        Language.POLISH to Triple("Gotowe", "1,5", "16 gru 2026"),
        Language.GERMAN to Triple("Fertig", "1,5", "16.12.2026"),
        Language.SPANISH to Triple(null, "1,5", "16 dic 2026"),
        Language.FRENCH to Triple(null, "1,5", "16 déc. 2026"),
        Language.PORTUGUESE to Triple(null, "1,5", "16 de dez. de 2026")
    )

    @Before
    fun remember() {
        val settings = AppPrefs.get(app).all
        before = touched.associateWith(settings::get)
    }

    @After
    fun putBack() = InstrumentationRegistry.getInstrumentation().runOnMainSync {
        AppPrefs.get(app).edit().apply {
            for ((key, value) in before) when (value) {
                is Boolean -> putBoolean(key, value)
                is String -> putString(key, value)
                else -> remove(key)
            }
        }.commit()
        app.applyLanguage()
    }

    private fun check(language: Language, context: Context, on: String) {
        val (word, number, date) = written.getValue(language)
        val at = "$on, ${language.tag}"
        assertEquals("$at: spoken", language, AppLanguage.current)
        assertEquals("$at: resources", language.locale.language, context.resources.configuration.locales[0].language)
        assertEquals("$at: the same words by both ways", context.getString(R.string.common_done), str(R.string.common_done))
        if (word != null) assertEquals("$at: words", word, str(R.string.common_done))
        assertEquals("$at: numbers", number, "%.1f".format(1.5))
        assertEquals("$at: dates", "Piano Weave · $date", ChartText.madeBy(context, Date(1_797_422_400_000)))
        // The phone's own things stay
        val phone = phones[0]
        assertEquals("$at: the phone's own locale", phone, AppLanguage.phone())
        assertEquals("$at: the region's currency", Currency.getInstance(Locale.Builder().setRegion(phone.country).build()), Currency.getInstance(AppLanguage.phone()))
        // What a context that nothing changed says
        val plain = InstrumentationRegistry.getInstrumentation().context.createConfigurationContext(Configuration().apply { setLocale(phone) })
        assertEquals("$at: the phone's clock", DateFormat.is24HourFormat(plain), AppLanguage.is24Hour(context))
    }

    /** Checks [language] on a screen just opened, made again, and in the app's own context. */
    private fun checkScreen(language: Language) {
        ActivityScenario.launch(MainActivity::class.java as Class<out Activity>).use { screen ->
            screen.onActivity { check(language, it, "opened") }
            screen.recreate()
            screen.onActivity {
                check(language, it, "made again")
                check(language, it.applicationContext, "the app then")
            }
        }
    }

    /** What a new process does first, with nothing left of the one before but what was written down. */
    private fun startAgain() = InstrumentationRegistry.getInstrumentation().runOnMainSync {
        AppLanguage.current = Language.ENGLISH
        Locale.setDefault(Locale.Category.FORMAT, phones[0])
        app.applyLanguage()
    }

    private fun choose(language: Language?) = InstrumentationRegistry.getInstrumentation().runOnMainSync { AppLanguage.choose(app, language) }

    @Test
    fun thePhonesLanguageOrEnglish() {
        choose(null)
        startAgain()
        // Worked out here once more, not taken from the app
        val expected = phones.firstNotNullOfOrNull { phone -> Language.entries.firstOrNull { it.locale.language == phone.language } } ?: Language.ENGLISH
        assertEquals("nothing is chosen", null, AppLanguage.chosen)
        assertEquals("what the settings name", expected, AppLanguage.ofPhone())
        check(expected, app, "started")
        checkScreen(expected)
    }

    @Test
    fun theLanguageChosenStays() {
        for (language in Language.entries) {
            choose(language)
            check(language, app, "chosen")
            startAgain()
            assertEquals("kept", language, AppLanguage.chosen)
            check(language, app, "started")
            checkScreen(language)
        }
        // Following the phone again leaves nothing of the choice
        choose(null)
        startAgain()
        assertEquals(null, AppLanguage.chosen)
        assertEquals(AppLanguage.ofPhone(), AppLanguage.current)
    }

    @Test
    fun anOpenScreenFollowsTheChoice() {
        choose(Language.ENGLISH)
        ActivityScenario.launch(MainActivity::class.java as Class<out Activity>).use { screen ->
            for (language in listOf(Language.GERMAN, Language.FRENCH)) {
                // As the settings do it
                screen.onActivity {
                    AppLanguage.choose(it, language)
                    it.recreate()
                }
                screen.moveToState(Lifecycle.State.RESUMED)
                screen.onActivity { check(language, it, "chosen while open") }
            }
        }
    }


    /** How far down the open settings are, in [language]. */
    private fun settingsAt(language: Language): Float {
        rule.waitUntil(15_000) {
            AppLanguage.current == language && rule.onAllNodes(hasText(str(R.string.comp_settings_title))).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() &&
                rule.onAllNodes(hasContentDescription(str(R.string.language_title))).fetchSemanticsNodes(atLeastOneRootRequired = false).size == 1
        }
        return rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange) and hasAnyDescendant(hasContentDescription(str(R.string.language_title))))
            .fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
    }

    /** `-e shots true` keeps a picture of the open choice. */
    private fun chooseInDialog(name: String, picture: String) {
        rule.onNodeWithContentDescription(str(R.string.language_title)).performScrollTo().performClick()
        rule.onNode(languageRow(name)).assertExists()
        if (InstrumentationRegistry.getArguments().getString("shots") == "true") {
            Thread.sleep(700)
            File(app.externalCacheDir, "language_shots").apply { mkdirs() }.resolve(picture).outputStream().use {
                InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
        rule.onNode(languageRow(name)).performScrollTo().performClick()
    }

    @Test
    fun theSettingsStayOpenInTheLanguageChosenInThem() {
        choose(Language.ENGLISH)
        ActivityScenario.launch(MainActivity::class.java as Class<out Activity>).use {
            rule.onNodeWithContentDescription(str(R.string.comp_nav_open_settings)).performClick()
            settingsAt(Language.ENGLISH)
            // A little, so the row, near the top, stays in sight
            rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange) and hasAnyDescendant(hasContentDescription(str(R.string.language_title))))
                .performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 90f) }
            rule.waitForIdle()
            val before = settingsAt(Language.ENGLISH)
            assertTrue("scrolled down", before > 0f)

            chooseInDialog(Language.POLISH.endonym, "lang_en.png")
            assertEquals("still there", before, settingsAt(Language.POLISH), 2f)
            assertEquals(Language.POLISH, AppLanguage.chosen)
            rule.onNodeWithText("Ustawienia").assertExists()

            chooseInDialog(str(R.string.language_system), "lang_pl.png")
            settingsAt(AppLanguage.ofPhone())
            rule.waitUntil(5_000) { AppLanguage.chosen == null }
            rule.onNodeWithText(str(R.string.language_system)).assertExists()
        }
    }
}
