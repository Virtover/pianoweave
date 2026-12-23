package com.lumenchord.pianoweave.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lumenchord.pianoweave.Language
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.api.VideoMetadata
import com.lumenchord.pianoweave.midi.MidiVariants
import com.lumenchord.pianoweave.midi.StoredMidi
import com.lumenchord.pianoweave.str
import com.lumenchord.pianoweave.ui.screens.pianoroll.settings.DifficultySection
import com.lumenchord.pianoweave.ui.screens.pianoroll.settings.difficultyHint
import com.lumenchord.pianoweave.ui.screens.pianoroll.settings.rawExplanation
import com.lumenchord.pianoweave.ui.viewmodel.PianoWeaveViewModel
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Raw's explanation and its info icon: only while Raw is the level chosen, though the song always has it. */
@RunWith(AndroidJUnit4::class)
class DifficultySectionInstrumentedTest {
    @get:Rule val rule = createComposeRule()
    @get:Rule val app = AppSpeaks()

    private val data = TestData(InstrumentationRegistry.getInstrumentation().targetContext)
    private lateinit var vm: PianoWeaveViewModel

    @Before
    fun setUp() {
        app.speak(Language.ENGLISH)
        val song = StoredMidi(File(data.filesDir, "song.mid").apply { writeBytes(LanguageScreens.MIDI) }, "https://example.invalid/v#ensemble", VideoMetadata(title = "Song", duration = 60f), addedAt = 1)
        vm = PianoWeaveViewModel().apply {
            songVariants = listOf(MidiVariants.EASY, MidiVariants.FULL, MidiVariants.RAW)
            selectedVariant = MidiVariants.EASY
        }
        rule.setContent { app.Words { DifficultySection(vm, song, data) } }
    }

    @After
    fun tearDown() = data.delete()

    /** The hint with the icon beside it, which opens the explanation. */
    private val info by lazy {
        val label = str(R.string.roll_difficulty_explain, MidiVariants.label(MidiVariants.RAW))
        SemanticsMatcher("says $label") { it.config.getOrNull(SemanticsActions.OnClick)?.label == label }
    }

    private fun choose(level: String) {
        rule.onNodeWithContentDescription(str(R.string.roll_difficulty)).performClick()
        rule.onNodeWithText(difficultyHint(level), substring = true).performClick()
        rule.waitForIdle()
    }

    private fun assertNoRaw(level: String) {
        rule.onNodeWithText(difficultyHint(level)).assertIsDisplayed()
        rule.onNode(info).assertDoesNotExist()
        rule.onNodeWithText(difficultyHint(MidiVariants.RAW)).assertDoesNotExist()
        rule.onNodeWithText(rawExplanation(withDrums = false)).assertDoesNotExist()
    }

    @Test
    fun rawIsExplainedOnlyWhileChosen() {
        assertNoRaw(MidiVariants.EASY)
        rule.runOnIdle { vm.selectedVariant = MidiVariants.FULL }
        assertNoRaw(MidiVariants.FULL)

        rule.runOnIdle { vm.selectedVariant = MidiVariants.RAW }
        rule.onNodeWithText(difficultyHint(MidiVariants.RAW)).assertIsDisplayed()
        rule.onNode(info).performClick()
        rule.waitForIdle()
        rule.onNodeWithText(rawExplanation(vm.includeDrumNotes)).assertIsDisplayed()

        choose(MidiVariants.FULL)
        assertNoRaw(MidiVariants.FULL)
    }
}
