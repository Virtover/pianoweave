package com.lumenchord.pianoweave.ui.screens.pianoroll

import com.lumenchord.pianoweave.sheet.SheetNote
import com.lumenchord.pianoweave.midi.MidiNoteEvent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.sheet.NoteMark
import com.lumenchord.pianoweave.sheet.SheetEvent
import com.lumenchord.pianoweave.sheet.SetLyrics
import com.lumenchord.pianoweave.sheet.SheetLayout
import com.lumenchord.pianoweave.sheet.SheetLyrics
import com.lumenchord.pianoweave.sheet.SheetScore
import com.lumenchord.pianoweave.sheet.SheetStyle
import com.lumenchord.pianoweave.sheet.drawSheet
import com.lumenchord.pianoweave.sheet.transposed
import com.lumenchord.pianoweave.ui.components.RibbonLoader
import com.lumenchord.pianoweave.ui.theme.Ink
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme
import com.lumenchord.pianoweave.ui.theme.litColor
import com.lumenchord.pianoweave.ui.viewmodel.SheetMusicState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import com.lumenchord.pianoweave.str

/**
 * The song as sheet music, in place of the falling notes: drawn in the theme's colors, with a line that moves
 * through the bars as the song plays and pages to the next system as it gets there. In wait mode the notes waited
 * for light up in the accent, and the keys already pressed of them in the theme's lit color.
 *
 * The page stays still while the line is played: once the line reaches the last one in full view, that line
 * turns to the top, as a page turn would, so what comes next is always there to read ahead.
 *
 * A tap on the music moves the song to the chord tapped (or its bar's start); a tap between the lines plays or
 * pauses, and two taps hide the bars, as on the falling notes. Press and hold, then drag, to move the song along
 * the music (a hold first never counts as the sideways swipe to the falling notes). Dragging scrolls the sheet and only
 * that: the song stays where it is, and playing again follows the line once more.
 *
 * [waitOnsetMs] is the onset (song ms) of the chord wait mode waits at, or -1; [waitPitches] and [pressedPitches]
 * are keys as played; the sheet is written [transposeOffset] semitones from the song's key, as it is played.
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
    /** Notes of the hand not practised, in the song's key: written faintly, so the music stays whole to read. */
    otherHand: List<MidiNoteEvent> = emptyList(),
    /** The song's words to write under the notes (null: no room made for them), placed on this very sheet music. */
    lyrics: SheetLyrics? = null,
    onRetry: () -> Unit,
    onSeek: (Long) -> Unit,
    onTap: () -> Unit,
    onDoubleTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    Box(
        modifier = modifier
            .fillMaxSize()
            // The falling notes' stage, so the switch between them is only the music changing
            .background(Brush.verticalGradient(listOf(appTheme.palette.stageTop, appTheme.palette.stageMiddle, appTheme.palette.stageBottom)))
            // The sheet takes its own taps, once drawn
            .then(if (state is SheetMusicState.Ready) Modifier
            else Modifier.pointerInput(Unit) { detectTapGestures(onTap = { onTap() }, onDoubleTap = { onDoubleTap() }) })
    ) {
        when (state) {
            null, SheetMusicState.Loading -> Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                RibbonLoader(size = 120.dp)
                Text(stringResource(R.string.roll_sheet_writing), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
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
                    stringResource(R.string.sheet_failed_other_views),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall
                )
                if (state.canRetry) {
                    RollButton(onClick = onRetry, horizontalPadding = 18.dp) { Text(stringResource(R.string.chords_try_again), textAlign = TextAlign.Center) }
                }
            }
            is SheetMusicState.Ready -> {
                // The theme's text, warmed by its accent, on the theme's stage; the frame (clefs, brace) in the accent
                val text = appTheme.palette.text
                val ink = lerp(text, appTheme.primaryColor, 0.12f)
                // The ink with the theme's color mixed in, day and night: the raw accent (a glowing cyan or violet) made the
                // clefs look like a machine's, not a page's
                val accent = lerp(text, appTheme.primaryColor, 0.5f)
                val style = SheetStyle(
                    ink = ink,
                    staffLines = lerp(text, appTheme.primaryColor, 0.3f).copy(alpha = 0.42f),
                    cursor = appTheme.baselineColor,
                    waiting = appTheme.waitTargetColor,
                    pressed = appTheme.litColor,
                    playing = if (appTheme.isLight) appTheme.primaryColor else appTheme.lightColor,
                    accent = accent,
                    muted = appTheme.palette.onSurfaceVariant,
                    past = ink.copy(alpha = 0.42f),
                    resting = ink.copy(alpha = 0.22f)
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
                    topPadding = topPadding,
                    otherHand = otherHand,
                    lyrics = lyrics,
                    onSeek = onSeek,
                    onTap = onTap,
                    onDoubleTap = onDoubleTap
                )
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
    topPadding: androidx.compose.ui.unit.Dp,
    otherHand: List<MidiNoteEvent>,
    lyrics: SheetLyrics?,
    onSeek: (Long) -> Unit,
    onTap: () -> Unit,
    onDoubleTap: () -> Unit
) {
    // In the key played: the notes, the key signature and its accidentals, spelled again on the device
    val score = remember(state.score, transposeOffset) { state.score.transposed(transposeOffset) }
    // By key and start, as played: what isn't in the hand practised
    val resting = remember(otherHand, transposeOffset) {
        otherHand.groupBy({ it.pitch + transposeOffset }, { it.startMs }).mapValues { (_, starts) -> starts.toLongArray() }
    }
    fun isResting(note: SheetNote): Boolean {
        val starts = resting[note.pitch] ?: return false
        val at = starts.binarySearch(note.onsetMs).let { if (it < 0) -it - 1 else it }
        fun near(i: Int) = i in starts.indices && abs(starts[i] - note.onsetMs) <= WAIT_MATCH_MS
        return near(at) || near(at - 1)
    }
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val fonts = LocalFontFamilyResolver.current
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val widthPx = constraints.maxWidth.toFloat()
        val heightPx = constraints.maxHeight.toFloat()
        // A staff space of 7 dp on a phone, more where there is room
        val space = with(density) { (if (maxWidth > 700.dp) 8.5.dp else 7.dp).toPx() }
        val topPx = with(density) { topPadding.toPx() }
        // The words are set off the main thread, once for each size; nothing shows for that moment, so nothing jumps
        val set by produceState<SetLyrics?>(null, lyrics, space) {
            value = if (lyrics == null) null else withContext(Dispatchers.Default) { SetLyrics(lyrics, space, density, TextMeasurer(fonts, density, LayoutDirection.Ltr, 0)) }
        }
        val words = set?.takeIf { it.lyrics === lyrics && it.space == space }
        if (lyrics != null && words == null) return@BoxWithConstraints
        val layout = remember(score, widthPx, space, words) { SheetLayout(score, widthPx, space, firstTop = topPx, lyrics = words?.measured) }
        val maxScroll = (layout.height - heightPx + space * 4f).coerceAtLeast(0f)

        // Waiting, the place is the chord waited for, found by its notes' onsets: by the clock alone, a chord that
        // starts a line could round back to the end of the line before (the sheet's times and the app's differ by
        // a few ms)
        val waitedAt = remember(score, waitOnsetMs) { if (waitOnsetMs < 0) null else waitedPosition(score, waitOnsetMs) }
        val cursor = waitedAt ?: score.positionAt(headMs)
        val currentSystem = layout.systemOfMeasure(score.measureAt(cursor))
        // Starts at the line being played, so even the first frame shows it
        val scroll = remember(layout) { Animatable((currentSystem.top - topPx - space * 2f).coerceIn(0f, maxScroll)) }
        var following by remember { mutableStateOf(true) }
        val scope = rememberCoroutineScope()
        LaunchedEffect(isPlaying) { if (isPlaying) following = true }
        // Whether a system is wholly in view at scroll [at], and whether one is below it in view too
        fun inView(system: SheetLayout.System, at: Float) =
            system.top - space * 2f >= at + topPx - 1f && system.top + system.height <= at + heightPx + 1f
        // Opened (a swipe from the falling notes, or a new size): the sheet is simply there at the line being
        // played, never scrolled to it from the top
        var placed by remember(layout, heightPx) { mutableStateOf(false) }
        LaunchedEffect(currentSystem.index, following, layout, heightPx) {
            if (!placed) {
                scroll.snapTo((currentSystem.top - topPx - space * 2f).coerceIn(0f, maxScroll))
                placed = true
                return@LaunchedEffect
            }
            if (!following) return@LaunchedEffect
            val at = scroll.targetValue
            val next = layout.systems.getOrNull(currentSystem.index + 1)
            // Still and in view, with the next line in view as well (or none to come): the page stays
            if (inView(currentSystem, at) && (next == null || inView(next, at))) return@LaunchedEffect
            // A page turn: the line being played to the top, and what follows it below
            val target = (currentSystem.top - topPx - space * 2f).coerceIn(0f, maxScroll)
            if (abs(target - at) < 1f) return@LaunchedEffect
            scroll.animateTo(target, tween(durationMillis = 320))
        }
        val seek by rememberUpdatedState(onSeek)
        val tap by rememberUpdatedState(onTap)
        val doubleTap by rememberUpdatedState(onDoubleTap)
        val haptics = LocalHapticFeedback.current
        // The line stands on the notes while the music stops (paused, or wait mode waiting), eased in and out
        val onNotes = remember { Animatable(if (isPlaying && waitOnsetMs < 0) 0f else 1f) }
        LaunchedEffect(isPlaying, waitOnsetMs >= 0) {
            onNotes.animateTo(if (isPlaying && waitOnsetMs < 0) 0f else 1f, tween(durationMillis = 220))
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .semantics { contentDescription = str(R.string.roll_sheet_bar, score.measures[score.measureAt(cursor)].number) }
                .pointerInput(layout) {
                    detectTapGestures(
                        onTap = { point ->
                            val ms = timeAt(layout, point.x, point.y + scroll.value)
                            if (ms == null) tap() else {
                                seek(ms)
                                following = true
                            }
                        },
                        onDoubleTap = { doubleTap() }
                    )
                }
                .pointerInput(layout, heightPx) {
                    // Only reading ahead or back: the song stays where it is
                    detectVerticalDragGestures { change, dy ->
                        change.consume()
                        following = false
                        scope.launch { scroll.snapTo((scroll.value - dy).coerceIn(0f, maxScroll)) }
                    }
                }
                // Last, so it is first to see a held drag and takes it from the scrolling
                .pointerInput(layout) {
                    var lastMs = -1L
                    fun moveTo(x: Float, y: Float) {
                        val ms = timeAt(layout, x, y + scroll.value, nearest = true) ?: return
                        if (ms == lastMs) return
                        lastMs = ms
                        seek(ms)
                    }
                    detectDragGesturesAfterLongPress(
                        onDragStart = { point ->
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            following = false
                            lastMs = -1L
                            moveTo(point.x, point.y)
                        },
                        onDragEnd = { following = true },
                        onDragCancel = { following = true }
                    ) { change, _ ->
                        change.consume()
                        moveTo(change.position.x, change.position.y)
                    }
                }
        ) {
            val top = scroll.value
            val visible = layout.systems.filter { it.top + it.height >= top && it.top <= top + size.height }
            drawSheet(
                layout = layout,
                systems = visible,
                style = style,
                textMeasurer = textMeasurer,
                scrollY = top,
                cursor = cursor,
                onNotes = onNotes.value,
                words = words?.texts.orEmpty()
            ) { eventIndex, note ->
                val event = score.events[eventIndex]
                when {
                    isResting(note) -> NoteMark.RESTING
                    // Played already: faded, so the eye finds the place
                    cursor >= event.start + event.duration &&
                            !(waitOnsetMs >= 0 && abs(note.onsetMs - waitOnsetMs) <= WAIT_MATCH_MS) -> NoteMark.PAST
                    // A held note tied on from before is never struck again
                    waitOnsetMs >= 0 && !event.tieStop && abs(note.onsetMs - waitOnsetMs) <= WAIT_MATCH_MS &&
                            note.pitch in waitPitches ->
                        if (note.pitch in pressedPitches) NoteMark.PRESSED else NoteMark.WAITING
                    isPlaying && cursor >= event.start && cursor < event.start + event.duration -> NoteMark.PLAYING
                    else -> NoteMark.NONE
                }
            }
        }
    }
}

/**
 * The song time (ms) of the music at ([x], [y]) on the sheet: of the chord nearest x in the bar there, or null
 * between the lines.
 */
private fun timeAt(layout: SheetLayout, x: Float, y: Float, nearest: Boolean = false): Long? {
    val s = layout.space
    // Only on the staves themselves (a little past their outer lines): the room between lines plays or pauses
    val system = layout.systemAt(y, s * TAP_REACH, nearest) ?: return null
    val measures = system.measures
    val placed = measures.firstOrNull { x < it.x + it.width } ?: measures.last()
    var best = 0
    for (k in placed.positions.indices) {
        // A head is drawn from its offset to a little past it: measured from its middle
        if (abs(placed.x + placed.offsets[k] + s * 0.65f - x) < abs(placed.x + placed.offsets[best] + s * 0.65f - x)) best = k
    }
    val position = placed.positions[best]
    val score = layout.score
    var earliest: Long? = null
    for (event in score.events) {
        if (event.measure != placed.index || event.start != position) continue
        if (earliest == null || event.timeMs < earliest) earliest = event.timeMs
    }
    return earliest ?: score.measures[placed.index].timeMs
}

/** The grid position of the chord whose notes start at [onsetMs] (song ms), or null if there is none near it. */
private fun waitedPosition(score: SheetScore, onsetMs: Long): Float? {
    val near = score.positionAt(onsetMs)
    var best: SheetEvent? = null
    for (event in score.events) {
        if (event.isRest || event.tieStop) continue
        if (abs(event.start - near) > score.divisions * 2) continue
        if (event.notes.none { abs(it.onsetMs - onsetMs) <= WAIT_MATCH_MS }) continue
        if (best == null || abs(event.start - near) < abs(best.start - near)) best = event
    }
    return best?.start?.toFloat()
}

/** Staff spaces past a system's outer staff lines that a tap still moves the song in. */
private const val TAP_REACH = 1.5f

/** The server rounds times to the millisecond and the app reads the MIDI file itself: a little apart. */
private const val WAIT_MATCH_MS = 45L
