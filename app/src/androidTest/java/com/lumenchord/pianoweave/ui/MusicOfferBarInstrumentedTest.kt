package com.lumenchord.pianoweave.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width as rectWidth
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumenchord.pianoweave.sheet.MusicPart
import com.lumenchord.pianoweave.sheet.MusicUpdates
import com.lumenchord.pianoweave.sheet.Revisions
import com.lumenchord.pianoweave.ui.screens.pianoroll.MusicNote
import com.lumenchord.pianoweave.ui.screens.pianoroll.MusicOffer
import com.lumenchord.pianoweave.ui.screens.pianoroll.MusicOfferBar
import com.lumenchord.pianoweave.ui.screens.pianoroll.OFFER_BUTTONS_TAG
import com.lumenchord.pianoweave.ui.screens.pianoroll.OFFER_TEXT_TAG
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The offer of newer chords on a small phone, with a large font, and on a tablet: its text is never squeezed. */
@RunWith(AndroidJUnit4::class)
class MusicOfferBarInstrumentedTest {

    @get:Rule val rule = createComposeRule()
    @get:Rule val app = AppSpeaks()

    private val both = setOf(MusicPart.CHART, MusicPart.SCORE)
    private val offer = MusicOffer(MusicUpdates(Revisions(2, 3), both, both), null, emptySet())

    private fun show(width: Dp, fontScale: Float, shown: MusicOffer = offer) {
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                Box(Modifier.requiredWidth(width)) {
                    app.Words { MusicOfferBar(shown, MusicPart.CHART, isPlaying = false, isCovered = false, onAnswer = { _, _ -> }, onNoteDone = {}) }
                }
            }
        }
        rule.mainClock.advanceTimeBy(2_000)
        rule.waitForIdle()
    }

    private fun bounds(tag: String) = rule.onNodeWithTag(tag, useUnmergedTree = true).getUnclippedBoundsInRoot()

    private fun assertStacked(width: Dp) {
        val text = bounds(OFFER_TEXT_TAG)
        val buttons = bounds(OFFER_BUTTONS_TAG)
        // The text across the bar, the buttons under it, inside it at its end
        assertTrue("text ${text.rectWidth} wide in $width", text.rectWidth >= width - 60.dp)
        assertTrue("buttons at ${buttons.top}, text ends at ${text.bottom}", buttons.top >= text.bottom - 6.dp)
        assertTrue("buttons end at ${buttons.right} of $width", buttons.right <= width)
    }

    @Test
    fun onASmallPhoneTheButtonsGoUnderTheText() {
        show(320.dp, 1f)
        rule.onNodeWithText("Keep this one").assertExists()
        assertStacked(320.dp)
    }

    @Test
    fun withALargeFontTheTextStillHasTheWholeWidth() {
        show(320.dp, 1.3f)
        assertStacked(320.dp)
    }

    @Test
    fun onATabletTextAndButtonsShareOneLine() {
        show(800.dp, 1f)
        val text = bounds(OFFER_TEXT_TAG)
        val buttons = bounds(OFFER_BUTTONS_TAG)
        assertTrue("buttons at ${buttons.left}, text ends at ${text.right}", buttons.left >= text.right)
        assertTrue("buttons at ${buttons.top}..${buttons.bottom}, text ${text.top}..${text.bottom}", buttons.top < text.bottom && text.top < buttons.bottom)
    }

    @Test
    fun aNoteWithoutButtonsTakesNoRoomForThem() {
        show(320.dp, 1f, MusicOffer(MusicUpdates.NONE, MusicNote.KEPT, setOf(MusicPart.CHART)))
        val text = bounds(OFFER_TEXT_TAG)
        assertTrue("text ${text.rectWidth} wide", text.rectWidth >= 260.dp)
    }
}
