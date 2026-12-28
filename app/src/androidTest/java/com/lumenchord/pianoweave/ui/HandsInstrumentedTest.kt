package com.lumenchord.pianoweave.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumenchord.pianoweave.Language
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.api.VideoMetadata
import com.lumenchord.pianoweave.midi.HandChoice
import com.lumenchord.pianoweave.midi.MidiNoteEvent
import com.lumenchord.pianoweave.midi.MidiStorage
import com.lumenchord.pianoweave.str
import com.lumenchord.pianoweave.ui.screens.ModernPianoPlayerContent
import com.lumenchord.pianoweave.ui.theme.PianoWeaveTheme
import com.lumenchord.pianoweave.ui.viewmodel.PianoWeaveViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** One hand practised alone: wait mode stops only at its notes and names only them. */
@RunWith(AndroidJUnit4::class)
class HandsInstrumentedTest {
    @get:Rule val rule = createComposeRule()
    @get:Rule val app = AppSpeaks()

    /** The song's own files, in the language spoken. */
    private val data by lazy { TestData(app.context) }
    private val vm = PianoWeaveViewModel()

    // The left hand's C3 first, then the right hand's A5, both at the third, and each hand alone again
    private val notes = listOf(
        note(48, 1_000, true), note(81, 2_000, false), note(52, 3_000, true), note(84, 3_000, false), note(53, 4_000, true), note(83, 5_000, false)
    )

    private fun note(pitch: Int, at: Long, isLeft: Boolean) = MidiNoteEvent(pitch, at, 300, 80, isLeftHand = isLeft)

    private val song by lazy { MidiStorage.saveBytes(data, "https://example.invalid/hands", VideoMetadata(title = "Song", duration = 60f), LanguageScreens.MIDI) }

    @Before
    fun setUp() {
        app.speak(Language.ENGLISH)
        rule.mainClock.autoAdvance = false
    }

    @After
    fun tearDown() = data.delete()

    @Composable
    private fun Player(played: List<MidiNoteEvent>) = CompositionLocalProvider(
        LocalActivityResultRegistryOwner provides LocalActivityResultRegistryOwner.current!!, LocalContext provides data
    ) {
        PianoWeaveTheme { ModernPianoPlayerContent(song, played, emptyList(), vm) {} }
    }

    /** The playback loop steps by the real clock, its pauses by the test's: both go on. */
    private fun run(ms: Long) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) {
            rule.mainClock.advanceTimeBy(16)
            Thread.sleep(8)
        }
    }

    private fun assertWaits(atMs: Long, vararg names: String) {
        run(2_600)
        assertEquals(atMs, vm.playheadMs)
        val shown = listOf("C3", "A5", "E3", "C6", "F3", "B5").filter { name ->
            rule.onAllNodesWithText(name.dropLast(1)).fetchSemanticsNodes().any { letter ->
                // The chip's octave is the text right after its letter
                val row = letter.parent?.children.orEmpty()
                val next = row.getOrNull(row.indexOfFirst { it.id == letter.id } + 1)
                next?.config?.getOrNull(SemanticsProperties.Text)?.joinToString("") == name.takeLast(1)
            }
        }
        assertEquals(names.toList(), shown)
    }

    private fun play(choice: HandChoice, fromMs: Long = 0) = rule.runOnUiThread {
        vm.handChoice = choice
        vm.playheadMs = fromMs
        vm.isPlaying = true
    }

    @Test
    fun waitModeStopsAtTheChosenHandsNotesOnly() {
        // Wait mode listens: where it was never allowed to, the system would ask
        assumeTrue(app.context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
        rule.setContent { Player(notes) }
        rule.runOnUiThread {
            vm.isCountInEnabled = false
            vm.isWaitModeEnabled = true
            vm.isStrikeOverlayEnabled = true
        }
        play(HandChoice.RIGHT)
        assertWaits(2_000, "A5")
        // Waiting at a right hand's note, the left hand is chosen: on to its next
        rule.runOnUiThread { vm.handChoice = HandChoice.LEFT }
        assertWaits(3_000, "E3")
        rule.runOnUiThread { vm.handChoice = HandChoice.BOTH }
        assertWaits(3_000, "E3", "C6")
        play(HandChoice.LEFT)
        assertWaits(1_000, "C3")
    }

    @Test
    fun aTapOnTheRollLeavesOneHand_andAnotherBringsBothBack() {
        rule.setContent { Player(notes) }
        run(300)
        rule.onNodeWithContentDescription(str(R.string.roll_hand_right_spoken)).performClick()
        run(300)
        assertEquals(HandChoice.RIGHT, vm.handChoice)
        rule.onNodeWithContentDescription(str(R.string.roll_hand_right_spoken)).performClick()
        run(300)
        assertEquals(HandChoice.BOTH, vm.handChoice)
    }

    @Test
    fun aSongWhoseHandsAreNotToldApart_offersNoChoice() {
        rule.setContent { Player(notes.map { it.copy(isLeftHand = null) }) }
        run(300)
        rule.onAllNodes(SemanticsMatcher("a hand's switch") { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(str(R.string.roll_hand_left_spoken)) == true
        }).assertCountEquals(0)
    }
}
