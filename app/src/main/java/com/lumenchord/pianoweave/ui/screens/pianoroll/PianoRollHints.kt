package com.lumenchord.pianoweave.ui.screens.pianoroll

import android.content.Context
import android.util.Log
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Swipe
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.lerp
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.annotation.StringRes
import androidx.compose.ui.res.stringResource
import com.lumenchord.pianoweave.R
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.lumenchord.pianoweave.ui.theme.Ink
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme
import com.lumenchord.pianoweave.ui.theme.PillShape
import com.lumenchord.pianoweave.ui.viewmodel.PianoWeaveViewModel
import com.lumenchord.pianoweave.util.AppPrefs
import kotlinx.coroutines.delay

/**
 * The piano roll's one-time tips, each about a gesture or setting that is easy to miss, shown once per Google
 * account at the moment it's useful (see the [PianoRollHints.offer] callers in PianoPlayerContent). Found without
 * the tip, it never shows. The tip is about the button, not itself: the button lights softly, and a short caption
 * beside it says what it hides ([text]), after the same small, quiet tip sign as every tip.
 */
internal enum class PianoRollHint(
    val key: String,
    val text: String,
    val waits: Boolean = false,
    /** The small sign before the words: the same light for every tip, but a gesture's shows the gesture. */
    val icon: ImageVector = Icons.Outlined.Lightbulb,
    /** The words from string resources, where they are there (newer tips); [text] otherwise. */
    @StringRes val textRes: Int? = null
) {
    /** The second pause by tapping the notes in one open: the hands keep leaving the keys, and needn't. */
    VOICE_COMMANDS(AppPrefs.HINT_VOICE_COMMANDS, "Voice commands: say “pause” or “loop” as you play"),
    /** Voice commands turned on for the second time. */
    VOICE_HELP(AppPrefs.HINT_VOICE_HELP, "Hold the mic to see all voice commands"),
    /** Loop turned on: the map shows where in the song a section is. */
    SONG_MAP(AppPrefs.HINT_SONG_MAP, "Hold the loop button for the song map"),
    /** A slower or faster speed chosen: steady practice goes well with a click. */
    METRONOME(AppPrefs.HINT_METRONOME, "Hold the speed button for the metronome"),
    /** A song with levels slowed down: an easier level may be the better help. */
    DIFFICULTY(AppPrefs.HINT_DIFFICULTY, "You can change difficulty in settings", waits = true),
    /** The falling notes scrolled through by hand a good way: sheet music and chords show the place at a glance, a swipe away. */
    SHEET_SWIPE(AppPrefs.HINT_SHEET_SWIPE, "Swipe left or right for sheet music and chords", icon = Icons.Outlined.Swipe, textRes = R.string.hint_views_swipe),
}

/**
 * Which tip shows, if any. At most one per song open, never while [isBlocked] (a dialog, the count-in,
 * wait mode waiting, full screen). A tip is marked done as it appears: it's one-time even if it goes unread.
 */
@Stable
internal class PianoRollHints(
    private val context: Context,
    private val viewModel: PianoWeaveViewModel,
    /** Why [hint] can't show now (a dialog, the count-in, wait mode waiting, full screen), or null when it can. */
    private val isBlocked: (hint: PianoRollHint) -> String?
) {
    var current by mutableStateOf<PianoRollHint?>(null)
        private set
    private var shownThisOpen = false
    // Debug builds say why a tip did or didn't show (adb logcat -s PianoRollHints)
    private val isDebug = isDebuggableBuild(context)

    fun isDone(hint: PianoRollHint) = viewModel.isPianoRollHintDone(context, hint.key)

    /** Shows [hint] if it hasn't been shown or found and nothing speaks against it now; whether it showed. */
    fun offer(hint: PianoRollHint): Boolean {
        val reason = when {
            isDone(hint) -> "already shown or found"
            shownThisOpen -> "a tip already showed this open"
            current != null -> "another tip is showing"
            else -> isBlocked(hint)?.let { "blocked: $it" }
        }
        if (isDebug) Log.d(TAG, "Offer $hint: ${reason ?: "shown"}")
        if (reason != null) return false
        shownThisOpen = true
        current = hint
        viewModel.markPianoRollHintDone(context, hint.key)
        return true
    }

    /** The feature was used: no tip for it, and one pointing at it now goes. */
    fun found(hint: PianoRollHint) {
        if (current == hint) current = null
        if (!isDone(hint)) viewModel.markPianoRollHintDone(context, hint.key)
    }

    fun dismiss() {
        current = null
    }
}

private const val TAG = "PianoRollHints"

internal val LocalPianoRollHints = staticCompositionLocalOf<PianoRollHints?> { null }

/** How long a tip stays when left alone. */
internal const val HINT_SHOWN_MILLIS = 6500L

/**
 * A [PianoRollHint.waits] tip waits this long after what prompted it (a speed picked in a menu), so the eye is free to
 * land on it; the others answer a press of the very button they point at, so they come at once.
 */
private const val HINT_DELAY_MILLIS = 600L

/**
 * Put in the box of the button [hint] is about (it fills that box): while it's the current tip, the button's edge
 * warms to gold in its [shape], breathing twice and then resting, and a small caption sits beside it, [below] it
 * (toolbar) or above it (footer). Touches pass through the caption to the screen; a tap on it closes it. Without
 * [glow] there is no button to light (a gesture's tip, anchored to a spot on the notes): only the caption shows.
 */
@Composable
internal fun BoxScope.HintAnchor(hint: PianoRollHint, below: Boolean, shape: Shape = PillShape, glow: Boolean = true) {
    val hints = LocalPianoRollHints.current ?: return
    val visible = remember { MutableTransitionState(false) }
    val light = remember { Animatable(0f) }
    val isCurrent = hints.current == hint
    LaunchedEffect(isCurrent) {
        if (!isCurrent) {
            visible.targetState = false
            light.animateTo(0f, tween(300))
            return@LaunchedEffect
        }
        if (hint.waits) delay(HINT_DELAY_MILLIS)
        visible.targetState = true
        // Two slow breaths, then a quiet steady edge while the caption is there
        repeat(2) {
            light.animateTo(0.85f, tween(550))
            light.animateTo(0.3f, tween(650))
        }
        light.animateTo(0.45f, tween(400))
    }
    if (!visible.currentState && !visible.targetState && light.value == 0f) return

    val gold = LocalAppTheme.current.primaryColor
    if (glow) Box(Modifier.matchParentSize().border(BorderStroke(1.5.dp, gold.copy(alpha = light.value)), shape))

    if (!visible.currentState && !visible.targetState) return
    val density = LocalDensity.current
    val position = remember(below, density) { HintPosition(below, density) }
    Popup(
        popupPositionProvider = position,
        properties = PopupProperties(focusable = false, dismissOnBackPress = false, dismissOnClickOutside = false)
    ) {
        AnimatedVisibility(visibleState = visible, enter = fadeIn(tween(260)), exit = fadeOut(tween(220))) {
            HintCaption(hint.textRes?.let { stringResource(it) } ?: hint.text, hint.icon, sways = hint == PianoRollHint.SHEET_SWIPE, below = below, caretX = { position.caretX }, onClick = hints::dismiss)
        }
    }
}

/**
 * Centred on the anchor and kept on screen, with a margin; [caretX] is where the anchor's centre falls on the
 * caption, so the pointer still points at it when the caption had to move in from an edge.
 */
private class HintPosition(private val below: Boolean, density: Density) : PopupPositionProvider {
    private val margin = with(density) { 12.dp.roundToPx() }
    private val gap = with(density) { 4.dp.roundToPx() }
    var caretX by mutableFloatStateOf(0f)

    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val centre = anchorBounds.center.x
        val x = (centre - popupContentSize.width / 2)
            .coerceAtMost(windowSize.width - margin - popupContentSize.width)
            .coerceAtLeast(margin)
        val y = if (below) anchorBounds.bottom + gap else anchorBounds.top - gap - popupContentSize.height
        caretX = (centre - x).toFloat()
        return IntOffset(x, y)
    }
}

/** One short line on the roll's surface, with a small pointer at the button; as quiet as the toolbar itself. */
@Composable
private fun HintCaption(text: String, icon: ImageVector, sways: Boolean, below: Boolean, caretX: () -> Float, onClick: () -> Unit) {
    // A gesture's sign moves as the gesture does, twice, gently, then rests
    val sway = remember { Animatable(0f) }
    LaunchedEffect(sways) {
        if (!sways) return@LaunchedEffect
        delay(300)
        repeat(2) {
            sway.animateTo(-1f, tween(420))
            sway.animateTo(1f, tween(640))
        }
        sway.animateTo(0f, tween(360))
    }
    val surface = ColorSurface.copy(alpha = 0.94f)
    val iconTone = lerp(MaterialTheme.colorScheme.onSurfaceVariant, LocalAppTheme.current.primaryColor, 0.45f).copy(alpha = 0.8f)
    val caret = @Composable {
        Canvas(Modifier.size(width = 10.dp, height = 5.dp).offset { IntOffset((caretX() - 5.dp.toPx()).toInt(), 0) }) {
            val path = Path().apply {
                if (below) {
                    moveTo(0f, size.height); lineTo(size.width / 2f, 0f); lineTo(size.width, size.height)
                } else {
                    moveTo(0f, 0f); lineTo(size.width / 2f, size.height); lineTo(size.width, 0f)
                }
                close()
            }
            drawPath(path, surface)
        }
    }
    Column(modifier = Modifier.widthIn(max = 260.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
        if (below) caret()
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = surface,
            border = BorderStroke(0.5.dp, Ink.copy(alpha = 0.12f)),
            modifier = Modifier.clickable(onClickLabel = "Close tip", onClick = onClick)
        ) {
            Row(
                modifier = Modifier.padding(start = 10.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // One faint sign for every tip, so the eye goes on to the words and the lit button
                Icon(
                    icon,
                    contentDescription = null,
                    tint = iconTone,
                    modifier = Modifier
                        .size(if (sways) 16.dp else 14.dp)
                        .offset { IntOffset((sway.value * 3.dp.toPx()).toInt(), 0) }
                )
                Spacer(Modifier.width(6.dp))
                Text(text = text, color = Ink.copy(alpha = 0.9f), fontSize = 12.sp, lineHeight = 16.sp)
            }
        }
        if (!below) caret()
    }
}
