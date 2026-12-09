package com.lumenchord.pianoweave.ui.screens.pianoroll

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lumenchord.pianoweave.sheet.NoteMark
import com.lumenchord.pianoweave.sheet.SheetLayout
import com.lumenchord.pianoweave.sheet.SheetStyle
import com.lumenchord.pianoweave.sheet.drawSheet
import com.lumenchord.pianoweave.ui.components.RibbonLoader
import com.lumenchord.pianoweave.ui.theme.Ink
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme
import com.lumenchord.pianoweave.ui.theme.litColor
import com.lumenchord.pianoweave.ui.viewmodel.SheetMusicState
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * The song as sheet music, in place of the falling notes: drawn in the theme's colors, with a line that moves
 * through the bars as the song plays and pages to the next system as it gets there. In wait mode the notes waited
 * for light up in the accent, and the keys already pressed of them in the theme's lit color.
 *
 * Taps work as on the falling notes (play or pause; twice to hide the bars). Dragging scrolls the sheet; playing
 * again follows the line once more.
 *
 * [waitOnsetMs] is the onset (song ms) of the chord wait mode waits at, or -1; [waitPitches] and [pressedPitches]
 * are keys as played, so with [transposeOffset] the sheet (in its original key) still finds its notes.
 */
@Composable
internal fun SheetMusicPane(
    state: SheetMusicState?,
    headMs: Long,
    isPlaying: Boolean,
    waitOnsetMs: Long,
    waitPitches: Set<Int>,
    pressedPitches: Set<Int>,
    transposeOffset: Int,
    topPadding: androidx.compose.ui.unit.Dp,
    onRetry: () -> Unit,
    onTap: () -> Unit,
    onDoubleTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ColorBg)
            .pointerInput(Unit) { detectTapGestures(onTap = { onTap() }, onDoubleTap = { onDoubleTap() }) }
    ) {
        when (state) {
            null, SheetMusicState.Loading -> Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                RibbonLoader(size = 120.dp)
                Text("Writing out the sheet music…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            is SheetMusicState.Failed -> Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(state.message, color = Ink, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
                Text(
                    "The falling notes still work: switch back with the sheet music button.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall
                )
                if (state.canRetry) {
                    RollButton(onClick = onRetry, horizontalPadding = 18.dp) { Text("Try again") }
                }
            }
            is SheetMusicState.Ready -> {
                val style = SheetStyle(
                    ink = Ink,
                    staffLines = Ink.copy(alpha = 0.42f),
                    cursor = appTheme.primaryColor,
                    waiting = appTheme.primaryColor,
                    pressed = appTheme.litColor,
                    playing = appTheme.primaryColor
                )
                SheetCanvas(
                    state = state,
                    style = style,
                    headMs = headMs,
                    isPlaying = isPlaying,
                    waitOnsetMs = waitOnsetMs,
                    waitPitches = waitPitches,
                    pressedPitches = pressedPitches,
                    transposeOffset = transposeOffset,
                    topPadding = topPadding
                )
                if (transposeOffset != 0) {
                    Text(
                        "Sheet music in the original key",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 8.dp)
                            .background(ColorSurface.copy(alpha = 0.85f))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SheetCanvas(
    state: SheetMusicState.Ready,
    style: SheetStyle,
    headMs: Long,
    isPlaying: Boolean,
    waitOnsetMs: Long,
    waitPitches: Set<Int>,
    pressedPitches: Set<Int>,
    transposeOffset: Int,
    topPadding: androidx.compose.ui.unit.Dp
) {
    val score = state.score
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val widthPx = constraints.maxWidth.toFloat()
        val heightPx = constraints.maxHeight.toFloat()
        // A staff space of 7 dp on a phone, more where there is room
        val space = with(density) { (if (maxWidth > 700.dp) 8.5.dp else 7.dp).toPx() }
        val topPx = with(density) { topPadding.toPx() }
        val layout = remember(score, widthPx, space) { SheetLayout(score, widthPx, space, firstTop = topPx) }
        val maxScroll = (layout.height - heightPx + space * 4f).coerceAtLeast(0f)

        val cursor = score.positionAt(headMs)
        val currentSystem = layout.systemOfMeasure(score.measureAt(cursor))
        val scroll = remember(layout) { Animatable(0f) }
        var following by remember { mutableStateOf(true) }
        val scope = rememberCoroutineScope()
        LaunchedEffect(isPlaying) { if (isPlaying) following = true }
        LaunchedEffect(currentSystem.index, following, layout, heightPx) {
            if (!following) return@LaunchedEffect
            // The system before the one being played stays on screen above it, so a new line never hides
            // what was just played (it hid the start of the song); the rest below, to read ahead
            val shown = layout.systems.getOrNull(currentSystem.index - 1) ?: currentSystem
            val target = (shown.top - topPx - space * 2f).coerceIn(0f, maxScroll)
            scroll.animateTo(target, tween(durationMillis = 420))
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .semantics { contentDescription = "Sheet music, bar ${score.measures[score.measureAt(cursor)].number}" }
                .pointerInput(layout) {
                    detectVerticalDragGestures { change, dy ->
                        change.consume()
                        following = false
                        scope.launch { scroll.snapTo((scroll.value - dy).coerceIn(0f, maxScroll)) }
                    }
                }
        ) {
            val top = scroll.value
            val visible = layout.systems.filter { it.top + layout.systemHeight >= top && it.top <= top + size.height }
            drawSheet(
                layout = layout,
                systems = visible,
                style = style,
                textMeasurer = textMeasurer,
                scrollY = top,
                cursor = cursor
            ) { eventIndex, note ->
                val event = score.events[eventIndex]
                when {
                    // A held note tied on from before is never struck again
                    waitOnsetMs >= 0 && !event.tieStop && abs(note.onsetMs - waitOnsetMs) <= WAIT_MATCH_MS &&
                            (note.pitch + transposeOffset) in waitPitches ->
                        if ((note.pitch + transposeOffset) in pressedPitches) NoteMark.PRESSED else NoteMark.WAITING
                    isPlaying && cursor >= event.start && cursor < event.start + event.duration -> NoteMark.PLAYING
                    else -> NoteMark.NONE
                }
            }
        }
    }
}

/** The server rounds times to the millisecond and the app reads the MIDI file itself: a little apart. */
private const val WAIT_MATCH_MS = 45L
