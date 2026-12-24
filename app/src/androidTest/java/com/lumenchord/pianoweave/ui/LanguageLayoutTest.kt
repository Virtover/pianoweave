package com.lumenchord.pianoweave.ui

import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.util.Log
import android.view.View
import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.viewModelScope
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lumenchord.pianoweave.Language
import com.lumenchord.pianoweave.NoNetwork
import com.lumenchord.pianoweave.api.config.AppConfig
import com.lumenchord.pianoweave.api.VideoMetadata
import com.lumenchord.pianoweave.midi.StoredMidi
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.str
import com.lumenchord.pianoweave.ui.theme.PianoWeaveTheme
import com.lumenchord.pianoweave.ui.viewmodel.PianoWeaveViewModel
import com.lumenchord.pianoweave.ui.viewmodel.ServerStatus
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

/** What a screen is drawn with: made anew for each language, as texts are kept in it. */
internal class Stage(val phone: SmallPhone) {
    val vm = PianoWeaveViewModel().apply {
        // So it is the official server, which sells; no request reaches it (NoNetwork)
        defaultServerUrl = AppConfig.getConfig().baseUrl
        isOfficialServerBilled = false
        supportMeLink = "https://pianoweave.invalid/support"
    }
    val song = song("clair", "https://example.invalid/v#ensemble", LanguageScreens.TITLE)

    /** Signed in on a server that sells credits. */
    fun billed() = vm.apply {
        serverStatus = ServerStatus.ONLINE
        billingProviders = setOf("google_play", "stripe")
        isOfficialServerBilled = true
        userCredits = 1_234
        googleToken = "none"
        googleUserEmail = LanguageScreens.EMAIL
    }

    fun song(name: String, url: String, title: String): StoredMidi {
        val file = File(phone.filesDir, "$name.mid").apply { writeBytes(LanguageScreens.MIDI) }
        return StoredMidi(file, url, VideoMetadata(title = title, author = LanguageScreens.AUTHOR, channel = LanguageScreens.AUTHOR, duration = 312f), addedAt = 1_700_000_000_000)
    }
}

/** A press of the button that says (or is described as) [text], and what shows then is checked too. */
internal class Step(@StringRes val text: Int, vararg val args: Any)

/** [lying]: drawn on the phone's side. [shot]: worth a picture. */
internal class Screen(val name: String, val lying: Boolean = false, val steps: List<Step> = emptyList(), val shot: Boolean = false, val content: @Composable Stage.() -> Unit)

/**
 * The app's screens and dialogs ([LanguageScreens]) in every language on a phone 320 dp wide ([SmallPhone]), in normal
 * and large (1.3) type: no text is cut, no word broken, nothing lies outside its button or over other words
 * ([TextFaults]). All that is wrong is listed together. Made-up data and settings of its own ([TestData]); no request
 * leaves the phone.
 *
 * `-e shots true` keeps pictures of a few screens in the app's external cache (`language_shots`); `-e screens shop,learn`
 * draws only the screens whose names have one of these words (`_` for a space); `-e least 0.8` also lists each text that
 * is under 0.8 of its usual size in normal type, words of a small button on more lines than in English, choices of unlike
 * sizes, and buttons that left the line they share in English; `-e type normal` draws them only in normal type; `-e width 360` lays them
 * out for a phone so wide.
 */
@RunWith(AndroidJUnit4::class)
class LanguageLayoutTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val app = AppSpeaks()
    @get:Rule val offline = NoNetwork()

    private val arguments = InstrumentationRegistry.getArguments()
    private val target = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var data: TestData

    @Before
    fun setUp() {
        data = TestData(target)
        AppConfig.initialize(data)
        rule.mainClock.autoAdvance = false
    }

    @After
    fun tearDown() = data.delete()

    @Test
    fun everyScreenHoldsEveryLanguage() = check(lying = false)

    @Test
    fun thePlayerLyingHoldsEveryLanguage() = check(lying = true)

    /**
     * A small button stays a pill: as high as its design says (not the 48 dp of a finger, see GrowingButton), and with one
     * line of words clearly wider than high in every language.
     */
    @Test
    fun smallButtonsStayPills() {
        turn(lying = false)
        val problems = ArrayList<String>()
        // On this screen the button that says this is so high in English at normal size: the design's own heights
        val buttons = listOf(
            Triple("app settings", R.string.comp_account_sign_in, 30), Triple("app settings signed in", R.string.comp_account_switch, 30),
            Triple("app settings signed in", R.string.comp_signout_button, 30), Triple("cancel Transcription", R.string.cancel_job, 46),
            Triple("cancel Transcription", R.string.cancel_keep_transcribing, 46), Triple("discard recording", R.string.discard_action, 46),
            Triple("credits needed", R.string.common_cancel, 46), Triple("overlap Transcription false", R.string.common_cancel, 46),
            Triple("terms", R.string.common_cancel, 46), Triple("learn working", R.string.common_cancel, 48),
            Triple("learn recording", R.string.source_stop, 44), Triple("library empty", R.string.storage_import, 36),
            Triple("shop plans", R.string.shop_tab_plans, 40), Triple("shop plans", R.string.shop_tab_packs, 40)
        )
        for ((name, shown) in buttons.groupBy { it.first }) for (language in Language.entries) {
            draw(LanguageScreens.all().first { !it.lying && it.name == name }, language, 1f, null)
            for ((_, text, height) in shown) {
                val words = str(text)
                val button = rule.onAllNodes(hasText(words) and hasClickAction()).fetchSemanticsNodes().first()
                // Painted as large as it is laid out; its touch area is larger
                val (w, h) = with(button.layoutInfo.density) { button.size.width.toDp().value to button.size.height.toDp().value }
                val at = "${language.tag} $name \"$words\": %.0f x %.0f dp".format(w, h)
                Log.i(TAG, at)
                if (language == Language.ENGLISH && abs(h - height) > 0.7f) problems += "$at, not $height high"
                if (h < height + 1 && w < 1.4f * h) problems += "$at, no pill"
            }
        }
        // The shop's two tabs are one switch, however many lines each one's words need
        for (language in Language.entries) {
            draw(LanguageScreens.all().first { !it.lying && it.name == "shop plans" }, language, 1.3f, null)
            val (plans, packs) = listOf(R.string.shop_tab_plans, R.string.shop_tab_packs)
                .map { rule.onAllNodes(hasText(str(it)) and hasClickAction()).fetchSemanticsNodes().first().size.height }
            if (abs(plans - packs) > 1) problems += "${language.tag} shop tabs: $plans and $packs px high"
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    /** Every language can be reached where only a few fit. */
    @Test
    fun theLanguagesScrollOnALowScreen() {
        turn(lying = true)
        draw(LanguageScreens.all().first { it.lying && it.name == "languages system" }, Language.POLISH, 1.3f, null)
        rule.mainClock.autoAdvance = true
        val list = rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
        assertTrue("it scrolls", list.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].maxValue() > 0f)
        val screen = rule.activity.windowManager.currentWindowMetrics.bounds.height()
        for (language in Language.entries) {
            val name = rule.onNode(languageRow(language.endonym))
            name.performScrollTo()
            val at = name.fetchSemanticsNode()
            assertTrue("${language.endonym} in sight", at.boundsInRoot.height > 0f && at.positionInWindow.y + at.size.height <= screen)
        }
    }

    /** The places of the English texts, by step, for [movedUnder]. */
    private val englishPlaces = HashMap<String, Map<String, Triple<Boolean, Rect, String>>>()

    /** Buttons that stand beside a text in English, but above or under it here. */
    private fun movedUnder(step: String, language: Language, here: Map<String, Triple<Boolean, Rect, String>>, dp: Float): List<TextFault> {
        if (language == Language.ENGLISH) { englishPlaces[step] = here; return emptyList() }
        val english = englishPlaces[step] ?: return emptyList()
        fun near(a: String, b: String) = a.split('.').zip(b.split('.')).takeWhile { it.first == it.second }.size >= minOf(a.count { it == '.' }, b.count { it == '.' }) - 3
        return english.filter { it.value.first && it.key in here }.mapNotNull { (at, button) ->
            val beside = english.filter { (k, t) -> k != at && k in here && near(k, at) && abs(t.second.center.y - button.second.center.y) < 6 * dp }.keys
            beside.firstOrNull { abs(here.getValue(it).second.center.y - here.getValue(at).second.center.y) > 16 * dp }
                ?.let { TextFault(at, "left its line", here.getValue(at).third, "beside \"${here.getValue(it).third}\" in English") }
        }
    }

    private fun settle() = repeat(3) {
        rule.mainClock.advanceTimeBy(700)
        rule.waitForIdle()
    }

    /** Draws [screen] and gives the faults of each of its steps. */
    private fun draw(screen: Screen, language: Language, scale: Float, shots: File?): List<Pair<String, TextFault>> {
        app.speak(language)
        lateinit var stage: Stage
        lateinit var view: ComposeView
        rule.runOnUiThread {
            val activity = rule.activity
            stage = Stage(SmallPhone(activity, scale, data))
            view = ComposeView(stage.phone).apply {
                id = View.generateViewId()
                setContent {
                    PianoWeaveTheme { Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { screen.content(stage) } }
                }
            }
            activity.setContentView(view)
        }
        // Drawn first when the window next does
        val until = System.currentTimeMillis() + 3_000
        while (rule.runOnUiThread { view.childCount } == 0 && System.currentTimeMillis() < until) Thread.sleep(20)
        val found = ArrayList<Pair<String, TextFault>>()
        fun look(step: String) {
            settle()
            val dp = stage.phone.resources.displayMetrics.density
            val oneLine = ONE_LINE.map { str(it) }.toSet()
            // Large type may shrink more: it is still larger than normal
            val leastShare = if (scale > 1f) 0f else arguments.getString("least")?.toFloat() ?: 0f
            var count = 0
            rule.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes(atLeastOneRootRequired = false).forEachIndexed { i, root ->
                val faults = rule.runOnUiThread { TextFaults(root, "$i", dp, oneLine, leastShare).run {
                    find().also { count += this.count } + if (leastShare > 0f) movedUnder("$step $i", language, places, dp) else emptyList()
                } }
                faults.mapTo(found) { step to it }
            }
            assertTrue("nothing drawn", count > 0)
        }
        try {
            look("")
            if (shots != null && (screen.shot || arguments.getString("screens") != null)) shoot(File(shots, "${screen.name}${if (screen.lying) " lying" else ""} ${language.tag}.png".replace(' ', '_')))
            for ((i, step) in screen.steps.withIndex()) {
                val name = "${i + 1} ${target.resources.getResourceEntryName(step.text)}"
                try {
                    press(step)
                } catch (e: Throwable) {
                    throw AssertionError("at $name: ${e.message?.lineSequence()?.first()}")
                }
                look(name)
            }
        } finally {
            stage.vm.viewModelScope.cancel()
        }
        return found
    }

    /** Pressed by its semantics, wherever it is scrolled to: Compose's own way prints the whole tree when a button is missing, for minutes. */
    private fun press(step: Step) {
        val words = str(step.text, *step.args)
        val button = rule.onAllNodes((hasText(words, ignoreCase = true) or hasContentDescription(words)) and hasClickAction())
            .fetchSemanticsNodes(atLeastOneRootRequired = false).firstOrNull() ?: throw AssertionError("no button \"$words\"")
        rule.runOnUiThread { button.config[SemanticsActions.OnClick].action?.invoke() }
        rule.mainClock.advanceTimeBy(500)
    }

    private fun shoot(file: File) {
        Thread.sleep(700) // Windows fade in and out in real time, whatever the clock of the test says.
        val picture = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return
        file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun turn(lying: Boolean) {
        rule.runOnUiThread { rule.activity.requestedOrientation = if (lying) ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
        fun isLying() = rule.runOnUiThread { rule.activity.windowManager.currentWindowMetrics.bounds.let { it.width() > it.height() } }
        val until = System.currentTimeMillis() + 5_000
        while (isLying() != lying && System.currentTimeMillis() < until) Thread.sleep(100)
        assertTrue("the screen turns", isLying() == lying)
        Thread.sleep(500)
    }

    private fun check(lying: Boolean) {
        val only = arguments.getString("screens")?.replace('_', ' ')?.split(',')
        val shots = if (arguments.getString("shots") == "true") File(target.externalCacheDir, "language_shots").apply { mkdirs() } else null
        val problems = ArrayList<String>()
        turn(lying)
        screens@ for (screen in LanguageScreens.all().filter { it.lying == lying && (only == null || only.any(it.name::contains)) }) for (scale in if (arguments.getString("type") == "normal") listOf(1f) else listOf(1f, 1.3f)) {
            // What English does too at the same place is said once
            val english = HashSet<String>()
            Log.i(TAG, "${screen.name} x$scale")
            for (language in Language.entries) {
                val on = "${language.tag} x$scale ${screen.name}"
                val faults = try {
                    draw(screen, language, scale, shots.takeIf { scale > 1f || arguments.getString("type") == "normal" })
                } catch (e: Throwable) {
                    Log.w(TAG, "$on failed", e)
                    problems += "$on: ${e.javaClass.simpleName} ${e.message?.take(300)}"
                    // Nothing draws again after a crash while drawing
                    if (e !is AssertionError) break@screens
                    continue
                }
                for ((step, fault) in faults) {
                    if (LanguageScreens.isWrittenByUsers(fault.text)) continue
                    val key = "$step ${fault.place} ${fault.what}"
                    if (language == Language.ENGLISH) english += key else if (key in english && fault.what != "shrunk") continue
                    problems += "$on $step: ${fault.what} \"${fault.text}\" ${fault.detail}"
                    Log.w(TAG, problems.last())
                }
            }
        }
        assertTrue("${problems.size} faults:\n" + problems.joinToString("\n"), problems.isEmpty())
    }

    private companion object {
        const val TAG = "LanguageLayoutTest"

        /** The transcription card's title and its empty link field: on one line in every language, also in large type. */
        val ONE_LINE = listOf(
            R.string.input_title, R.string.input_hint_video, R.string.input_hint_video_wide, R.string.input_hint_cover, R.string.input_hint_cover_wide
        )
    }
}
