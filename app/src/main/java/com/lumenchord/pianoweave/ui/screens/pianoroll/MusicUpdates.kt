package com.lumenchord.pianoweave.ui.screens.pianoroll

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.sheet.MusicPart
import com.lumenchord.pianoweave.sheet.MusicUpdates
import com.lumenchord.pianoweave.ui.viewmodel.MusicAnswer
import kotlinx.coroutines.delay

/** What was just done about a newer version, said in the offer's place for a moment. */
internal enum class MusicNote { UPDATED, KEPT, UNDONE, FAILED }

/** The offer of the open song's newer music, for the view [shown]: what it has to say, and what it was just told. */
internal class MusicOffer(val updates: MusicUpdates, val note: MusicNote?, val noteOf: Set<MusicPart>)

/** The parts to ask about where [part] is in view: it first of all, and the other with it, so one answer does for both. */
internal fun MusicUpdates.askedIn(part: MusicPart): Set<MusicPart> = if (part in offered) offered else emptySet()

internal fun nameOf(parts: Set<MusicPart>): Int =
    if (parts.size > 1) R.string.music_both else if (MusicPart.SCORE in parts) R.string.music_score else R.string.music_chords

private const val NOTE_MS = 4_500L
private const val UNDO_NOTE_MS = 10_000L

/**
 * One quiet line under the toolbar: a newer version of what is in view can be seen, or stay unseen; then, in the same
 * place, what was done, with its undo. It takes its own room (the music moves down by it), so it never covers any. It
 * comes while nothing plays, and stays until it is answered.
 */
@Composable
internal fun MusicOfferBar(offer: MusicOffer, part: MusicPart, isPlaying: Boolean, /** Under a dialog: what it says waits. */ isCovered: Boolean, onAnswer: (MusicAnswer, Set<MusicPart>) -> Unit, onNoteDone: () -> Unit, modifier: Modifier = Modifier) {
    val asked = offer.updates.askedIn(part)
    // Not from under a player: once there, though, it doesn't leave by itself
    var isDue by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(asked.isEmpty(), isPlaying) { if (asked.isEmpty()) isDue = false else if (!isPlaying) { delay(600); isDue = true } }
    val note = offer.note
    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(offer.note, offer.noteOf, isCovered) {
        if (note == null || isCovered) return@LaunchedEffect
        val hasUndo = note == MusicNote.UPDATED
        val usual = if (hasUndo) UNDO_NOTE_MS else NOTE_MS
        delay(accessibility?.calculateRecommendedTimeoutMillis(usual, containsIcons = false, containsText = true, containsControls = hasUndo) ?: usual)
        onNoteDone()
    }
    // What it said last, while it leaves
    var last by remember { mutableStateOf<Pair<MusicNote?, Set<MusicPart>>?>(null) }
    val now = if (note != null) note to offer.noteOf else if (isDue && asked.isNotEmpty()) null to asked else null
    if (now != null && now != last) last = now
    AnimatedVisibility(now != null, modifier, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
        val (said, parts) = now ?: last ?: return@AnimatedVisibility
        val name = stringResource(nameOf(parts))
        OfferLayout(
            modifier = Modifier
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                .padding(start = 14.dp, end = 4.dp)
                .semantics { liveRegion = LiveRegionMode.Polite }
        ) {
            Text(
                when (said) {
                    null -> stringResource(R.string.music_offer, name)
                    MusicNote.UPDATED -> stringResource(R.string.music_updated)
                    MusicNote.KEPT -> stringResource(R.string.music_kept)
                    MusicNote.UNDONE -> stringResource(R.string.music_undone)
                    MusicNote.FAILED -> stringResource(R.string.music_not_kept)
                },
                modifier = Modifier.padding(top = 8.dp, bottom = 8.dp, end = 10.dp).testTag(OFFER_TEXT_TAG),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f), fontSize = 13.sp, lineHeight = 18.sp
            )
            Row(Modifier.testTag(OFFER_BUTTONS_TAG)) {
                when (said) {
                    null -> {
                        OfferButton(stringResource(R.string.music_keep), isMain = false) { onAnswer(MusicAnswer.KEEP, parts) }
                        OfferButton(stringResource(R.string.music_update), isMain = true) { onAnswer(MusicAnswer.UPDATE, parts) }
                    }
                    MusicNote.UPDATED -> OfferButton(stringResource(R.string.music_undo), isMain = true) { onAnswer(MusicAnswer.UNDO, parts) }
                    else -> Unit
                }
            }
        }
    }
}

internal const val OFFER_TEXT_TAG = "music-offer-text"
internal const val OFFER_BUTTONS_TAG = "music-offer-buttons"

/**
 * The offer's text and its buttons: side by side where the text fits on one line beside them, else the text on its own
 * lines across the whole bar and the buttons under it at the end, so a small phone or a large font never squeezes the
 * text into a narrow column.
 */
@Composable
private fun OfferLayout(modifier: Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, constraints ->
        val (text, buttons) = measurables
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val buttonsPlaced = buttons.measure(loose)
        val width = constraints.maxWidth
        if (text.maxIntrinsicWidth(constraints.maxHeight) + buttonsPlaced.width <= width) {
            val textPlaced = text.measure(loose.copy(maxWidth = width - buttonsPlaced.width))
            val height = maxOf(textPlaced.height, buttonsPlaced.height)
            layout(width, height) {
                textPlaced.place(0, (height - textPlaced.height) / 2)
                buttonsPlaced.place(width - buttonsPlaced.width, (height - buttonsPlaced.height) / 2)
            }
        } else {
            val textPlaced = text.measure(loose)
            // Buttons that say nothing (a note without an undo) take no room
            val under = if (buttonsPlaced.width == 0) 0 else buttonsPlaced.height
            layout(width, textPlaced.height + under) {
                textPlaced.place(0, 0)
                buttonsPlaced.place(width - buttonsPlaced.width, textPlaced.height - (if (under > 0) 4.dp.roundToPx() else 0))
            }
        }
    }
}

@Composable
private fun OfferButton(text: String, isMain: Boolean, onClick: () -> Unit) {
    androidx.compose.material3.TextButton(onClick, Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(horizontal = 10.dp)) {
        Text(text, color = if (isMain) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
}
