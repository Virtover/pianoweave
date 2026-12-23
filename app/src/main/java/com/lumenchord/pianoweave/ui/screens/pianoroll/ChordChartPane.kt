package com.lumenchord.pianoweave.ui.screens.pianoroll

import android.os.SystemClock
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CallMerge
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.KeyboardDoubleArrowLeft
import androidx.compose.material.icons.filled.KeyboardDoubleArrowRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.layout.positionInWindow
import android.content.res.Configuration
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.sheet.ChartSection
import com.lumenchord.pianoweave.sheet.ChartText
import com.lumenchord.pianoweave.sheet.ChordChart
import com.lumenchord.pianoweave.sheet.ChordChartLayout
import com.lumenchord.pianoweave.sheet.ChordEditing
import com.lumenchord.pianoweave.sheet.ChordInput
import com.lumenchord.pianoweave.sheet.ChordPosition
import com.lumenchord.pianoweave.sheet.ChordSymbols
import com.lumenchord.pianoweave.sheet.ChordTypeset
import com.lumenchord.pianoweave.sheet.EditedChord
import com.lumenchord.pianoweave.sheet.LyricEdits
import com.lumenchord.pianoweave.sheet.LyricLine
import com.lumenchord.pianoweave.sheet.Lyrics
import com.lumenchord.pianoweave.sheet.SectionEdits
import com.lumenchord.pianoweave.sheet.SectionLayout
import com.lumenchord.pianoweave.sheet.SheetScore
import com.lumenchord.pianoweave.sheet.Songbook
import com.lumenchord.pianoweave.sheet.SongbookLine
import com.lumenchord.pianoweave.sheet.SongbookPainter
import com.lumenchord.pianoweave.sheet.SongbookPlan
import com.lumenchord.pianoweave.sheet.SongbookSection
import com.lumenchord.pianoweave.sheet.SongbookSizes
import com.lumenchord.pianoweave.sheet.UnmeteredEditing
import com.lumenchord.pianoweave.ui.components.AppDropdownMenu
import com.lumenchord.pianoweave.ui.components.AppMenuItem
import com.lumenchord.pianoweave.ui.components.RibbonLoader
import com.lumenchord.pianoweave.ui.theme.Ink
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme
import com.lumenchord.pianoweave.ui.viewmodel.ChartEditState
import com.lumenchord.pianoweave.ui.viewmodel.ChartStatus
import com.lumenchord.pianoweave.ui.viewmodel.SheetMusicState
import com.lumenchord.pianoweave.ui.viewmodel.SongChartEdits
import kotlinx.coroutines.delay
import com.lumenchord.pianoweave.str

/** What the chord view can do, from its screen: kept together so the pane's parameters stay readable. */
internal class ChartActions(
    /** Lyrics on (the setting): words were added while it was off. */
    val onShowLyrics: () -> Unit,
    /** Repeated sections by their names only, or in full (the setting). */
    val onFoldRepeats: (Boolean) -> Unit,
    /** Labels a section (blank: the guess back); with the last true, every section with its chords. */
    val onRename: (chart: ChordChart, unitTotal: Int, section: ChartSection, label: String, wholeGroup: Boolean) -> Unit,
    /** Any other edit: [change] gets the edits as kept and the time, and gives what to keep ([what] for the log); [onKept] the chart's edits after it. */
    val onEdit: (what: String, onKept: (ChartEditState) -> Unit, change: (SongChartEdits, Long) -> SongChartEdits) -> Unit,
    /** Back to the generated chart: its sections, its chords, or both. */
    val onReset: (sections: Boolean, chords: Boolean, lyrics: Boolean) -> Unit,
    /** The last edit undone; with a number, only if it is still that one ([ChartEditState.last]). */
    val onUndo: (only: Long?) -> Unit,
    val onRedo: () -> Unit,
    /** Keeps (or, null, forgets) what is typed and not yet kept, so leaving the screen never loses it ([ChartDraft]). */
    val onDraft: (String?) -> Unit = {},
    /** A newer version of the chart, or back to the one before; null where there is none. */
    val onRefresh: (() -> Unit)? = null,
    val onPrevious: (() -> Unit)? = null
)

/**
 * What the user typed and hadn't kept when the chart left the screen (back, another app, the app closed): the thing in
 * hand and the text, written as one line. A valid one is kept on the way out as well; an invalid one only lives here,
 * and comes back, the field open, when the chart is shown again.
 */
internal object ChartDraft {
    fun write(kind: Char, a: Long, b: Int, wholeGroup: Boolean, text: String) = "$kind|$a|$b|${if (wholeGroup) 1 else 0}|$text"

    class Read(val kind: Char, val a: Long, val b: Int, val wholeGroup: Boolean, val text: String)

    fun read(line: String?): Read? {
        val parts = line?.split('|', limit = 5)?.takeIf { it.size == 5 } ?: return null
        val kind = parts[0].singleOrNull()?.takeIf { it in "nbcl" } ?: return null
        return Read(kind, parts[1].toLongOrNull() ?: return null, parts[2].toIntOrNull() ?: return null, parts[3] == "1", parts[4].take(80))
    }
}

/** What the editor has in hand: a section's name, a beat of a bar, or a chord of a chart without bars (by its time). */
private sealed interface Selection {
    data class Name(val start: Int) : Selection
    /** [chord]: a change the editor itself just put there (moved), before the chart shows it. */
    data class Beat(val cell: ChordChartLayout.Cell, val chord: EditedChord? = null) : Selection
    data class Change(val ms: Long) : Selection
    /** A lyric line, by its start (ms); [isNew]: words to be typed where a line has none, kept once there are some. */
    data class Lyric(val startMs: Long, val isNew: Boolean = false) : Selection
}

/** Said after an action, in the edit bar (and by TalkBack). */
/** What was just done; [undoes]: the edit its button takes back, while that is the last one. */
private data class EditStatus(val text: String, val undoes: Long = 0, val serial: Long = System.nanoTime())

/**
 * The song's chord chart, in place of the falling notes or the sheet music, written as a songbook writes it
 * ([SongbookPlan], [SongbookPainter]): one quiet line with the key, tempo and time, then each section's lines, the
 * chords beside the words in bars or over the words ([position]; always over them, or alone, without a steady tempo).
 * The line playing has a soft band, its chord a line under it, and is kept in view; a tap on a line moves the song
 * there, a tap elsewhere plays or pauses.
 *
 * [editing] (the pencil, or a long press on a chord, a name or words) turns the chart into its own editor, playback
 * paused and taps only editing: the edit bar takes the toolbar's place, and what is tapped is outlined, with one slim
 * panel at the foot for what can be done to it. Chords and names are typed where they stand once "Change" is chosen,
 * words at once. No dialogs.
 */
@Composable
internal fun ChordChartPane(
    state: SheetMusicState?,
    editState: ChartEditState,
    editing: Boolean,
    onEditingChange: (Boolean) -> Unit,
    savedDraft: String?,
    headMs: () -> Long,
    isPlaying: Boolean,
    transposeOffset: Int,
    simple: Boolean,
    position: ChordPosition,
    foldRepeats: Boolean,
    showLyrics: Boolean,
    topPadding: Dp,
    /** The chart's first line; hidden with the screen's bars, when its pencil stands in the corner. */
    showHeader: Boolean,
    /** What the bar over the chart shows of it. */
    bar: ChartBar,
    actions: ChartActions,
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
            // The falling notes' stage, as the sheet music has it
            .background(Brush.verticalGradient(listOf(appTheme.palette.stageTop, appTheme.palette.stageMiddle, appTheme.palette.stageBottom)))
    ) {
        val ready = state as? SheetMusicState.Ready
        val chart = (ready?.chart as? ChartStatus.Found)?.chart
        if (ready != null && chart != null) {
            ChartContent(
                score = ready.score,
                chart = chart,
                editState = editState,
                editing = editing,
                onEditingChange = onEditingChange,
                savedDraft = savedDraft,
                headMs = headMs,
                isPlaying = isPlaying,
                semitones = transposeOffset,
                simple = simple,
                position = position,
                foldRepeats = foldRepeats,
                showLyrics = showLyrics,
                topPadding = topPadding,
                showHeader = showHeader,
                bar = bar,
                actions = actions,
                onSeek = onSeek,
                onTap = onTap,
                onDoubleTap = onDoubleTap
            )
            return@Box
        }
        Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures(onTap = { onTap() }, onDoubleTap = { onDoubleTap() }) }) {
            when {
                state is SheetMusicState.Failed -> Problem(state.message, if (state.canRetry) onRetry else null)
                ready != null && ready.chart is ChartStatus.Failed -> {
                    val failed = ready.chart as ChartStatus.Failed
                    Problem(failed.message, if (failed.canRetry) onRetry else null)
                }
                ready != null && ready.chart == ChartStatus.None -> Problem(stringResource(R.string.chords_none), null)
                // Loading, or sheet music kept from before charts, being asked again for its chart
                else -> Column(
                    modifier = Modifier.align(Alignment.Center).padding(top = topPadding),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RibbonLoader(size = 120.dp)
                    Text(stringResource(R.string.chords_loading), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
private fun ChartContent(
    score: SheetScore,
    chart: ChordChart,
    editState: ChartEditState,
    editing: Boolean,
    onEditingChange: (Boolean) -> Unit,
    savedDraft: String?,
    headMs: () -> Long,
    isPlaying: Boolean,
    semitones: Int,
    simple: Boolean,
    position: ChordPosition,
    foldRepeats: Boolean,
    showLyrics: Boolean,
    topPadding: Dp,
    /** The chart's first line; hidden with the screen's bars, when its pencil stands in the corner. */
    showHeader: Boolean,
    bar: ChartBar,
    actions: ChartActions,
    onSeek: (Long) -> Unit,
    onTap: () -> Unit,
    onDoubleTap: () -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val edits = editState.edits
    val metered = chart.metered
    // The lyrics shown (the user's, else the captions'), and the chart as kept (the user's sections and chords on the server's)
    val captions = editState.captions
    val lyricLines = remember(captions, edits.lyrics) { Lyrics.shown(captions, edits.lyrics) }
    val chartLyrics = if (showLyrics) lyricLines else emptyList()
    val (base, fitted) = remember(score, chart, edits, chartLyrics) { ChordChartLayout.shown(score, chart, edits.layout, edits.chords, chartLyrics) }
    // Lines written as a chord sheet with words: where there are words, or while editing (to add some). Without any the
    // setting changes nothing, so a song looks the same, and takes words, whatever is set
    val lyricsMode = if (lyricLines.isEmpty()) editing else showLyrics
    val serverUnits = if (chart.unitIsBars) score.measures.size else chart.changes.size
    // The user's layout as the editor changes it (made from the chart's at the first edit): what each tool can do
    val editable = remember(chart, edits) { SectionLayout.editable(chart, serverUnits, edits.layout, 0) }

    var selection by remember { mutableStateOf<Selection?>(null) }
    var field by remember { mutableStateOf(TextFieldValue("")) }
    // Whether what is in hand is being typed: words at once, chords and names once "Change" is chosen
    var fieldOpen by remember { mutableStateOf(false) }
    // The field's text when it was opened: unchanged, nothing is kept
    var initial by remember { mutableStateOf("") }
    var wholeGroup by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<EditStatus?>(null) }
    val numbered = { name: String, n: Int -> context.getString(R.string.section_numbered, name, n) }

    // Repeats opened or folded by hand, by section index; the rest as the setting says (shown by default)
    val toggled = remember(base, foldRepeats) { mutableStateMapOf<Int, Boolean>() }
    fun isOpen(section: Int) = toggled[section] ?: !foldRepeats

    // -- What is typed, shown at once --------------------------------------------------------------------------------

    /** The place the chord in hand is anchored: a beat's grid step, or ms without bars. */
    fun placeOf(s: Selection?): Int? = when (s) {
        is Selection.Beat -> base.bars.getOrNull(s.cell.bar)?.stepOf(s.cell.beat)
        is Selection.Change -> s.ms.toInt()
        else -> null
    }
    val typing = selection is Selection.Beat || selection is Selection.Change
    val typed = if (typing && field.text.trim() != initial) ChordInput.parse(field.text, semitones) else null
    val invalid = typing && field.text.isNotBlank() && field.text.trim() != initial && typed == null
    val previewPlace = placeOf(selection)
    val layout = remember(base, typed, previewPlace) {
        if (typed == null || previewPlace == null) base
        else ChordChartLayout.shown(score, chart, edits.layout, ChordEditing.write(edits.chords, metered, previewPlace, typed, Long.MAX_VALUE / 2), chartLyrics).first
    }.let { shown -> remember(shown, simple, editing) { if (editing) shown else shown.merged(simple) } }

    /** The chord at a beat, written out in full as the field starts with it (moved as shown); empty on a dot. */
    fun beatText(cell: ChordChartLayout.Cell): String {
        val bar = base.bars.getOrNull(cell.bar) ?: return ""
        val c = bar.cells[cell.beat]
        return if (c >= 0) ChordSymbols.symbol(base.chart.chords[c], false, semitones, base.fifthsAt(bar.index)) else ""
    }
    fun changeIndex(ms: Long) = base.chart.changes.indexOfFirst { kotlin.math.abs(it.ms - ms) <= 5 }
    fun changeText(ms: Long): String {
        val change = base.chart.changes.getOrNull(changeIndex(ms)) ?: return ""
        return change.chord?.let { ChordSymbols.symbol(base.chart.chords[it], false, semitones, base.chart.key.fifths) } ?: ""
    }
    fun chordName(chord: EditedChord, fifths: Int): String {
        val moved = SheetMoved(semitones, fifths)
        return ChordSymbols.pitchName(chord.rootPc + semitones, moved) + chord.quality +
            (chord.bassPc?.let { "/" + ChordSymbols.pitchName(it + semitones, moved) } ?: "")
    }

    // A section's name as shown: the one being typed (for its group too, when it names the group), else its own
    fun nameOf(index: Int): String {
        val section = layout.sections[index]
        val s = selection as? Selection.Name ?: return ChartText.sectionName(context, section)
        val target = layout.sections.firstOrNull { it.start == s.start } ?: return ChartText.sectionName(context, section)
        val text = SectionLayout.clean(field.text)
        if (text.isEmpty()) return ChartText.sectionName(context, section)
        return when {
            section.start == s.start && !wholeGroup -> text
            wholeGroup && section.group == target.group -> {
                val members = layout.sections.filter { it.group == target.group }
                if (members.size > 1) numbered(text, members.indexOf(section) + 1) else text
            }
            else -> ChartText.sectionName(context, section)
        }
    }

    // -- Keeping edits -----------------------------------------------------------------------------------------------

    fun say(text: String) { status = EditStatus(text) }
    fun edit(what: String, message: String, change: (SongChartEdits, Long) -> SongChartEdits) {
        actions.onEdit(what, {}, change)
        say(message)
    }
    /**
     * The user's unit at shown unit [shown]: the bar itself, or, without bars (where the user's sections count the
     * chart's own changes and the chords shown may be the user's), the chart's change found by time.
     */
    fun unitOf(shown: Int): Int = if (chart.unitIsBars) shown
        else base.chart.changes.getOrNull(shown)?.let { UnmeteredEditing.unitAt(chart, it.ms) } ?: serverUnits
    /** The shown unit where the user's unit [unit] starts. */
    fun shownUnitOf(unit: Int): Int = if (chart.unitIsBars) unit
        else chart.changes.getOrNull(unit)?.let { c -> base.chart.changes.indexOfFirst { it.ms >= c.ms - 5 }.takeIf { it >= 0 } } ?: base.chart.changes.size
    /** The index in the user's [l] of the section holding shown unit [start], or -1. */
    fun layoutIndex(l: SectionLayout, start: Int): Int = unitOf(start).let { u -> l.sections.indexOfFirst { u in it.start until it.end } }
    fun sectionEdit(what: String, message: String, start: Int, op: (SectionLayout, Int, Long) -> SectionLayout) =
        edit(what, message) { e, now ->
            val l = SectionLayout.editable(chart, serverUnits, e.layout, now)
            val i = layoutIndex(l, start)
            if (i < 0) e else e.copy(layout = op(l, i, now))
        }

    /** The chord [text] kept at the beat or change in hand (blank: its change removed). */
    fun keepChord(text: String) {
        val s = selection
        val place = placeOf(s) ?: return
        val clean = text.trim()
        if (clean == initial) return
        if (clean.isEmpty()) {
            val hasChange = when (s) {
                is Selection.Beat -> base.bars[s.cell.bar].changed[s.cell.beat] || s.chord != null
                is Selection.Change -> changeIndex(s.ms) >= 0
                else -> false
            }
            if (hasChange) edit("remove chord", context.getString(R.string.status_chord_removed)) { e, now ->
                e.copy(chords = ChordEditing.remove(e.chords, metered, place, now))
            }
            initial = ""
            if (s is Selection.Beat) selection = s.copy(chord = null)
            return
        }
        val chord = ChordInput.parse(clean, semitones) ?: return
        val shown = clean
        val message = if (s is Selection.Beat) context.getString(R.string.status_chord_set, shown, base.bars[s.cell.bar].number)
            else context.getString(R.string.status_chord_set_unmetered, shown)
        edit("write chord", message) { e, now -> e.copy(chords = ChordEditing.write(e.chords, metered, place, chord, now)) }
        initial = clean
        if (s is Selection.Beat) selection = s.copy(chord = chord)
    }

    /** [message] of words just added: where the setting had lyrics off, that they are on now (or they'd seem lost). */
    fun shownAgain(message: String) = if (showLyrics) message else context.getString(R.string.lyrics_shown_again, message)

    /**
     * The lyrics made anew by [change] (it gets the lines shown now: read again under the edit lock, after any sync),
     * kept as the user's own.
     */
    fun lyricEdit(what: String, message: String, change: (List<LyricLine>) -> List<LyricLine>) {
        edit(what, shownAgain(message)) { e, now ->
            val lines = Lyrics.shown(captions, e.lyrics)
            val next = change(lines)
            if (next == lines) e else e.copy(lyrics = LyricEdits(now, next))
        }
        if (!showLyrics) actions.onShowLyrics()
    }

    /** The words typed for the lyric line in hand (blank: the line removed; a new line kept only with words). */
    fun keepLyric(text: String) {
        val s = selection as? Selection.Lyric ?: return
        val clean = Lyrics.cleanText(text)
        if (clean == Lyrics.cleanText(initial)) return
        if (s.isNew) {
            if (clean.isEmpty()) return
            lyricEdit("add lyric", context.getString(R.string.status_lyric_added)) { Lyrics.add(it, s.startMs, clean) }
            selection = s.copy(isNew = false)
        } else lyricEdit("lyric text", context.getString(if (clean.isEmpty()) R.string.status_lyric_removed else R.string.status_lyric_set)) {
            Lyrics.withText(it, Lyrics.indexAt(it, s.startMs), clean)
        }
        initial = clean
    }

    /** Keeps what the field holds (a valid name or chord); an invalid chord is left, as the field said. */
    fun commit() {
        when (val s = selection) {
            is Selection.Name -> {
                val section = base.sections.firstOrNull { it.start == s.start } ?: return
                val text = SectionLayout.clean(field.text)
                if (text != ChartText.sectionName(context, section) || wholeGroup) {
                    actions.onRename(chart, serverUnits, section, text, wholeGroup)
                    say(context.getString(R.string.status_renamed, text.ifEmpty { ChartText.suggestedName(context, section) }))
                }
                initial = text
            }
            is Selection.Beat, is Selection.Change -> keepChord(field.text)
            is Selection.Lyric -> keepLyric(field.text)
            null -> {}
        }
    }

    // Whether a draft of this song is written down (see flush)
    var draftStored by remember { mutableStateOf(savedDraft != null) }

    // Bumped when a field should take the cursor (and the keyboard); not when a tool changes the thing in hand
    var focusSerial by remember { mutableIntStateOf(0) }
    // The turn each field takes once: a field that appears again doesn't call the keyboard, unless it stands in for the
    // one being typed in (the chart laid out anew under it), which had the cursor until just now
    val focusTaken = remember { intArrayOf(0) }
    val focusLostAt = remember { longArrayOf(0L) }
    val focusTurn = FocusTurn(focusSerial, onFocus = { focusLostAt[0] = if (it) Long.MAX_VALUE else minOf(focusLostAt[0], SystemClock.uptimeMillis()) }) {
        if (focusTaken[0] != focusSerial) { focusTaken[0] = focusSerial; true }
        else focusLostAt[0] == Long.MAX_VALUE || SystemClock.uptimeMillis() - focusLostAt[0] < 300
    }

    fun open(next: Selection?, text: String? = null, focus: Boolean = true) {
        // A draft written down on the way out is spent once the field it came from closes or moves on
        if (draftStored) {
            actions.onDraft(null)
            draftStored = false
        }
        if (next == null) fieldOpen = false
        else if (focus) {
            focusSerial++
            fieldOpen = true
        }
        selection = next
        wholeGroup = false
        val start = text ?: when (next) {
            is Selection.Name -> base.sections.firstOrNull { it.start == next.start }?.let { ChartText.sectionName(context, it) }.orEmpty()
            is Selection.Beat -> beatText(next.cell)
            is Selection.Change -> changeText(next.ms)
            is Selection.Lyric -> lyricLines.getOrNull(Lyrics.indexAt(lyricLines, next.startMs))?.text.orEmpty()
            null -> ""
        }
        initial = start
        // All of it selected: typing replaces it, as a tap into a cell of a sheet would
        field = TextFieldValue(start, TextRange(0, start.length))
    }

    /** Typed in and not yet kept. */
    fun dirty() = selection != null && (field.text.trim() != initial || (selection is Selection.Name && wholeGroup))

    /**
     * What is typed is never dropped by moving on: a chord the chart can't write keeps the field (and says why) until it
     * is fixed or cleared. Returns whether the field may close.
     */
    fun mayClose(): Boolean {
        if (!invalid) return true
        say(context.getString(R.string.chord_invalid_kept))
        return false
    }

    fun select(next: Selection?, text: String? = null) {
        if (next == selection) {
            if (next != null && !fieldOpen) open(next)
            return
        }
        if (!mayClose()) return
        commit()
        // A chord or a name is outlined first, with its panel; words are typed in at once
        fieldOpen = false
        open(next, text, focus = next is Selection.Lyric)
    }

    fun startEditing(next: Selection?) {
        if (!editing) {
            onEditingChange(true)
        }
        select(next)
    }

    fun finishEditing() {
        if (!mayClose()) return
        commit()
        open(null)
        onEditingChange(false)
    }

    // -- Never losing what is typed ----------------------------------------------------------------------------------

    /** What is typed and not kept, as a [ChartDraft] line; null when there is none. */
    fun draftLine(): String? {
        val s = selection ?: return null
        if (!dirty()) return null
        return when (s) {
            is Selection.Name -> ChartDraft.write('n', s.start.toLong(), 0, wholeGroup, field.text)
            is Selection.Beat -> ChartDraft.write('b', s.cell.bar.toLong(), s.cell.beat, false, field.text)
            is Selection.Change -> ChartDraft.write('c', s.ms, 0, false, field.text)
            is Selection.Lyric -> ChartDraft.write('l', s.startMs, if (s.isNew) 1 else 0, false, field.text)
        }
    }

    /** Leaving (another screen, another app, closed): what is typed is written down first, then kept if it can be. */
    fun flush() {
        val line = draftLine()
        actions.onDraft(line)
        draftStored = line != null
        if (line != null && !invalid) commit()
    }

    /** [line], left when the chart was last shown, back in its field; unless the chart already shows it (kept on the way out). */
    fun restore(line: String) {
        val d = ChartDraft.read(line) ?: return actions.onDraft(null)
        val next = when (d.kind) {
            'n' -> Selection.Name(d.a.toInt()).takeIf { n -> base.sections.any { it.start == n.start } }
            'b' -> ChordChartLayout.Cell(d.a.toInt(), d.b).takeIf { c -> base.bars.getOrNull(c.bar)?.cells?.indices?.contains(c.beat) == true }
                ?.let { Selection.Beat(it) }
            'l' -> Selection.Lyric(d.a, isNew = d.b == 1).takeIf { it.isNew || Lyrics.indexAt(lyricLines, d.a) >= 0 }
            else -> Selection.Change(d.a).takeIf { changeIndex(d.a) >= 0 }
        } ?: return actions.onDraft(null)
        open(next, focus = true)
        val kept = when (next) {
            is Selection.Name -> SectionLayout.clean(d.text) == SectionLayout.clean(initial) && !d.wholeGroup
            is Selection.Lyric -> Lyrics.cleanText(d.text) == Lyrics.cleanText(initial)
            else -> d.text.trim() == initial || ChordInput.parse(d.text, semitones)?.let { it == ChordInput.parse(initial, semitones) } == true
        }
        if (kept) {
            open(null)
            actions.onDraft(null)
            return
        }
        if (!editing) onEditingChange(true)
        // Still written down until its field closes: a crash now loses nothing either
        actions.onDraft(line)
        draftStored = true
        field = TextFieldValue(d.text, TextRange(d.text.length))
        wholeGroup = d.wholeGroup
        say(context.getString(R.string.edit_draft_back))
    }

    var restored by remember { mutableStateOf(false) }
    // Once the song's edits and lyrics are read (not the empty state shown before them): a draft is matched against them
    val loaded = editState !== ChartEditState.NONE
    LaunchedEffect(base, loaded) {
        if (restored || !loaded) return@LaunchedEffect
        restored = true
        savedDraft?.let { restore(it) }
    }
    // Written down while typing too (a moment after the last key), so even a crash or a killed app loses nothing
    LaunchedEffect(field.text, wholeGroup, selection) {
        delay(400)
        draftLine()?.let {
            actions.onDraft(it)
            draftStored = true
        }
    }
    val flushNow by rememberUpdatedState { flush() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) flushNow() }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            flushNow()
        }
    }

    // After an undo, a reset, a sync: a field not typed in shows the chart as it now is
    LaunchedEffect(base) {
        val s = selection ?: return@LaunchedEffect
        if (field.text.trim() != initial) return@LaunchedEffect
        when (s) {
            is Selection.Beat -> {
                val bar = base.bars.getOrNull(s.cell.bar) ?: return@LaunchedEffect open(null)
                // Once the chart shows what the editor put there, it is the chart's word again
                val next = if (bar.changed[s.cell.beat]) s.copy(chord = null) else s
                selection = next
                if (s.chord == null || bar.changed[s.cell.beat]) open(next, focus = false)
            }
            is Selection.Change -> if (changeIndex(s.ms) < 0) open(null) else open(s, focus = false)
            is Selection.Lyric -> if (s.isNew) Unit else if (Lyrics.indexAt(lyricLines, s.startMs) < 0) open(null) else open(s, focus = false)
            is Selection.Name -> if (base.sections.none { it.start == s.start }) {
                // Its first bar moved, or it is gone: kept only while it is there
                if (layout.sections.none { it.start == s.start }) open(null)
            } else if (!wholeGroup) open(s, focus = false)
        }
    }
    // Only when editing ends (not as the chart first shows: a draft may be coming back then)
    var wasEditing by remember { mutableStateOf(editing) }
    LaunchedEffect(editing) {
        val ended = wasEditing && !editing
        wasEditing = editing
        if (ended) {
            // Left by the screen (another view chosen in Settings): what is typed is kept first
            if (dirty()) flush()
            open(null)
        }
    }
    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(status) {
        val shown = status ?: return@LaunchedEffect
        delay(
            if (shown.undoes == 0L) 4_000
            else accessibility?.calculateRecommendedTimeoutMillis(UNDO_MS, containsIcons = false, containsText = true, containsControls = true) ?: UNDO_MS
        )
        if (status == shown) status = null
    }

    // -- Chord and section tools -------------------------------------------------------------------------------------

    /**
     * Where the chord in hand can move a beat: the next beat that holds no change of its own. A chord moves between its
     * neighbours, never over one (which it would wipe out on its way); across bar lines and sections it moves freely.
     */
    fun moveTarget(beats: Int): ChordChartLayout.Cell? {
        val s = selection as? Selection.Beat ?: return null
        val target = base.cellAfter(s.cell, beats) ?: return null
        return target.takeIf { !base.bars[it.bar].changed[it.beat] }
    }

    /** Whether the chord in hand can move [beats] beats (between its neighbours; without bars, on the score's beat grid). */
    fun canMoveBy(beats: Int): Boolean = when (val s = selection) {
        is Selection.Beat -> moveTarget(beats) != null
        is Selection.Change -> changeIndex(s.ms).let { i -> i >= 0 && UnmeteredEditing.moveTarget(score, base.chart.changes, i, beats) != null }
        else -> false
    }

    /** Without bars: the chord in hand moved [beats] beats along the score's grid, by its time. */
    fun moveChange(s: Selection.Change, beats: Int) {
        val i = changeIndex(s.ms)
        val change = base.chart.changes.getOrNull(i) ?: return
        val chord = typed ?: change.chord?.let { ChordEditing.of(base.chart.chords[it]) } ?: return
        val to = UnmeteredEditing.moveTarget(score, base.chart.changes, i, beats) ?: return
        val from = change.ms
        edit("move chord", context.getString(R.string.status_chord_moved_to, ChordChartLayout.clock(to))) { e, now ->
            e.copy(chords = ChordEditing.move(e.chords, false, from.toInt(), to.toInt(), chord, now,
                chartHasFrom = chart.changes.any { kotlin.math.abs(it.ms - from) <= 5 }))
        }
        val text = chordName(chord, chart.key.fifths)
        selection = Selection.Change(to)
        initial = text
        field = TextFieldValue(text, TextRange(0, text.length))
    }

    /** A chord added a beat after the one in hand (the same chord, its name ready to be typed over). */
    fun addChordAfter() {
        if (!mayClose()) return
        (selection as? Selection.Beat)?.let { s ->
            val target = moveTarget(1) ?: return
            val bar = base.bars[s.cell.bar]
            val chord = typed ?: s.chord ?: bar.cells[s.cell.beat].takeIf { it >= 0 }?.let { ChordEditing.of(base.chart.chords[it]) } ?: return
            commit()
            edit("add chord", context.getString(R.string.status_chord_added)) { e, now ->
                e.copy(chords = ChordEditing.write(e.chords, true, base.bars[target.bar].stepOf(target.beat), chord, now))
            }
            return open(Selection.Beat(target, chord), chordName(chord, base.fifthsAt(target.bar)))
        }
        val s = selection as? Selection.Change ?: return
        commit()
        val i = changeIndex(s.ms)
        val change = base.chart.changes.getOrNull(i) ?: return
        val chord = change.chord?.let { ChordEditing.of(base.chart.chords[it]) } ?: return
        val to = UnmeteredEditing.moveTarget(score, base.chart.changes, i, 1) ?: return
        edit("add chord", context.getString(R.string.status_chord_added)) { e, now -> e.copy(chords = ChordEditing.write(e.chords, false, to.toInt(), chord, now)) }
        open(Selection.Change(to), chordName(chord, chart.key.fifths))
    }

    // -- Lyric tools ---------------------------------------------------------------------------------------------------

    /** Where the lyric line starting at [startMs] can start [beats] beats on (on the score's beat grid), or [bars] bars on (at a bar line). */
    fun lyricTarget(startMs: Long, beats: Int = 0, bars: Int = 0): Long? {
        if (beats != 0) {
            var ms = startMs
            repeat(kotlin.math.abs(beats)) { ms = UnmeteredEditing.nextBeat(score, ms, beats > 0) ?: return null }
            return ms
        }
        if (!metered || base.bars.isEmpty()) return null
        val b = base.barAt(startMs).coerceIn(0, base.bars.size - 1)
        val target = when {
            bars > 0 -> b + 1
            startMs > base.bars[b].startMs + 5 -> b
            else -> b - 1
        }
        return base.bars.getOrNull(target)?.startMs
    }

    fun canMoveLyric(beats: Int = 0, bars: Int = 0): Boolean {
        val s = selection as? Selection.Lyric ?: return false
        val index = Lyrics.indexAt(lyricLines, s.startMs).takeIf { it >= 0 } ?: return false
        val to = lyricTarget(s.startMs, beats, bars) ?: return false
        return Lyrics.moveStart(lyricLines, index, to) != lyricLines
    }

    /** The line in hand moved (its words as typed kept first): it starts at the beat or bar line chosen. */
    fun moveLyric(beats: Int = 0, bars: Int = 0) {
        val s = selection as? Selection.Lyric ?: return
        if (s.isNew || !canMoveLyric(beats, bars)) return
        val to = lyricTarget(s.startMs, beats, bars) ?: return
        val text = field.text
        lyricEdit("move lyric", context.getString(R.string.status_lyric_moved, ChordChartLayout.clock(to))) { lines ->
            val i = Lyrics.indexAt(lines, s.startMs)
            Lyrics.moveStart(Lyrics.withText(lines, i, text).takeIf { Lyrics.cleanText(text).isNotEmpty() } ?: lines, i, to)
        }
        selection = Selection.Lyric(to)
        initial = Lyrics.cleanText(text)
    }

    /** The line in hand split where the cursor is: the rest a line from a beat between, as far in as the words. */
    fun splitLyric() {
        val s = selection as? Selection.Lyric ?: return
        val index = Lyrics.indexAt(lyricLines, s.startMs).takeIf { it >= 0 && !s.isNew } ?: return
        val text = field.text
        val at = field.selection.start.coerceIn(0, text.length)
        val line = lyricLines[index]
        val until = lyricLines.getOrNull(index + 1)?.startMs ?: line.endMs ?: (line.startMs + 4_000)
        val near = line.startMs + (until - line.startMs) * at / text.length.coerceAtLeast(1)
        val beat = UnmeteredEditing.nextBeat(score, near + 1, later = false)?.takeIf { it > line.startMs }
            ?: UnmeteredEditing.nextBeat(score, near, later = true)?.takeIf { it < until }
            ?: near.coerceIn(line.startMs + 1, until - 1)
        lyricEdit("split lyric", context.getString(R.string.status_lyric_split)) { lines ->
            val i = Lyrics.indexAt(lines, s.startMs)
            Lyrics.split(Lyrics.withText(lines, i, text), i, at, beat)
        }
        val tail = Lyrics.cleanText(text.drop(at))
        open(Selection.Lyric(beat), tail)
    }

    fun joinLyric() {
        val s = selection as? Selection.Lyric ?: return
        val index = Lyrics.indexAt(lyricLines, s.startMs).takeIf { it >= 0 && !s.isNew } ?: return
        val next = lyricLines.getOrNull(index + 1) ?: return
        val text = field.text
        lyricEdit("join lyrics", context.getString(R.string.status_lyric_joined)) { lines ->
            val i = Lyrics.indexAt(lines, s.startMs)
            Lyrics.joinNext(Lyrics.withText(lines, i, text), i)
        }
        val joined = Lyrics.cleanText(text + " " + next.text)
        initial = joined
        field = TextFieldValue(joined, TextRange(text.length))
    }

    fun removeLyric() {
        val s = selection as? Selection.Lyric ?: return
        if (s.isNew) return open(null)
        lyricEdit("remove lyric", context.getString(R.string.status_lyric_removed)) { lines ->
            Lyrics.remove(lines, Lyrics.indexAt(lines, s.startMs))
        }
        open(null)
    }

    /**
     * Lyrics pasted from the clipboard (copied from anywhere: no dialog): one line to each line's timing as the lyrics
     * have them now, or, without any, to the chart's own lines; then moved and split as needed.
     */
    fun pasteLyrics() {
        if (!mayClose()) return
        commit()
        val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
        val text = runCatching { clipboard?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString() }.getOrNull().orEmpty()
        if (text.isBlank()) return say(context.getString(R.string.lyrics_paste_empty))
        val extra = if (metered) base.bars.indices.step(ChordChartLayout.WORDLESS_LINE).map { base.bars[it].startMs }
            else base.lineBlocks.flatMap { b -> b.lines.map { base.chart.changes[it.first()].ms } }
        var isReplacing = false
        var count = 0
        actions.onEdit("paste lyrics", { state ->
            // Nothing is said of a paste that couldn't be kept; the same lines again have nothing to undo
            if (count > 0) {
                status = EditStatus(
                    shownAgain(context.resources.getQuantityString(if (isReplacing) R.plurals.status_lyrics_replaced else R.plurals.status_lyrics_pasted, count, count)), undoes = state.kept)
                if (!showLyrics) actions.onShowLyrics()
            }
        }) { e, now ->
            val lines = Lyrics.shown(captions, e.lyrics)
            val next = Lyrics.paste(text, lines.map { it.startMs }, extra)
            isReplacing = lines.isNotEmpty()
            count = next.size
            if (next.isEmpty() || next == lines) e else e.copy(lyrics = LyricEdits(now, next))
        }
        open(null)
    }

    fun moveChord(beats: Int) {
        // What is typed goes along, so it must be a chord first
        if (!mayClose()) return
        (selection as? Selection.Change)?.let { return moveChange(it, beats) }
        val s = selection as? Selection.Beat ?: return
        val bar = base.bars.getOrNull(s.cell.bar) ?: return
        val current = bar.cells[s.cell.beat].takeIf { it >= 0 && bar.changed[s.cell.beat] }?.let { ChordEditing.of(base.chart.chords[it]) }
        val chord = typed ?: s.chord ?: current ?: return
        val target = moveTarget(beats) ?: return
        val from = bar.stepOf(s.cell.beat)
        val to = base.bars[target.bar].stepOf(target.beat)
        val hadChange = s.chord != null || current != null
        edit("move chord", context.getString(R.string.status_chord_moved, base.bars[target.bar].number, base.bars[target.bar].beatNumber(target.beat))) { e, now ->
            e.copy(chords = if (hadChange) ChordEditing.move(e.chords, true, from, to, chord, now, chartHasFrom = chart.changes.any { it.start == from })
                else ChordEditing.write(e.chords, true, to, chord, now))
        }
        val text = chordName(chord, base.fifthsAt(target.bar))
        selection = Selection.Beat(target, chord)
        initial = text
        field = TextFieldValue(text, TextRange(0, text.length))
    }

    fun removeChord() {
        val place = placeOf(selection) ?: return
        edit("remove chord", context.getString(R.string.status_chord_removed)) { e, now -> e.copy(chords = ChordEditing.remove(e.chords, metered, place, now)) }
        (selection as? Selection.Beat)?.let { selection = it.copy(chord = null) }
        initial = ""
        field = TextFieldValue("")
    }

    fun revertChord() {
        val place = placeOf(selection) ?: return
        edit("revert chord", context.getString(R.string.status_chord_reverted)) { e, now -> e.copy(chords = ChordEditing.revert(e.chords, metered, place, now)) }
        (selection as? Selection.Beat)?.let { selection = it.copy(chord = null) }
        // The field shows the chart's chord once it is back (LaunchedEffect(base))
        field = field.copy(text = initial)
    }

    // What was typed is dropped; the thing in hand stays, showing the chart as it comes back
    fun dropDraft() = open((selection as? Selection.Beat)?.copy(chord = null) ?: selection, focus = false)
    fun undo(only: Long? = null) {
        dropDraft()
        actions.onUndo(only)
        say(context.getString(R.string.status_undone))
    }
    fun redo() {
        dropDraft()
        actions.onRedo()
        say(context.getString(R.string.status_redone))
    }

    // -- The view ----------------------------------------------------------------------------------------------------

    val rootFocus = remember { FocusRequester() }
    // Also when a field closes, which had it: Ctrl+Z right after a chord is typed undoes it
    LaunchedEffect(editing, fieldOpen) { if (!fieldOpen) runCatching { rootFocus.requestFocus() } }
    // Back puts down what is in hand, keeping what was typed (a chord the chart can't write stays, and says why)
    BackHandler(enabled = editing) {
        if (selection != null) select(null) else finishEditing()
    }

    var dockHeight by remember { mutableIntStateOf(0) }
    val tapFree by rememberUpdatedState { if (editing) select(null) else onTap() }
    var paneBottom by remember { mutableStateOf(0f) }
    // Chords go over words; with none shown, a song with bars has its bars only
    val over = !metered || position == ChordPosition.ABOVE && lyricsMode && lyricLines.isNotEmpty()
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val painter = rememberSongbookPainter(if (!isSongbookWide()) SongbookSizes.PHONE else if (isLandscape && over) SongbookSizes.TABLET_WIDE else SongbookSizes.TABLET)
    // On a wide screen the chart's facts and its pencil are in the bar over it, not on a line of their own
    val facts = chartFactsLine(score, chart, semitones)
    SideEffect {
        bar.facts = facts
        bar.onEdit = { startEditing(null) }
    }
    val hasTop = (showHeader || editing) && !isLandscape
    val sizes = painter.sizes
    val imeBottom = WindowInsets.ime.getBottom(density)
    val windowHeight = LocalWindowInfo.current.containerSize.height
    val coveredPx = (paneBottom - (windowHeight - imeBottom)).coerceAtLeast(0f)

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { paneBottom = it.boundsInWindow().bottom }
            // Taps on the chart's free space: play or pause; while editing, put down what is in hand
            .pointerInput(editing) {
                detectTapGestures(
                    onTap = { tapFree() },
                    onDoubleTap = { if (!editing) onDoubleTap() }
                )
            }
            // A keyboard: undo and redo as anywhere else, Escape puts down, Alt+arrows move a chord
            .onPreviewKeyEvent { event ->
                if (bar.pages > 1 && event.type == KeyEventType.KeyDown && (event.key == Key.PageUp || event.key == Key.PageDown)) {
                    bar.onTurn(if (event.key == Key.PageDown) 1 else -1)
                    return@onPreviewKeyEvent true
                }
                if (!editing || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when {
                    event.isCtrlPressed && (event.key == Key.Z && event.isShiftPressed || event.key == Key.Y) -> { redo(); true }
                    event.isCtrlPressed && event.key == Key.Z -> { undo(); true }
                    // Escape as Back: puts down what is in hand, keeping what was typed
                    event.key == Key.Escape -> { if (selection != null) select(null) else finishEditing(); true }
                    event.isAltPressed && event.key == Key.DirectionLeft -> { moveChord(-1); true }
                    event.isAltPressed && event.key == Key.DirectionRight -> { moveChord(1); true }
                    else -> false
                }
            }
            .focusRequester(rootFocus)
            .focusable()
    ) {
        // A phone on its side with the keyboard up leaves a strip: the edit bar makes room there for the field being
        // typed in, and comes back with the room
        val compactTyping = editing && fieldOpen && imeBottom > 0 && maxHeight - with(density) { coveredPx.toDp() } < COMPACT_HEIGHT
        val top = if (compactTyping) 8.dp else topPadding

        // Clear of a cutout or the system's bars on either side
        val direction = LocalLayoutDirection.current
        val sides = WindowInsets.safeDrawing.asPaddingValues()
        val edgeStart = maxOf(sizes.margin.dp, sides.calculateStartPadding(direction) + 12.dp)
        val edgeEnd = maxOf(sizes.margin.dp, sides.calculateEndPadding(direction) + 12.dp)
        // A screen on its side: what is in hand has its panel beside the chart, its room kept while editing
        val isPanelBeside = editing && isLandscape
        val panelWidth = if (isPanelBeside) (if (painter.isTablet) PANEL_WIDTH_TABLET else PANEL_WIDTH) + maxOf(12.dp, sides.calculateEndPadding(direction)) else 0.dp
        val widest = (maxWidth - edgeStart - (if (isPanelBeside) panelWidth + 24.dp else edgeEnd)).let {
            // Not stretched: words stay near their chords
            if (!isLandscape || over && painter.isTablet || !lyricsMode || lyricLines.isEmpty()) it
            else it.coerceAtMost(if (over) 540.dp else if (painter.isTablet) 860.dp else 700.dp)
        }
        val most = with(density) { widest.toPx() }
        val simpleNow = simple && !editing

        val sections = remember(layout, lyricsMode, over, editing, foldRepeats, toggled.toMap()) { SongbookPlan.sections(layout, lyricsMode, over, editing) { !isOpen(it) } }
        val heldCell = (selection as? Selection.Beat)?.cell
        val names = sections.map { s -> s.section?.let { nameOf(it) } }
        // Its bars, one column the whole song through, set once; then what stands on each section's name's line
        // Over the words on a tablet: pages of two columns, as a songbook's, where the lines fit them, if need be in
        // smaller type, and so are the bars of a song without any; one column where all the words then stand on one page
        val isPlain = sections.none { it.hasWords }
        val isPaged = painter.isTablet && (over || isPlain)
        val columnGap = with(density) { COLUMN_GAP.toPx() }
        val usual = painter
        val columnType = remember(usual, layout, sections, simpleNow, semitones, isPaged, most, maxHeight) {
            if (!isPaged || !isPlain && usual.heightOver(layout, sections, most, simpleNow, semitones) <= with(density) { (maxHeight - ONE_PAGE_LESS).toPx() }) null
            else usual.columnType(layout, sections, (most - columnGap) / 2, simpleNow, semitones)
        }
        val columns = if (columnType == null) 1 else 2
        val painter = if (columnType == null || columnType == 1f) usual else rememberSongbookPainter(remember(usual, columnType) { usual.sizes.smaller(columnType) })
        val room = if (columns == 2) (most - columnGap) / 2 else most
        val song = remember(painter, layout, sections, room, simpleNow, semitones, heldCell?.bar, over, isLandscape) {
            painter.song(layout, sections, room, simpleNow, semitones, heldCell?.bar, over, atEnd = !painter.isTablet && !isLandscape, isWide = if (isPaged) columns == 1 else isLandscape)
        }
        // What is left of a wide screen on both sides
        val spare = (maxWidth - edgeStart - (if (isPanelBeside) panelWidth + 24.dp else edgeEnd) - widest) / 2
        val start = edgeStart + spare
        val end = (if (isPanelBeside) panelWidth + 24.dp else edgeEnd) + spare
        // No words anywhere: equal bars, or columns of chords, in larger type
        val plain = song.plain
        val rowGap = if (plain) sizes.plainGap else sizes.rowGap
        val sectionGap = if (plain) sizes.plainSectionGap else sizes.sectionGap
        // Repeats by name only are a list of names: one under another, not sections apart
        fun sectionSpace(i: Int) = if (!sections[i].nameOnly) sectionGap else if (i > 0 && sections[i - 1].nameOnly) sectionGap * 0.3f else sectionGap * 0.7f
        val sets = remember(song, names) {
            sections.mapIndexed { i, s -> sectionSet(painter, layout, s, names[i], song, room, simpleNow, semitones) }
        }
        val items = remember(sections, sets) { chartItems(painter, layout, sections, song, sets, room, simpleNow, semitones) }
        val overSets = remember(painter, layout, sections, sets, room, simpleNow, semitones) { HashMap<SongbookLine, SongbookPainter.SetLine>() }
        fun overSet(item: ChartItem): SongbookPainter.SetLine = item.line!!.let { line ->
            overSets.getOrPut(line) {
                painter.over(layout, line, line.lyrics.firstOrNull()?.let { layout.lyrics[it].text }, if (item is ChartItem.Heading) sets[item.section].inlineRoom else room, simpleNow, semitones, plain = plain)
            }
        }
        fun heightOf(item: ChartItem): Float = song.gridOf(item.line!!)?.height(item.line!!.bars) ?: overSet(item).height
        // A chorus by the name it shows: the user's, else the chart's guess
        val chorusWord = stringResource(R.string.section_chorus)
        val boxed = remember(items, names, chorusWord) {
            items.map { item ->
                names[item.section]?.startsWith(chorusWord, ignoreCase = true) == true && !(item is ChartItem.Heading && sections[item.section].nameOnly)
            }
        }

        // -- Where the song is: the line playing, its beat, and the chord sounding there

        /** The place shown for [ms] of the song: the same bar of the first pass, in a section shown by one pass. */
        fun shownMs(ms: Long): Long {
            if (!metered || layout.bars.isEmpty()) return ms
            val bar = layout.barAt(ms)
            val s = layout.sectionOf(bar)
            if (s < 0 || sections.none { it.section == s && it.onePass }) return ms
            return layout.bars[layout.shownBar(bar, folded = true)].startMs + (ms - layout.bars[bar].startMs)
        }
        val currentItem by remember(items, layout) {
            derivedStateOf {
                val ms = shownMs(headMs())
                val playing = items.indices.filter { items[it].line != null }.lastOrNull { items[it].line!!.startMs <= ms } ?: -1
                val section = if (metered && layout.bars.isNotEmpty()) layout.sectionOf(layout.barAt(ms)) else -1
                // Inside a section written by its name only: that name
                if (section >= 0 && (playing < 0 || sections[items[playing].section].section != section))
                    items.indexOfFirst { it is ChartItem.Heading && sections[it.section].section == section }.takeIf { it >= 0 } ?: playing
                else playing
            }
        }
        val currentBeat by remember(layout, sections) {
            derivedStateOf {
                if (!metered || layout.bars.isEmpty()) return@derivedStateOf null
                val ms = shownMs(headMs())
                val bar = layout.bars[layout.barAt(ms).coerceIn(0, layout.bars.size - 1)]
                ChordChartLayout.Cell(bar.index, bar.cellAt(ms))
            }
        }
        val currentChord by remember(items, layout) {
            derivedStateOf {
                val ms = shownMs(headMs())
                items.getOrNull(currentItem)?.line?.chords?.indexOfLast { it.ms <= ms } ?: -1
            }
        }
        val listState = rememberLazyListState()
        val pencilGround = LocalAppTheme.current.palette.surface.copy(alpha = 0.9f)
        /** The list's row showing item [item] (the first is the line at the top). */
        fun rowOf(item: Int): Int = if (item < 0) -1 else 1 + item
        // Shown again, the chart's first line is in view where the chart stood at its top
        LaunchedEffect(showHeader) {
            if (showHeader && listState.firstVisibleItemIndex == 1 && listState.firstVisibleItemScrollOffset == 0) listState.scrollToItem(0)
        }
        // Set another way (other names, style or repeats), the chart stays at the place in the song that was at its top
        var topMs by remember { mutableLongStateOf(-1L) }
        if (!isPaged) LaunchedEffect(items) {
            fun firstOf(row: Int): Int = row - 1
            val at = items.indices.lastOrNull { i -> items[i].line?.let { it.startMs <= topMs } == true }
            if (topMs >= 0 && at != null) rowOf(at).let { row ->
                val now = listState.firstVisibleItemIndex
                if (row != now && firstOf(now).let { items.getOrNull(it)?.line?.startMs } != topMs) listState.scrollToItem(row)
            }
            snapshotFlow { listState.firstVisibleItemIndex }.collect { row ->
                topMs = if (row < 1) -1L else (firstOf(row) until items.size).firstNotNullOfOrNull { items[it].line?.startMs } ?: -1L
            }
        }
        if (!isPaged) FollowPlayback(listState, rowOf(currentItem), maxHeight, enabled = !editing)

        // -- The thing in hand, kept in view under the edit bar and above the panel and the keyboard as they open

        val lyricHeld = selection as? Selection.Lyric
        val heldItem = when (val s = selection) {
            is Selection.Name -> items.indexOfFirst { it is ChartItem.Heading && sections[it.section].section?.let { i -> layout.sections[i].start } == s.start }
            is Selection.Beat -> items.indexOfFirst { i -> i.line?.let { l -> if (over) l.chords.any { it.cell == s.cell } else s.cell.bar in l.bars } == true }
            is Selection.Change -> changeIndex(s.ms).let { index -> items.indexOfFirst { i -> i.line?.chords?.any { it.change == index } == true } }
            is Selection.Lyric -> Lyrics.indexAt(lyricLines, s.startMs).let { index ->
                items.indexOfFirst { i -> i.line?.let { if (index >= 0) index in it.lyrics else it.startMs == s.startMs } == true }
            }
            null -> -1
        }
        val bring = remember { BringIntoViewRequester() }
        val heldBottom = remember { mutableFloatStateOf(0f) }
        val lift = remember { mutableFloatStateOf(0f) }
        val dockShown = editing && selection != null
        val dockSpace = if (dockShown && !isPanelBeside) dockHeight else 0
        LaunchedEffect(heldItem, imeBottom, dockSpace, fieldOpen) {
            if (heldItem < 0 || isPaged) return@LaunchedEffect
            val row = rowOf(heldItem)
            if (listState.layoutInfo.visibleItemsInfo.none { it.index == row }) listState.animateScrollToItem(row)
            // A frame on, when the list has its new room
            withFrameNanos { }
            runCatching { bring.bringIntoView() }
        }
        // A field that closes may still send its text (the keyboard's unfinished word), when another thing is in hand already
        val typedInto = selection
        val fieldState = if (!fieldOpen) null else FieldState(field, invalid, focusTurn, onChange = { if (fieldOpen && selection == typedInto) field = it }, onDone = { commit(); if (!invalid) open(null) })
        val chordField = fieldState.takeIf { selection is Selection.Beat || selection is Selection.Change }

        /** "Add words", only under the line in hand that has none, or the field they are typed in. */
        @Composable
        fun AddWords(line: SongbookLine, isHeld: Boolean) {
            if (!editing || !lyricsMode || line.lyrics.isNotEmpty()) return
            if (lyricHeld?.isNew == true && lyricHeld.startMs == line.startMs) {
                fieldState?.let { LyricField(it, painter, painter.wordsStyle, Modifier.fillMaxWidth()) }
            } else if (isHeld) Text(
                stringResource(R.string.lyric_add),
                style = painter.wordsStyle.copy(color = painter.colors.quiet.copy(alpha = 0.8f)),
                modifier = Modifier
                    .clickable { startEditing(Selection.Lyric(line.startMs, isNew = true)) }
                    .drawBehind { with(painter) { drawDots(0f, size.width, firstBaseline + px(4f)) } }
            )
        }

        @Composable
        fun Bars(line: SongbookLine, grid: SongbookPainter.Grid) = BarsBlock(
            painter, layout, grid, line.bars, simpleNow, semitones,
            lit = if (editing) null else currentBeat, editing = editing, held = heldCell, field = chordField,
            onSeek = onSeek, onSelect = { startEditing(Selection.Beat(it)) }
        )

        @Composable
        fun Over(i: Int, line: SongbookLine, modifier: Modifier) {
            val lyric = line.lyrics.firstOrNull()?.let { lyricLines.getOrNull(it) }
            if (lyric != null && lyricHeld != null && !lyricHeld.isNew && lyricHeld.startMs == lyric.startMs && fieldState != null) {
                // The words typed in their place, their chords kept in a row above them meanwhile
                Column(modifier) {
                    if (line.chords.isNotEmpty()) {
                        val chords = remember(line, painter, room) { painter.over(layout, line, null, room, simpleNow, semitones) }
                        Canvas(Modifier.fillMaxWidth().height(with(density) { chords.height.toDp() })) { with(painter) { drawOver(chords, Offset.Zero) } }
                    }
                    LyricField(fieldState, painter, painter.overWordsStyle, Modifier.fillMaxWidth())
                }
                return
            }
            val held = when (val s = selection) {
                is Selection.Beat -> line.chords.indexOfFirst { it.cell == s.cell }
                is Selection.Change -> changeIndex(s.ms).let { index -> line.chords.indexOfFirst { it.change == index } }
                else -> -1
            }
            OverLine(
                painter, layout, line, overSet(items[i]), simpleNow, semitones, modifier,
                lit = if (!editing && i == currentItem) currentChord else -1,
                editing = editing, held = held, field = if (held >= 0) chordField else null,
                onSeek = onSeek,
                onChord = { c -> startEditing(if (c.cell != null) Selection.Beat(c.cell) else Selection.Change(c.ms)) },
                onWords = { lyric?.let { startEditing(Selection.Lyric(it.startMs)) } }
            )
        }

        @Composable
        fun Heading(i: Int, item: ChartItem.Heading, modifier: Modifier) {
            val s = sections[item.section]
            val set = sets[item.section]
            val index = s.section ?: return
            val section = layout.sections[index]
            val line = item.line
            val isSelected = (selection as? Selection.Name)?.start == section.start
            Column(modifier) {
                SectionHeading(
                    painter = painter,
                    section = section,
                    name = names[item.section].orEmpty(),
                    keyName = section.key?.let { stringResource(R.string.section_key, ChartText.keyName(context, ChordSymbols.key(it, semitones))) },
                    repeatOf = if (s.nameOnly) section.repeatOf?.let { nameOf(it) } else null,
                    nameTap = if (s.nameOnly || s.onePass) NameTap.SHOW else if (toggled[index] == true && foldRepeats) NameTap.HIDE else NameTap.NOTHING,
                    editing = editing,
                    isSelected = isSelected,
                    field = if (isSelected) fieldState else null,
                    nameWidth = if (song.wordsRoom > 0f) with(density) { song.wordsRoom.toDp() } else null,
                    // An intro or interlude without words: its name and its music on one line
                    inline = line?.let { l ->
                        {
                            val grid = song.gridOf(l)
                            if (grid != null) Bars(l, grid)
                            else Over(i, l, Modifier.width(with(density) { set.inlineRoom.toDp() }))
                        }
                    },
                    onToggle = { toggled[index] = !isOpen(index) },
                    onSelect = { if (isSelected && editing) open(Selection.Name(section.start)) else startEditing(Selection.Name(section.start)) }
                )
                if (line != null) AddWords(line, i == heldItem)
            }
        }

        @Composable
        fun Item(i: Int) {
            val item = items[i]
            val isCurrent = !editing && i == currentItem
            val modifier = (if (i == heldItem) Modifier.bringIntoViewRequester(bring).onGloballyPositioned { heldBottom.floatValue = it.positionInWindow().y + it.size.height + lift.floatValue } else Modifier).fillMaxWidth().lineBand(isCurrent && item.line?.let { song.gridOf(it)?.isEven } == false || isCurrent && item.line != null && song.gridOf(item.line!!) == null, painter)
            if (item is ChartItem.Heading) return Heading(i, item, modifier)
            val line = item.line ?: return
            val grid = song.gridOf(line)
            when {
                grid == null -> Column(modifier.padding(top = if (line.lyrics.isEmpty()) 0.dp else 2.dp, bottom = 1.dp)) {
                    Over(i, line, Modifier.fillMaxWidth())
                    AddWords(line, i == heldItem)
                }
                song.over || plain || song.isBare(line) -> Column(modifier) {
                    Bars(line, grid)
                    AddWords(line, i == heldItem)
                }
                else -> Row(modifier) {
                    Box(Modifier.width(with(density) { song.wordsRoom.toDp() }).padding(end = sizes.wordsGap.dp)) {
                        if (line.lyrics.isEmpty()) AddWords(line, i == heldItem)
                        else WordsColumn(
                            painter, lyricLines, line.lyrics, isCurrent, Modifier.fillMaxWidth(), editing,
                            held = lyricHeld?.takeIf { !it.isNew }?.startMs, field = fieldState.takeIf { lyricHeld != null },
                            onSeek = onSeek, onSelect = { startEditing(Selection.Lyric(it)) }
                        )
                    }
                    Bars(line, grid)
                }
            }
        }

        /** Item [i] of those one under another in [range]: its space above it, its chorus's frame around it. */
        @Composable
        fun Framed(i: Int, range: IntRange, isContinued: Boolean = false) {
            val isBoxed = boxed[i]
            val first = (i == range.first || items[i - 1].section != items[i].section) && !(i == range.first && isContinued)
            val last = i == range.last || items[i + 1].section != items[i].section
            val gap = if (i == range.first && !isContinued) (if (isPaged) 0.dp else 4.dp) else if (first) sectionSpace(items[i].section).dp else rowGap.dp
            Box(
                Modifier
                    .padding(top = if (isBoxed && !first) 0.dp else gap)
                    .chorusBox(isBoxed, first, last, painter)
                    .padding(top = if (!isBoxed) 0.dp else if (first) sizes.boxTop.dp else gap, bottom = if (isBoxed && last) sizes.boxBottom.dp else 0.dp)
                    .fillMaxWidth()
            ) { Item(i) }
        }

        fun chartNotes(): List<Int> = listOfNotNull(
            R.string.sections_from_earlier_chart.takeIf { fitted },
            R.string.lyrics_automatic.takeIf { showLyrics && lyricLines.isNotEmpty() && Lyrics.isCaptions(edits.lyrics) && captions?.automatic == true }
        )

        /** A page's column: the rows [of] it, under their section's name again where it began before. */
        @Composable
        fun PageColumn(of: Songbook.PageColumn, modifier: Modifier) = Column(modifier) {
            val first = of.items.first
            if (of.isContinued) Box(Modifier.chorusBox(boxed[first], first = true, last = false, painter).padding(top = if (boxed[first]) sizes.boxTop.dp else 0.dp).fillMaxWidth()) {
                SectionLabel(painter, stringResource(R.string.section_continued, names[items[first].section].orEmpty()))
            }
            for (i in of.items) Framed(i, of.items, of.isContinued)
        }

        // The chart starts under the screen's toolbar (editing, the edit bar) and is clipped there, so nothing scrolls
        // beneath its buttons; editing, it ends above the panel and the keyboard
        if (isPaged) ChartPages(
            pagesIn = { high ->
                with(density) {
                    val label = sizes.labelLine.sp.toPx()
                    Songbook.pages(items.mapIndexed { i, item ->
                        val isFirst = i == 0 || items[i - 1].section != item.section
                        val isLast = i == items.lastIndex || items[i + 1].section != item.section
                        val frame = if (!boxed[i]) 0f else (if (isFirst) sizes.boxTop.dp.toPx() else 0f) + if (isLast) sizes.boxBottom.dp.toPx() else 0f
                        // With the little space over and under a line ([Item])
                        val height = if (item is ChartItem.Heading) maxOf(label, if (item.line != null) heightOf(item) else 0f)
                            else heightOf(item) + (if (item.line!!.lyrics.isEmpty()) 1.dp else 3.dp).toPx()
                        Songbook.PageItem(item.section, height + frame + 1f, (if (isFirst) sectionSpace(item.section) else rowGap).dp.toPx(), item is ChartItem.Heading, item.line != null)
                    }, columns, wholeSections = true, again = { label + sizes.boxTop.dp.toPx() }) { high }
                }
            },
            key = listOf(items, columns, boxed),
            startOf = { i -> (i until items.size).firstNotNullOfOrNull { items[it].line?.startMs } ?: Long.MAX_VALUE },
            itemAt = { ms -> items.indices.lastOrNull { i -> items[i].line?.let { it.startMs <= ms } == true } ?: 0 },
            current = { currentItem },
            headMs = { shownMs(headMs()) },
            isPlaying = isPlaying && !editing,
            held = if (editing) heldItem else -1,
            heldBottom = heldBottom,
            lift = lift,
            // What hides the foot of the page while something is in hand
            hidden = with(density) { (coveredPx + dockSpace).toDp() },
            note = chartNotes(),
            bar = bar,
            hasTurner = !showHeader && !editing,
            top = { if (hasTop) ChartTop(facts, isTablet = true, showEdit = !editing, onEdit = { startEditing(null) }) },
            padding = PaddingValues(start = start, end = end),
            modifier = Modifier.fillMaxSize().padding(top = top)
        ) { page ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(COLUMN_GAP)) {
                for (column in page) PageColumn(column, Modifier.weight(1f))
                if (page.size < columns) Spacer(Modifier.weight(1f))
            }
        } else LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(top = top, bottom = if (editing) with(density) { (coveredPx + dockSpace).toDp() } else 0.dp)
                .clipToBounds(),
            contentPadding = PaddingValues(start = start, end = end, bottom = if (editing) 24.dp else 96.dp + with(density) { imeBottom.toDp() })
        ) {
            item(key = "top") {
                if (hasTop) ChartTop(facts, painter.isTablet, showEdit = !editing, onEdit = { startEditing(null) })
                // In full screen the pencil's room: a tablet's margin holds it, and a name stands short of it
                else if (isLandscape) Spacer(Modifier.height(4.dp))
                else if (!painter.isTablet) Spacer(Modifier.height(if ((items.firstOrNull() as? ChartItem.Heading)?.line == null && items.firstOrNull() is ChartItem.Heading) 24.dp else 42.dp))
            }
            items(items.size, key = { items[it].key }) { i -> Framed(i, items.indices) }
            val notes = chartNotes()
            if (notes.isNotEmpty()) item(key = "notes") {
                Column(Modifier.padding(top = 20.dp)) {
                    notes.forEach { Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }

        // In full screen the pencil alone stays, in the corner; on a soft disc while the chart runs under it
        if (!showHeader && !editing) {
            val under by remember { derivedStateOf { listState.canScrollBackward } }
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.End))
                    .padding(top = topPadding, end = 8.dp)
                    .drawBehind { if (under) drawCircle(pencilGround, radius = 17.dp.toPx()) }
            ) { EditIcon(Icons.Outlined.Edit, stringResource(R.string.edit_chart_description)) { startEditing(null) } }
        }

        // The edit bar, in the toolbar's place
        if (editing && !compactTyping) EditBar(
            canUndo = editState.canUndo,
            canRedo = editState.canRedo,
            status = status?.text,
            // Gone with any other edit, so it never takes back another
            onStatusUndo = status?.undoes?.takeIf { it != 0L && it == editState.last }?.let { { undo(it) } },
            onDone = { finishEditing() },
            onUndo = { undo() },
            onRedo = { redo() },
            modifier = Modifier.align(Alignment.TopCenter).then(if (isLandscape) Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)) else Modifier),
            facts = facts.takeIf { isLandscape },
            pager = if (isPaged) { { Pager(bar) } } else null
        ) { close ->
            if (layout.hasRepeats) AppMenuItem(
                text = stringResource(if (foldRepeats) R.string.edit_expand_repeats else R.string.edit_collapse_repeats),
                icon = if (foldRepeats) Icons.Default.UnfoldMore else Icons.Default.UnfoldLess,
                onClick = {
                    close()
                    if (mayClose()) {
                        commit()
                        open(null)
                        actions.onFoldRepeats(!foldRepeats)
                    }
                }
            )
            AppMenuItem(text = stringResource(R.string.edit_paste_lyrics_menu), icon = Icons.Outlined.ContentPaste, onClick = { close(); pasteLyrics() })
            for ((text, icon, act) in listOf(
                Triple(R.string.music_version_chords_refresh, Icons.Default.Refresh, actions.onRefresh), Triple(R.string.music_version_chords_back, Icons.Default.History, actions.onPrevious)
            )) if (act != null) AppMenuItem(text = stringResource(text), icon = icon, onClick = {
                close()
                // Not under the hands of what is being typed
                if (mayClose()) { finishEditing(); act() }
            })
            // Back to the generated chart (lyrics: to the captions, only where the user made their own)
            val ownLyrics = !Lyrics.isCaptions(edits.lyrics)
            listOfNotNull(
                Triple(R.string.reset_sections, true, false) to false,
                Triple(R.string.reset_chords, false, true) to false,
                (Triple(R.string.reset_lyrics, false, false) to true).takeIf { ownLyrics },
                Triple(R.string.reset_everything, true, true) to ownLyrics
            ).forEach { (what, lyrics) ->
                val (label, resetSections, resetChords) = what
                AppMenuItem(
                    text = stringResource(R.string.edit_reset_item, stringResource(label)),
                    icon = Icons.Default.RestartAlt,
                    onClick = {
                        close()
                        open(null)
                        actions.onReset(resetSections, resetChords, lyrics)
                        say(context.getString(R.string.reset_done))
                    }
                )
            }
        }

        // The panel for what is in hand, at the foot or on the keyboard
        @Composable
        fun Panel() {
                when (val s = selection) {
                    is Selection.Name -> {
                        val section = base.sections.firstOrNull { it.start == s.start }
                        if (!compactTyping) PanelTitle(AnnotatedString(section?.let { ChartText.sectionName(context, it) }.orEmpty()), section?.let { sectionRange(context, base, it) }.orEmpty())
                        NameTools(
                            section = section,
                            index = base.sections.indexOfFirst { it.start == s.start },
                            layout = base,
                            editable = editable,
                            layoutIndex = layoutIndex(editable, s.start),
                            wholeGroup = wholeGroup,
                            onRename = { open(s) },
                            onWholeGroup = { wholeGroup = it },
                            onName = { name ->
                                field = TextFieldValue(name, TextRange(name.length))
                                commit()
                            },
                            onSuggested = { named ->
                                actions.onRename(chart, serverUnits, named, "", wholeGroup)
                                say(context.getString(R.string.status_renamed, ChartText.suggestedName(context, named)))
                                open(Selection.Name(named.start), ChartText.suggestedName(context, named), focus = false)
                            },
                            onMoveEdge = { moved, start, delta ->
                                val name = ChartText.sectionName(context, moved)
                                // In the user's units (bars, or the chart's own changes), as the move is made
                                val unit = editable.sections.getOrNull(layoutIndex(editable, moved.start))
                                if (unit != null) {
                                    val newStart = if (start) unit.start + delta else unit.start
                                    val newEnd = if (start) unit.end else unit.end + delta
                                    val message = if (chart.unitIsBars) context.getString(R.string.status_section_bars, name,
                                        base.bars.getOrNull(newStart)?.number ?: (newStart + 1), base.bars.getOrNull(newEnd - 1)?.number ?: newEnd)
                                        else context.getString(R.string.status_section_span, name,
                                            ChordChartLayout.clock(chart.changes.getOrNull(newStart)?.ms ?: 0),
                                            ChordChartLayout.clock(chart.changes.getOrNull(newEnd)?.ms ?: score.endMs))
                                    commit()
                                    sectionEdit("move section edge", message, moved.start) { l, i, now -> SectionEdits.moveEdge(l, i, start, delta, now) }
                                    if (start) open(Selection.Name(shownUnitOf(newStart)), field.text, focus = false)
                                }
                            },
                            onMerge = { merged ->
                                commit()
                                sectionEdit("merge sections", context.getString(R.string.status_section_merged), merged.start) { l, i, now -> SectionEdits.mergeWithNext(l, i, now) }
                            },
                            onTimes = { played, times ->
                                commit()
                                sectionEdit("section passes", (if (times > 1) context.getString(R.string.status_section_times, ChartText.sectionName(context, played), times) else context.getString(R.string.status_section_once, ChartText.sectionName(context, played))), played.start) { l, i, now ->
                                    SectionEdits.setTimes(l, i, times, now)
                                }
                            },
                            onRemove = { removed ->
                                commit()
                                open(null)
                                sectionEdit("remove section", context.getString(R.string.status_section_removed), removed.start) { l, i, now -> SectionEdits.remove(l, i, now) }
                            }
                        )
                    }
                    is Selection.Lyric -> {
                        val index = Lyrics.indexAt(lyricLines, s.startMs)
                        val cursor = field.selection.start
                        if (!compactTyping) PanelTitle(AnnotatedString(stringResource(R.string.lyric_field)), ChordChartLayout.clock(s.startMs))
                        ToolRow {
                            EditIcon(Icons.Default.ContentCut, stringResource(R.string.lyric_split_description), enabled = index >= 0 && cursor in 1 until field.text.length) { splitLyric() }
                            EditIcon(Icons.Default.CallMerge, stringResource(R.string.lyric_join), enabled = index >= 0 && index + 1 < lyricLines.size) { joinLyric() }
                            EditIcon(Icons.Outlined.DeleteOutline, stringResource(R.string.lyric_remove), enabled = index >= 0) { removeLyric() }
                            ToolDivider()
                            ToolWord(stringResource(R.string.lyric_start))
                            if (metered) EditIcon(Icons.Default.KeyboardDoubleArrowLeft, stringResource(R.string.lyric_bar_earlier), enabled = canMoveLyric(bars = -1)) { moveLyric(bars = -1) }
                            EditIcon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.lyric_beat_earlier), enabled = canMoveLyric(beats = -1)) { moveLyric(beats = -1) }
                            EditIcon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.lyric_beat_later), enabled = canMoveLyric(beats = 1)) { moveLyric(beats = 1) }
                            if (metered) EditIcon(Icons.Default.KeyboardDoubleArrowRight, stringResource(R.string.lyric_bar_later), enabled = canMoveLyric(bars = 1)) { moveLyric(bars = 1) }
                        }
                    }
                    is Selection.Beat, is Selection.Change -> {
                        val bar = (s as? Selection.Beat)?.let { base.bars.getOrNull(it.cell.bar) }
                        val place = placeOf(s)
                        val hasChange = when (s) {
                            is Selection.Beat -> bar != null && (bar.changed[s.cell.beat] || s.chord != null)
                            is Selection.Change -> changeIndex(s.ms) >= 0
                        }
                        val canMove = when (s) {
                            is Selection.Beat -> typed != null || s.chord != null || (bar != null && bar.changed[s.cell.beat] && bar.cells[s.cell.beat] >= 0)
                            is Selection.Change -> hasChange
                        }
                        // The shown unit in hand (bar, or change) and the section holding it
                        val unit = when (s) {
                            is Selection.Beat -> s.cell.bar
                            is Selection.Change -> changeIndex(s.ms)
                        }
                        val sectionIndex = when {
                            unit < 0 -> -1
                            chart.unitIsBars -> base.sectionOf(unit)
                            else -> base.sections.indexOfFirst { unit in it.start until it.end }
                        }
                        val section = base.sections.getOrNull(sectionIndex)
                        val key = ChordSymbols.key(if (bar != null) section?.key ?: chart.key else chart.key, semitones)
                        val sectionName = section?.let { ChartText.sectionName(context, it) }
                        val placeName = when (s) {
                            is Selection.Beat -> when {
                                bar == null -> ""
                                section != null -> stringResource(R.string.edit_place_in_section, sectionName.orEmpty(), bar.index - section.start + 1, bar.beatNumber(s.cell.beat))
                                else -> stringResource(R.string.edit_selected_beat, bar.number, bar.beatNumber(s.cell.beat))
                            }
                            is Selection.Change -> listOfNotNull(sectionName, ChordChartLayout.clock(s.ms)).joinToString(", ")
                        }
                        val written = field.text.trim().ifEmpty { initial }
                        if (!compactTyping) PanelTitle(if (written.isEmpty()) AnnotatedString(stringResource(R.string.edit_no_change)) else ChordTypeset.typed(written, 16.sp), placeName) {
                            // The rarer ones, by name
                            var open by remember { mutableStateOf(false) }
                            val units = if (chart.unitIsBars) base.bars.size else base.chart.changes.size
                            fun free(u: Int) = if (chart.unitIsBars) base.sectionOf(u) < 0 else base.sections.none { u in it.start until it.end }
                            val isEdited = place != null && ChordEditing.isEdited(edits.chords, place)
                            val canAdd = hasChange && canMoveBy(1)
                            val canMake = unit >= 0 && section == null
                            val canSplit = section != null && unit > section.start
                            if (isEdited || canAdd || canMake || canSplit) Box {
                                EditIcon(Icons.Default.MoreVert, stringResource(R.string.edit_more), size = 36.dp) { open = true }
                                AppDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                                    if (canAdd) AppMenuItem(stringResource(R.string.chord_add_after_description), icon = Icons.Default.Add, onClick = { open = false; addChordAfter() })
                                    if (isEdited) AppMenuItem(stringResource(R.string.chord_revert_description), icon = Icons.Outlined.Restore, onClick = { open = false; revertChord() })
                                    if (canMake) AppMenuItem(stringResource(R.string.section_add_here), icon = Icons.Outlined.AddBox, onClick = {
                                        open = false
                                        if (mayClose()) {
                                            commit()
                                            var from = unit
                                            while (from > 0 && free(from - 1)) from--
                                            var until = unit + 1
                                            while (until < units && free(until)) until++
                                            val first = unitOf(from)
                                            val last = if (until >= units) serverUnits else unitOf(until)
                                            edit("add section", context.getString(R.string.status_section_added)) { e, now ->
                                                e.copy(layout = SectionEdits.add(SectionLayout.editable(chart, serverUnits, e.layout, now), first, last, now))
                                            }
                                            open(Selection.Name(from), context.getString(R.string.section_section))
                                        }
                                    })
                                    if (canSplit) AppMenuItem(stringResource(R.string.section_split_here), icon = Icons.Default.ContentCut, onClick = {
                                        open = false
                                        if (mayClose()) {
                                            commit()
                                            val at = unitOf(unit)
                                            val message = if (bar != null) context.getString(R.string.status_section_split, bar.number) else context.getString(R.string.status_section_added)
                                            sectionEdit("split section", message, section!!.start) { l, i, now -> SectionEdits.split(l, i, at, now) }
                                            open(Selection.Name(unit), context.getString(R.string.section_section))
                                        }
                                    })
                                }
                            }
                        }
                        ChordTools(
                            key = key,
                            current = written,
                            // The kinds of chord on the root typed, else on the chord sounding there
                            root = typed?.let { ChordSymbols.pitchName(it.rootPc + semitones, key.fifths) }
                                ?: Regex("^[A-G][#b]?").find(written)?.value
                                ?: (s as? Selection.Beat)?.let { beat ->
                                    base.chordAt(beat.cell).takeIf { it >= 0 }?.let { ChordSymbols.parts(base.chart.chords[it], false, semitones, base.fifthsAt(beat.cell.bar)).root }
                                }
                                ?: key.tonic,
                            invalid = invalid,
                            onChord = { text ->
                                field = TextFieldValue(text, TextRange(text.length))
                                keepChord(text)
                            },
                            onDiscard = {
                                field = TextFieldValue(initial, TextRange(0, initial.length))
                                status = null
                            }
                        ) {
                            EditIcon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.chord_earlier_description), enabled = canMove && canMoveBy(-1)) { moveChord(-1) }
                            EditIcon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.chord_later_description), enabled = canMove && canMoveBy(1)) { moveChord(1) }
                            EditIcon(Icons.Outlined.Edit, stringResource(if (written.isEmpty()) R.string.chord_write else R.string.chord_change)) { open(s) }
                            EditIcon(Icons.Outlined.DeleteOutline, stringResource(R.string.chord_remove_description), enabled = hasChange) { removeChord() }
                        }
                    }
                    null -> if (isPanelBeside) Text(stringResource(R.string.edit_panel_hint), color = painter.colors.quiet, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(12.dp))
                }
        }
        if (isPanelBeside) Column(
            Modifier
                .align(Alignment.TopEnd)
                .padding(top = top, bottom = with(density) { coveredPx.toDp() })
                .width(panelWidth)
                .fillMaxHeight()
                .zIndex(2f)
                .verticalScroll(rememberScrollState())
        ) {
            CompositionLocalProvider(LocalPanelIsBeside provides true) {
                EditPanel(Modifier.padding(top = 8.dp, end = maxOf(12.dp, sides.calculateEndPadding(direction)), bottom = 12.dp), isOnKeyboard = imeBottom > 0) { Panel() }
            }
        }
        else AnimatedVisibility(
            visible = dockShown,
            enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
            exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = with(density) { coveredPx.toDp() })
                .zIndex(2f)
        ) {
            EditPanel(Modifier.onSizeChanged { dockHeight = it.height }, isOnKeyboard = imeBottom > 0) { Panel() }
        }
    }
}

/** "Bars 3–6" of [section] (its numbers as printed). */
private fun sectionRange(context: android.content.Context, layout: ChordChartLayout, section: ChartSection): String? {
    if (!layout.chart.unitIsBars) {
        val changes = layout.chart.changes
        val from = changes.getOrNull(section.start)?.ms ?: return null
        val to = changes.getOrNull(section.end)?.ms ?: layout.score.endMs
        return ChordChartLayout.clock(from) + "–" + ChordChartLayout.clock(to)
    }
    val first = layout.bars.getOrNull(section.start)?.number ?: return null
    val last = layout.bars.getOrNull(section.end - 1)?.number ?: first
    return context.getString(R.string.section_bars_range, first, last)
}

/** The key signature a chord is spelled in once moved [semitones] from [fifths]. */
@Suppress("FunctionName")
private fun SheetMoved(semitones: Int, fifths: Int): Int =
    if (Math.floorMod(semitones, 12) == 0) fifths else com.lumenchord.pianoweave.sheet.SheetTranspose.fifths(fifths, semitones)

/** What the chart's list shows, one row each, of section [section] of the plan; [line] its music, if any. */
private sealed interface ChartItem {
    val key: String
    val section: Int
    val line: SongbookLine?

    /** A section's name, with its music beside it where that fits on one line. */
    data class Heading(override val section: Int, override val line: SongbookLine?) : ChartItem { override val key get() = "h$section" }
    data class Row(override val section: Int, override val line: SongbookLine) : ChartItem { override val key get() = "l$section/${line.key}" }
}

private fun chartItems(
    painter: SongbookPainter, layout: ChordChartLayout, sections: List<SongbookSection>, song: SongbookPainter.SongSet, sets: List<SongbookPainter.SectionSet>,
    room: Float, simple: Boolean, semitones: Int
): List<ChartItem> = sections.flatMapIndexed { i, s ->
    val rows = painter.rows(layout, s, song, sets[i], room, simple, semitones)
    val inline = sets[i].isInline
    buildList {
        if (s.section != null) add(ChartItem.Heading(i, if (inline) rows.first() else null))
        rows.drop(if (inline) 1 else 0).forEach { add(ChartItem.Row(i, it)) }
    }
}

/** Section [section] of the chart set for the screen: [SongbookPainter.section] with its name's width. */
private fun sectionSet(
    painter: SongbookPainter, layout: ChordChartLayout, section: SongbookSection, name: String?, song: SongbookPainter.SongSet, room: Float, simple: Boolean, semitones: Int
): SongbookPainter.SectionSet = painter.section(
    layout, section, name?.let { n -> layout.sections[section.section!!].let { if (it.times > 1) str(R.string.section_times, n, it.times) else n } }, song, room, simple, semitones
)

/** A thin rounded frame around a chorus, drawn a little out into the list's margin, one item's part at a time. */
private fun Modifier.chorusBox(boxed: Boolean, first: Boolean, last: Boolean, painter: SongbookPainter): Modifier = if (!boxed) this else drawBehind {
    val out = painter.px(painter.sizes.boxSide)
    val r = painter.px(painter.sizes.boxRadius)
    val stroke = painter.px(1.5f)
    val top = if (first) stroke / 2 else -r * 2
    val bottom = if (last) size.height - stroke / 2 else size.height + r * 2
    clipRect(left = -out - stroke, top = 0f, right = size.width + out + stroke, bottom = size.height) {
        drawRoundRect(painter.colors.box, topLeft = Offset(-out, top), size = Size(size.width + out * 2, bottom - top), cornerRadius = CornerRadius(r), style = Stroke(width = stroke))
    }
}

/**
 * Keeps the line playing in view: it rests in a band from the top to about two thirds down, and once it leaves it, the
 * line glides (never jumps) to about a quarter of the way down, so what comes next is there to read ahead. A hand
 * scrolling the chart is never fought; the next line brings the chart back. Opened, it is simply there. Not while editing: the chart stays where the user put it.
 */
@Composable
private fun FollowPlayback(listState: LazyListState, target: Int, height: Dp, enabled: Boolean) {
    var placed by remember { mutableStateOf(false) }
    // A screen turned, or its bars hidden, is another height to keep the line in
    LaunchedEffect(target, height, enabled) {
        if (!enabled || target < 0 || listState.isScrollInProgress) return@LaunchedEffect
        val info = listState.layoutInfo
        val height = info.viewportSize.height
        // Items' offsets count from the list's top padding: in the list's own pixels, that added
        val before = -info.viewportStartOffset
        val row = info.visibleItemsInfo.firstOrNull { it.index == target }
        if (row != null) {
            val y = row.offset + before
            val tall = row.size > height / 2
            if (y >= 0 && (y + row.size <= height * 2 / 3 || tall && y < height / 4)) {
                placed = true
                return@LaunchedEffect
            }
            val rest = if (tall) 0 else height / 4
            if (placed) listState.animateScrollBy((y - rest).toFloat(), tween(durationMillis = 520, easing = FastOutSlowInEasing))
            else listState.scrollBy((y - rest).toFloat())
        } else if (placed) {
            listState.animateScrollToItem(target, -(height / 4 - before).coerceAtLeast(0))
        } else {
            listState.scrollToItem(target, -(height / 4 - before).coerceAtLeast(0))
        }
        placed = true
    }
}

@Composable
private fun Problem(message: String, onRetry: (() -> Unit)?) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(message, color = Ink, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(R.string.chords_failed_other_views),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodySmall
            )
            if (onRetry != null) RollButton(onClick = onRetry, horizontalPadding = 18.dp) { Text(stringResource(R.string.chords_try_again), textAlign = TextAlign.Center) }
        }
    }
}

/** Between the two columns of a tablet's chart: the frames of two choruses side by side stay well clear of each other and of the line between. */
private val COLUMN_GAP = 84.dp
/** Of the screen's height, what the bars over and under a page of the chart take. */
private val ONE_PAGE_LESS = 180.dp
/** Below this much room over the keyboard, the edit bar steps aside while a field is typed in. */
private val COMPACT_HEIGHT = 300.dp
/** The edit panel's width beside the chart, on a phone on its side and on a tablet. */
/** A message with a button stays at least this long (longer where the user's accessibility settings ask for it). */
private const val UNDO_MS = 10_000L
private val PANEL_WIDTH = 240.dp
private val PANEL_WIDTH_TABLET = 300.dp
