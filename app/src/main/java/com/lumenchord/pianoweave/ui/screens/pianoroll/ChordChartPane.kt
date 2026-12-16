package com.lumenchord.pianoweave.ui.screens.pianoroll

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.graphics.lerp
import com.lumenchord.pianoweave.ui.theme.AppTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CallMerge
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.filled.KeyboardDoubleArrowLeft
import androidx.compose.material.icons.filled.KeyboardDoubleArrowRight
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.sheet.BarFit
import com.lumenchord.pianoweave.sheet.ChartSection
import com.lumenchord.pianoweave.sheet.ChartText
import com.lumenchord.pianoweave.sheet.ChordChart
import com.lumenchord.pianoweave.sheet.ChordChartLayout
import com.lumenchord.pianoweave.sheet.ChordEditing
import com.lumenchord.pianoweave.sheet.ChordInput
import com.lumenchord.pianoweave.sheet.ChordSymbols
import com.lumenchord.pianoweave.sheet.ChordTypeset
import com.lumenchord.pianoweave.sheet.EditedChord
import com.lumenchord.pianoweave.sheet.SectionEdits
import com.lumenchord.pianoweave.sheet.SectionLayout
import com.lumenchord.pianoweave.sheet.SheetScore
import com.lumenchord.pianoweave.sheet.LyricEdits
import com.lumenchord.pianoweave.sheet.LyricLine
import com.lumenchord.pianoweave.sheet.Lyrics
import com.lumenchord.pianoweave.sheet.UnmeteredEditing
import com.lumenchord.pianoweave.ui.components.AccentButton
import com.lumenchord.pianoweave.ui.components.RibbonLoader
import com.lumenchord.pianoweave.ui.theme.DisplayFontFamily
import com.lumenchord.pianoweave.ui.theme.Ink
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme
import com.lumenchord.pianoweave.ui.theme.PillShape
import com.lumenchord.pianoweave.ui.viewmodel.ChartEditState
import com.lumenchord.pianoweave.ui.viewmodel.ChartStatus
import com.lumenchord.pianoweave.ui.viewmodel.SheetMusicState
import com.lumenchord.pianoweave.ui.viewmodel.SongChartEdits
import kotlinx.coroutines.delay
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/** What the chord view can do, from its screen: kept together so the pane's parameters stay readable. */
internal class ChartActions(
    val onSimpleChange: (Boolean) -> Unit,
    /** Labels a section (blank: the guess back); with the last true, every section with its chords. */
    val onRename: (chart: ChordChart, unitTotal: Int, section: ChartSection, label: String, wholeGroup: Boolean) -> Unit,
    /** Any other edit: [change] gets the edits as kept and the time, and gives what to keep ([what] for the log). */
    val onEdit: (what: String, change: (SongChartEdits, Long) -> SongChartEdits) -> Unit,
    /** Back to the generated chart: its sections, its chords, or both. */
    val onReset: (sections: Boolean, chords: Boolean, lyrics: Boolean) -> Unit,
    val onUndo: () -> Unit,
    val onRedo: () -> Unit,
    /** Keeps (or, null, forgets) what is typed and not yet kept, so leaving the screen never loses it ([ChartDraft]). */
    val onDraft: (String?) -> Unit = {},
    /** Typing in a strip of a screen (a phone on its side, keyboard up): the screen's own bars make room while it lasts. */
    val onCompactTyping: (Boolean) -> Unit = {}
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

/** A field's turn to take the cursor (and the keyboard): once per [serial], whichever field is there to take it. */
private class FocusTurn(val serial: Int, val take: () -> Boolean)

/** Said after an action, in the edit bar (and by TalkBack); [offerUndo] for the ones that undo much at once. */
private data class EditStatus(val text: String, val offerUndo: Boolean = false, val serial: Long = System.nanoTime())

/**
 * The song's chord chart, in place of the falling notes or the sheet music: key, tempo and meter at the top, then each
 * section's name and its bars, written as a chord sheet writes them, four to a row on a phone and eight on a wider
 * screen. The bar playing is lit and kept in view while the song plays; a tap on a bar moves the song there, a tap
 * elsewhere plays or pauses. A song without a steady beat (no tempo map) has its chords in lines, each with its time.
 *
 * [editing] (Edit, or a long press on a chord or section) turns the chart into its own editor, playback paused and
 * taps only editing: a tap on a beat puts a field in place of its chord, a tap on a section's name one in place of the
 * name, the chart showing what is typed as it is typed. The edit bar stays pinned above the chart with Done, undo,
 * redo, resets, and what can be done to the thing in hand. No dialogs.
 */
@Composable
internal fun ChordChartPane(
    state: SheetMusicState?,
    editState: ChartEditState,
    editing: Boolean,
    onEditingChange: (Boolean) -> Unit,
    savedDraft: String?,
    headMs: () -> Long,
    transposeOffset: Int,
    simple: Boolean,
    foldRepeats: Boolean,
    showLyrics: Boolean,
    topPadding: Dp,
    barsHidden: Boolean,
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
                semitones = transposeOffset,
                simple = simple,
                foldRepeats = foldRepeats,
                showLyrics = showLyrics,
                topPadding = topPadding,
                barsHidden = barsHidden,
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
                    Text(stringResource(R.string.chords_loading), color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    semitones: Int,
    simple: Boolean,
    foldRepeats: Boolean,
    showLyrics: Boolean,
    topPadding: Dp,
    barsHidden: Boolean,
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
    // Lines written as a chord sheet with words: where there are words, or while editing (to add some)
    val lyricsMode = showLyrics && (lyricLines.isNotEmpty() || editing)
    val serverUnits = if (chart.unitIsBars) score.measures.size else chart.changes.size
    // The user's layout as the editor changes it (made from the chart's at the first edit): what each tool can do
    val editable = remember(chart, edits) { SectionLayout.editable(chart, serverUnits, edits.layout, 0) }

    var selection by remember { mutableStateOf<Selection?>(null) }
    var field by remember { mutableStateOf(TextFieldValue("")) }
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
    }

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

    fun say(text: String, offerUndo: Boolean = false) { status = EditStatus(text, offerUndo) }
    fun edit(what: String, message: String, offerUndo: Boolean = false, change: (SongChartEdits, Long) -> SongChartEdits) {
        actions.onEdit(what, change)
        say(message, offerUndo)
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
    fun sectionEdit(what: String, message: String, start: Int, offerUndo: Boolean = false, op: (SectionLayout, Int, Long) -> SectionLayout) =
        edit(what, message, offerUndo) { e, now ->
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

    /**
     * The lyrics made anew by [change] (it gets the lines shown now: read again under the edit lock, after any sync),
     * kept as the user's own.
     */
    fun lyricEdit(what: String, message: String, offerUndo: Boolean = false, change: (List<LyricLine>) -> List<LyricLine>) =
        edit(what, message, offerUndo) { e, now ->
            val lines = Lyrics.shown(captions, e.lyrics)
            val next = change(lines)
            if (next == lines) e else e.copy(lyrics = LyricEdits(now, next))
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
    // The turn each field takes once: a field that appears again (the chart redrawn under it) doesn't call the keyboard
    val focusTaken = remember { intArrayOf(0) }
    val focusTurn = FocusTurn(focusSerial) {
        if (focusTaken[0] == focusSerial) false else { focusTaken[0] = focusSerial; true }
    }

    fun open(next: Selection?, text: String? = null, focus: Boolean = true) {
        // A draft written down on the way out is spent once the field it came from closes or moves on
        if (draftStored) {
            actions.onDraft(null)
            draftStored = false
        }
        if (focus) focusSerial++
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
        if (next == selection) return
        if (!mayClose()) return
        commit()
        open(next, text)
    }

    fun startEditing(next: Selection?) {
        if (!editing) {
            onEditingChange(true)
            // How to begin, said once, where nothing is in hand yet
            if (next == null) say(context.getString(when {
                lyricsMode && lyricLines.isEmpty() -> R.string.edit_tip_add_lyrics
                lyricsMode -> R.string.edit_tip_lyrics
                metered -> R.string.edit_tip
                else -> R.string.edit_tip_unmetered
            }))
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
    LaunchedEffect(status) {
        val shown = status ?: return@LaunchedEffect
        delay(if (shown.offerUndo) 10_000 else 4_000)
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

    /** Without bars: a chord added a beat after the one in hand (the same chord, its name ready to be typed over). */
    fun addChordAfter() {
        val s = selection as? Selection.Change ?: return
        if (!mayClose()) return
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
        lyricEdit("remove lyric", context.getString(R.string.status_lyric_removed), offerUndo = true) { lines ->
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
        val count = text.lines().count { Lyrics.cleanText(it).isNotEmpty() }
        lyricEdit("paste lyrics", context.resources.getQuantityString(R.plurals.status_lyrics_pasted, count, count), offerUndo = true) { lines ->
            Lyrics.paste(text, lines.map { it.startMs }, extra).ifEmpty { lines }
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
        edit("move chord", context.getString(R.string.status_chord_moved, base.bars[target.bar].number, target.beat + 1)) { e, now ->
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
    fun undo() {
        dropDraft()
        actions.onUndo()
        say(context.getString(R.string.status_undone))
    }
    fun redo() {
        dropDraft()
        actions.onRedo()
        say(context.getString(R.string.status_redone))
    }

    // -- The view ----------------------------------------------------------------------------------------------------

    val currentBar by remember(layout) { derivedStateOf { if (metered) layout.barAt(headMs()) else -1 } }
    val currentChange by remember(layout) { derivedStateOf { if (metered) -1 else layout.changeAt(headMs()) } }
    val rootFocus = remember { FocusRequester() }
    LaunchedEffect(editing) { runCatching { rootFocus.requestFocus() } }
    // Back puts down what is in hand, keeping what was typed (a chord the chart can't write stays, and says why)
    BackHandler(enabled = editing) {
        if (selection != null) select(null) else finishEditing()
    }

    var barHeight by remember { mutableIntStateOf(0) }
    var dockHeight by remember { mutableIntStateOf(0) }
    val tapFree by rememberUpdatedState { if (editing) select(null) else onTap() }
    var paneBottom by remember { mutableStateOf(0f) }
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            // The chart starts under the screen's toolbar and is clipped there, so nothing scrolls beneath its buttons
            .padding(top = topPadding)
            .clipToBounds()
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
        val wide = maxWidth >= 600.dp
        val wordsBeside = maxWidth >= WORDS_BESIDE_WIDTH
        // Bars a row and one size for every chord of the chart: as many bars as hold their chords comfortably
        val fitMeasurer = rememberTextMeasurer(cacheSize = 64)
        val noChordText = stringResource(R.string.chords_no_chord)
        val chordInk = Ink
        val rowRoom = maxWidth - 32.dp
        val (perRow, chordScale) = remember(layout, simple, editing, semitones, rowRoom, density, lyricsMode, wordsBeside) {
            val room = with(density) { (if (lyricsMode && wordsBeside) rowRoom * WORDS_BARS_SHARE else rowRoom).toPx() }
            val candidates = if (lyricsMode) listOf(4, 2) else if (maxWidth >= 720.dp) listOf(8, 4) else listOf(4, 2)
            val widths = HashMap<String, Float>()
            fun width(parts: ChordSymbols.Parts?): Float = widths.getOrPut(parts?.toString() ?: "") {
                (if (parts != null) fitMeasurer.measure(ChordTypeset.annotated(parts, CHORD_SIZE), TextStyle(color = chordInk, fontWeight = FontWeight.SemiBold))
                else fitMeasurer.measure(noChordText, TextStyle(fontSize = CHORD_SIZE * 0.7f))).size.width.toFloat()
            }
            val bars = if (!metered) emptyList() else layout.bars.map { bar ->
                bar.cells.map { cell -> if (cell == ChordChartLayout.HOLD) null else width(layout.cellParts(cell, bar.index, simple && !editing, semitones)) }
            }
            BarFit.chart(bars, room, candidates, with(density) { BAR_PAD.toPx() }, with(density) { CHORD_GAP.toPx() }, COMFORTABLE_SCALE, MIN_SCALE)
        }
        val items = remember(layout, perRow, lyricsMode, foldRepeats, toggled.toMap()) { chartItems(layout, perRow, lyricsMode) { isOpen(it) } }
        val listState = rememberLazyListState()
        val target = remember(items, currentBar, currentChange) {
            when {
                currentBar >= 0 -> items.indexOfFirst { it is ChartItem.Bars && it.shows(layout, currentBar) || it is ChartItem.Words && currentBar in it.bars }
                currentChange >= 0 -> items.indexOfFirst { it is ChartItem.Line && currentChange in it.changes }
                else -> -1
            }
        }
        FollowPlayback(listState, target, enabled = !editing)
        // Room for the edit bar (one row, the same whatever is in hand): the chart starts below it, never under it
        val editBarSpace = if (!editing) 0.dp else with(density) { barHeight.toDp() }.coerceAtLeast(EDIT_BAR_ROOM) + 8.dp
        // And the strip of tools at the foot, while it shows: the thing in hand is kept in sight above it
        val dockShown = editing && (selection != null || status != null)
        val dockSpace = if (dockShown) dockHeight else 0

        // The thing in hand kept in view, under the edit bar and above the keyboard as it opens
        val imeBottom = WindowInsets.ime.getBottom(density)
        val windowHeight = LocalWindowInfo.current.containerSize.height
        // A phone on its side with the keyboard up leaves a strip: the edit bar keeps to one row there, so the field
        // being typed in stays in sight (its tools come back with the room)
        val coveredPx = (paneBottom - (windowHeight - imeBottom)).coerceAtLeast(0f)
        // Measured with the screen's toolbar's room in, so it holds whether that toolbar shows or not
        val compact = maxHeight + topPadding - with(density) { coveredPx.toDp() } < COMPACT_HEIGHT
        val compactTyping = editing && compact && imeBottom > 0 && selection != null
        LaunchedEffect(compactTyping) { actions.onCompactTyping(compactTyping) }
        val selectedItem = when (val s = selection) {
            is Selection.Name -> items.indexOfFirst { it is ChartItem.Heading && layout.sections[it.section].start == s.start }
            is Selection.Beat -> items.indexOfFirst { it is ChartItem.Bars && s.cell.bar in it.bars || it is ChartItem.Words && s.cell.bar in it.bars }
            is Selection.Change -> items.indexOfFirst { it is ChartItem.Line && changeIndex(s.ms) in it.changes }
            is Selection.Lyric -> {
                val index = Lyrics.indexAt(lyricLines, s.startMs)
                items.indexOfFirst { item ->
                    when (item) {
                        is ChartItem.Words -> if (index >= 0) index in layout.lyricRows[item.row].lyrics else layout.bars[item.bars.first].startMs == s.startMs
                        is ChartItem.Line -> if (index >= 0) item.lyrics?.contains(index) == true else layout.chart.changes[item.changes.first()].ms == s.startMs
                        else -> false
                    }
                }
            }
            null -> -1
        }
        // Again at each step of the keyboard opening: the last, once it is open, places the row
        LaunchedEffect(selectedItem, imeBottom, barHeight, dockSpace) {
            if (selectedItem < 0) return@LaunchedEffect
            val info = listState.layoutInfo
            // The list itself starts below the edit bar and ends above the strip and the keyboard
            val top = 0f
            val bottom = info.viewportSize.height.toFloat()
            // Items' offsets count from the list's top padding: in the pane's own pixels, that padding added
            val before = -info.viewportStartOffset
            val row = info.visibleItemsInfo.firstOrNull { it.index == selectedItem }
            val air = with(density) { 16.dp.toPx() }
            if (row != null && row.offset + before >= top && row.offset + before + row.size <= bottom) return@LaunchedEffect
            if (row != null) listState.animateScrollBy(row.offset + before - top - air)
            else listState.animateScrollToItem(selectedItem, -(top + air - before).toInt().coerceAtLeast(0))
        }

        val chorusWord = stringResource(R.string.section_chorus)
        val bands = remember(items, layout, chorusWord) {
            // A chorus by the name it shows: the user's, else the chart's guess
            chorusBands(layout, items) { s -> ChartText.sectionName(context, s).startsWith(chorusWord, ignoreCase = true) }
        }
        val theme = LocalAppTheme.current
        // Editing, the chart starts below the edit bar and ends above the strip of tools and the keyboard: never under them
        val coveredDp = with(density) { coveredPx.toDp() }
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(top = editBarSpace, bottom = if (editing) coveredDp + with(density) { dockSpace.toDp() } else 0.dp)
                .clipToBounds(),
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp, top = if (editing) 4.dp else 0.dp,
                bottom = if (editing) 24.dp else 96.dp + with(density) { imeBottom.toDp() }
            )
        ) {
            items(items.size, key = { items[it].key }) { i ->
                // A chorus boxed, as a songbook boxes it: its heading and rows in one thin frame
                Box(Modifier.chorusBox(bands[i], theme.primaryColor)) {
                    when (val item = items[i]) {
                        ChartItem.Top -> ChartTop(
                            layout = layout,
                            semitones = semitones,
                            simple = simple,
                            editing = editing,
                            fitted = fitted,
                            automaticCaptions = showLyrics && lyricLines.isNotEmpty() && Lyrics.isCaptions(edits.lyrics) && captions?.automatic == true,
                            barsHidden = barsHidden,
                            onSimpleChange = actions.onSimpleChange,
                            onEdit = { startEditing(null) },
                            onToggleBars = onDoubleTap
                        )
                        is ChartItem.Heading -> {
                            val section = layout.sections[item.section]
                            val isSelected = (selection as? Selection.Name)?.start == section.start
                            SectionHeading(
                                layout = layout,
                                index = item.section,
                                name = nameOf(item.section),
                                repeatOf = section.repeatOf?.let { nameOf(it) },
                                isExpanded = isOpen(item.section),
                                isCurrent = !editing && if (metered) currentBar in section.start until section.end
                                    else currentChange in section.start until section.end,
                                semitones = semitones,
                                editing = editing,
                                isSelected = isSelected,
                                focusTurn = focusTurn,
                                field = if (isSelected) field else null,
                                onFieldChange = { field = it.copy(text = it.text.replace("\n", "").take(SectionLayout.MAX_LABEL)) },
                                onFieldDone = { commit(); open(null) },
                                onToggle = { toggled[item.section] = !isOpen(item.section) },
                                onSelect = { startEditing(Selection.Name(section.start)) }
                            )
                        }
                        is ChartItem.Bars -> {
                            val s = selection as? Selection.Beat
                            BarRow(
                                layout = layout,
                                bars = item.bars,
                                perRow = perRow,
                                scale = chordScale,
                                // A folded repeat lights the same bar of the pass shown
                                litBar = if (editing) -1 else if (item.folded) layout.shownBar(currentBar, folded = true) else currentBar,
                                simple = simple && !editing,
                                semitones = semitones,
                                editing = editing,
                                selected = s?.cell?.takeIf { it.bar in item.bars },
                                field = field,
                                focusTurn = focusTurn,
                                invalid = invalid,
                                onFieldChange = { field = it.copy(text = it.text.replace("\n", "").take(16)) },
                                onFieldDone = { commit(); if (!invalid) open(null) },
                                onSeek = onSeek,
                                onSelect = { cell -> startEditing(Selection.Beat(cell)) }
                            )
                        }
                        is ChartItem.Words -> {
                            val row = layout.lyricRows[item.row]
                            val s = selection as? Selection.Beat
                            val chunks = row.bars.toList().chunked(perRow)
                            // The words start under the beat they are sung on (the bar's first beat if they would run off the row)
                            val firstLine = row.lyrics.firstOrNull()?.let { lyricLines.getOrNull(it) }
                            val typing = (selection as? Selection.Lyric)?.let { sel -> row.lyrics.any { lyricLines.getOrNull(it)?.startMs == sel.startMs } } == true
                            val indent = if (firstLine == null || typing || wordsBeside) BAR_PAD else {
                                val (at, beat) = layout.wordsPlace(chunks[0], firstLine.startMs)
                                val text = with(density) { fitMeasurer.measure(firstLine.text, TextStyle(fontSize = LYRIC_SIZE)).size.width.toDp() }
                                wordsIndent(rowRoom, perRow, at, beat, layout.bars[chunks[0][at]].cells.size, text)
                            }
                            WordsRow(
                                wide = wordsBeside,
                                isCurrent = !editing && currentBar in row.bars,
                                chunks = chunks.size,
                                words = {
                                    LyricWords(
                                        lines = lyricLines,
                                        indices = row.lyrics,
                                        rowStartMs = layout.bars[row.first].startMs,
                                        isCurrent = !editing && currentBar in row.bars,
                                        editing = editing,
                                        selected = selection as? Selection.Lyric,
                                        field = field,
                                        focusTurn = focusTurn,
                                        onFieldChange = { field = it },
                                        onFieldDone = { commit(); open(null) },
                                        onSeek = onSeek,
                                        onSelect = { startEditing(it) },
                                        modifier = it.padding(start = indent - BAR_PAD),
                                        offerAdd = s?.cell?.bar?.let { b -> b in row.bars } == true
                                    )
                                }
                            ) { c ->
                                chunks[c].let { chunk ->
                                    BarRow(
                                        layout = layout,
                                        bars = chunk,
                                        perRow = perRow,
                                        scale = chordScale,
                                        litBar = if (editing) -1 else currentBar,
                                        simple = simple && !editing,
                                        semitones = semitones,
                                        editing = editing,
                                        selected = s?.cell?.takeIf { it.bar in chunk },
                                        field = field,
                                        focusTurn = focusTurn,
                                        invalid = invalid,
                                        onFieldChange = { field = it.copy(text = it.text.replace("\n", "").take(16)) },
                                        onFieldDone = { commit(); if (!invalid) open(null) },
                                        onSeek = onSeek,
                                        onSelect = { cell -> startEditing(Selection.Beat(cell)) }
                                    )
                                }
                            }
                        }
                        is ChartItem.Line -> if (item.lyrics != null) WordsRow(
                            wide = wordsBeside,
                            isCurrent = !editing && currentChange in item.changes,
                            chunks = 1,
                            words = {
                                LyricWords(
                                    lines = lyricLines,
                                    indices = item.lyrics,
                                    rowStartMs = layout.chart.changes[item.changes.first()].ms,
                                    offerAdd = (selection as? Selection.Change)?.let { changeIndex(it.ms) in item.changes } == true,
                                    isCurrent = !editing && currentChange in item.changes,
                                    editing = editing,
                                    selected = selection as? Selection.Lyric,
                                    field = field,
                                    focusTurn = focusTurn,
                                    onFieldChange = { field = it },
                                    onFieldDone = { commit(); open(null) },
                                    onSeek = onSeek,
                                    onSelect = { startEditing(it) },
                                    modifier = it
                                )
                            }
                        ) { _ ->
                            LineRow(
                                layout = layout,
                                changes = item.changes,
                                current = if (editing) -1 else currentChange,
                                simple = simple && !editing,
                                semitones = semitones,
                                editing = editing,
                                selected = (selection as? Selection.Change)?.let { changeIndex(it.ms) }?.takeIf { it in item.changes },
                                field = field,
                                focusTurn = focusTurn,
                                invalid = invalid,
                                onFieldChange = { field = it.copy(text = it.text.replace("\n", "").take(16)) },
                                onFieldDone = { commit(); if (!invalid) open(null) },
                                onSeek = onSeek,
                                onSelect = { index -> startEditing(Selection.Change(layout.chart.changes[index].ms)) }
                            )
                        } else LineRow(
                            layout = layout,
                            changes = item.changes,
                            current = if (editing) -1 else currentChange,
                            simple = simple && !editing,
                            semitones = semitones,
                            editing = editing,
                            selected = (selection as? Selection.Change)?.let { changeIndex(it.ms) }?.takeIf { it in item.changes },
                            field = field,
                            focusTurn = focusTurn,
                            invalid = invalid,
                            onFieldChange = { field = it.copy(text = it.text.replace("\n", "").take(16)) },
                            onFieldDone = { commit(); if (!invalid) open(null) },
                            onSeek = onSeek,
                            onSelect = { index -> startEditing(Selection.Change(layout.chart.changes[index].ms)) }
                        )
                    }
                }
            }
        }

        // The edit bar: one slim row pinned above the chart while editing, whatever is scrolled; the chart starts below it
        AnimatedVisibility(
            visible = editing,
            enter = fadeIn() + expandVertically(expandFrom = Alignment.Top),
            exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Top),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 4.dp).zIndex(2f)
        ) {
            EditBar(
                canUndo = editState.canUndo,
                canRedo = editState.canRedo,
                title = when (val s = selection) {
                    is Selection.Beat -> base.bars.getOrNull(s.cell.bar)?.let { context.getString(R.string.edit_selected_beat, it.number, s.cell.beat + 1) }
                    is Selection.Change -> context.getString(R.string.edit_selected_change, ChordChartLayout.clock(s.ms))
                    is Selection.Lyric -> context.getString(R.string.edit_selected_lyric, ChordChartLayout.clock(s.startMs))
                    is Selection.Name -> base.sections.firstOrNull { it.start == s.start }?.let { sectionRange(context, base, it) }
                    null -> null
                },
                onDone = { finishEditing() },
                onUndo = { undo() },
                onRedo = { redo() },
                modifier = Modifier.onSizeChanged { barHeight = it.height }
            ) { close ->
                // The rare ones: back to the generated chart (lyrics: to the captions, only where the user made their own), pasting lyrics
                val ownLyrics = !Lyrics.isCaptions(edits.lyrics)
                listOfNotNull(
                    Triple(R.string.reset_sections, true, false) to false,
                    Triple(R.string.reset_chords, false, true) to false,
                    (Triple(R.string.reset_lyrics, false, false) to true).takeIf { ownLyrics },
                    Triple(R.string.reset_everything, true, true) to ownLyrics
                ).forEach { (what, lyrics) ->
                    val (label, sections, chords) = what
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.edit_reset_item, stringResource(label))) },
                        leadingIcon = { Icon(Icons.Default.RestartAlt, contentDescription = null) },
                        onClick = {
                            close()
                            open(null)
                            actions.onReset(sections, chords, lyrics)
                            say(context.getString(R.string.reset_done), offerUndo = true)
                        }
                    )
                }
                if (showLyrics) DropdownMenuItem(
                    text = { Text(stringResource(R.string.edit_paste_lyrics_menu)) },
                    leadingIcon = { Icon(Icons.Outlined.ContentPaste, contentDescription = null) },
                    onClick = { close(); pasteLyrics() }
                )
            }
        }

        // The tools for what is in hand, and what the last action did: one thin strip on the keyboard (or the pane's foot)
        AnimatedVisibility(
            visible = dockShown,
            enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
            exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = with(density) { coveredPx.toDp() })
                .zIndex(2f)
        ) {
            EditDock(
                status = status.takeIf { !compactTyping },
                onStatusUndo = { undo(); status = null },
                modifier = Modifier.onSizeChanged { dockHeight = it.height }
            ) {
                when {
                    selection is Selection.Name -> NameTools(
                        section = base.sections.firstOrNull { it.start == (selection as Selection.Name).start },
                        index = base.sections.indexOfFirst { it.start == (selection as Selection.Name).start },
                        layout = base,
                        editable = editable,
                        layoutIndex = layoutIndex(editable, (selection as Selection.Name).start),
                        wholeGroup = wholeGroup,
                        onWholeGroup = { wholeGroup = it },
                        onName = { name ->
                            field = TextFieldValue(name, TextRange(name.length))
                            commit()
                        },
                        onSuggested = { section ->
                            actions.onRename(chart, serverUnits, section, "", wholeGroup)
                            say(context.getString(R.string.status_renamed, ChartText.suggestedName(context, section)))
                            open(Selection.Name(section.start), ChartText.suggestedName(context, section))
                        },
                        onMoveEdge = { section, start, delta ->
                            val name = ChartText.sectionName(context, section)
                            // In the user's units (bars, or the chart's own changes), as the move is made
                            val unit = editable.sections.getOrNull(layoutIndex(editable, section.start))
                            if (unit != null) {
                                val newStart = if (start) unit.start + delta else unit.start
                                val newEnd = if (start) unit.end else unit.end + delta
                                val message = if (chart.unitIsBars) context.getString(R.string.status_section_bars, name,
                                    base.bars.getOrNull(newStart)?.number ?: (newStart + 1), base.bars.getOrNull(newEnd - 1)?.number ?: newEnd)
                                    else context.getString(R.string.status_section_span, name,
                                        ChordChartLayout.clock(chart.changes.getOrNull(newStart)?.ms ?: 0),
                                        ChordChartLayout.clock(chart.changes.getOrNull(newEnd)?.ms ?: score.endMs))
                                commit()
                                sectionEdit("move section edge", message, section.start) { l, i, now -> SectionEdits.moveEdge(l, i, start, delta, now) }
                                if (start) open(Selection.Name(shownUnitOf(newStart)), field.text, focus = false)
                            }
                        },
                        onMerge = { section ->
                            commit()
                            sectionEdit("merge sections", context.getString(R.string.status_section_merged), section.start, offerUndo = true) { l, i, now ->
                                SectionEdits.mergeWithNext(l, i, now)
                            }
                        },
                        onTimes = { section, times ->
                            commit()
                            sectionEdit("section passes", context.getString(R.string.status_section_times, ChartText.sectionName(context, section), times), section.start) { l, i, now ->
                                SectionEdits.setTimes(l, i, times, now)
                            }
                        },
                        onRemove = { section ->
                            commit()
                            open(null)
                            sectionEdit("remove section", context.getString(R.string.status_section_removed), section.start, offerUndo = true) { l, i, now ->
                                SectionEdits.remove(l, i, now)
                            }
                        }
                    )
                    selection is Selection.Lyric -> {
                        val s = selection as Selection.Lyric
                        val index = Lyrics.indexAt(lyricLines, s.startMs)
                        val cursor = field.selection.start
                        ToolRow {
                            Tool(Icons.Default.ContentCut, stringResource(R.string.lyric_split),
                                description = stringResource(R.string.lyric_split_description),
                                enabled = index >= 0 && cursor in 1 until field.text.length) { splitLyric() }
                            Tool(Icons.Default.CallMerge, stringResource(R.string.lyric_join),
                                enabled = index >= 0 && index + 1 < lyricLines.size) { joinLyric() }
                            Tool(Icons.Outlined.DeleteOutline, stringResource(R.string.lyric_remove), enabled = index >= 0) { removeLyric() }
                            ToolDivider()
                            Text(stringResource(R.string.lyric_start), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (metered) Tool(Icons.Default.KeyboardDoubleArrowLeft, "", stringResource(R.string.lyric_bar_earlier),
                                enabled = canMoveLyric(bars = -1)) { moveLyric(bars = -1) }
                            Tool(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "", stringResource(R.string.lyric_beat_earlier),
                                enabled = canMoveLyric(beats = -1)) { moveLyric(beats = -1) }
                            Tool(Icons.AutoMirrored.Filled.KeyboardArrowRight, "", stringResource(R.string.lyric_beat_later),
                                enabled = canMoveLyric(beats = 1)) { moveLyric(beats = 1) }
                            if (metered) Tool(Icons.Default.KeyboardDoubleArrowRight, "", stringResource(R.string.lyric_bar_later),
                                enabled = canMoveLyric(bars = 1)) { moveLyric(bars = 1) }
                            if (index >= 0) Text(ChordChartLayout.clock(s.startMs), style = MaterialTheme.typography.labelLarge, color = Ink,
                                modifier = Modifier.padding(start = 4.dp))
                        }
                    }
                    selection is Selection.Beat || selection is Selection.Change -> {
                        val s = selection
                        val bar = (s as? Selection.Beat)?.let { base.bars.getOrNull(it.cell.bar) }
                        val place = placeOf(s)
                        val hasChange = when (s) {
                            is Selection.Beat -> bar != null && (bar.changed[s.cell.beat] || s.chord != null)
                            is Selection.Change -> changeIndex(s.ms) >= 0
                            else -> false
                        }
                        val canMove = when (s) {
                            is Selection.Beat -> typed != null || s.chord != null || (bar != null && bar.changed[s.cell.beat] && bar.cells[s.cell.beat] >= 0)
                            is Selection.Change -> hasChange
                            else -> false
                        }
                        // The shown unit in hand (bar, or change) and the section holding it
                        val unit = when (s) {
                            is Selection.Beat -> s.cell.bar
                            is Selection.Change -> changeIndex(s.ms)
                            else -> -1
                        }
                        val sectionIndex = when {
                            unit < 0 -> -1
                            chart.unitIsBars -> base.sectionOf(unit)
                            else -> base.sections.indexOfFirst { unit in it.start until it.end }
                        }
                        val key = ChordSymbols.key(if (bar != null) base.sections.getOrNull(sectionIndex)?.key ?: chart.key else chart.key, semitones)
                        ChordTools(
                            key = key,
                            // The kinds of chord on the root typed, else on the chord sounding there
                            root = typed?.let { ChordSymbols.pitchName(it.rootPc + semitones, key.fifths) }
                                ?: Regex("^[A-G][#b]?").find(field.text.trim().ifEmpty { initial })?.value
                                ?: (s as? Selection.Beat)?.let { beat ->
                                    base.chordAt(beat.cell).takeIf { it >= 0 }?.let {
                                        ChordSymbols.parts(base.chart.chords[it], false, semitones, base.fifthsAt(beat.cell.bar)).root
                                    }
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
                            Tool(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.chord_earlier),
                                description = stringResource(R.string.chord_earlier_description),
                                enabled = canMove && canMoveBy(-1)) { moveChord(-1) }
                            Tool(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.chord_later),
                                description = stringResource(R.string.chord_later_description),
                                enabled = canMove && canMoveBy(1), iconAfter = true) { moveChord(1) }
                            // Without bars there are no empty beats to tap: a chord is added a beat after this one
                            if (s is Selection.Change) Tool(Icons.Default.Add, stringResource(R.string.chord_add_after),
                                description = stringResource(R.string.chord_add_after_description), enabled = hasChange && canMoveBy(1)) { addChordAfter() }
                            Tool(Icons.Outlined.DeleteOutline, stringResource(R.string.chord_remove),
                                description = stringResource(R.string.chord_remove_description), enabled = hasChange) { removeChord() }
                            Tool(Icons.Outlined.Restore, stringResource(R.string.chord_revert),
                                description = stringResource(R.string.chord_revert_description),
                                enabled = place != null && ChordEditing.isEdited(edits.chords, place)) { revertChord() }
                            if (unit >= 0) {
                                val units = if (chart.unitIsBars) base.bars.size else base.chart.changes.size
                                fun free(u: Int) = if (chart.unitIsBars) base.sectionOf(u) < 0 else base.sections.none { u in it.start until it.end }
                                if (sectionIndex < 0) Tool(Icons.Outlined.AddBox, stringResource(R.string.section_add_here)) {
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
                                } else if (unit > base.sections[sectionIndex].start) Tool(Icons.Default.ContentCut, stringResource(R.string.section_split_here),
                                    description = if (bar != null) stringResource(R.string.section_split_description, bar.number) else null) {
                                    if (mayClose()) {
                                        commit()
                                        val at = unitOf(unit)
                                        val message = if (bar != null) context.getString(R.string.status_section_split, bar.number)
                                            else context.getString(R.string.status_section_added)
                                        sectionEdit("split section", message, base.sections[sectionIndex].start) { l, i, now -> SectionEdits.split(l, i, at, now) }
                                        open(Selection.Name(unit), context.getString(R.string.section_section))
                                    }
                                }
                            }
                        }
                    }
                    else -> {}
                }
            }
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

/** What the chart's list shows, one row each; [key] stays with the row as rows fold and unfold. */
private sealed interface ChartItem {
    val key: String
    data object Top : ChartItem { override val key = "top" }
    data class Heading(val section: Int) : ChartItem { override val key get() = "h$section" }
    /** A row of bars; [folded]: of a section played several times, its first pass standing for all. */
    data class Bars(val bars: List<Int>, val folded: Boolean) : ChartItem {
        override val key get() = "b${bars.first()}"
        fun shows(layout: ChordChartLayout, bar: Int) = (if (folded) layout.shownBar(bar, folded = true) else bar) in bars
    }
    /** Not metered: a chord line; [lyrics] the lyric lines starting on it, when the chart is written with words (null otherwise). */
    data class Line(val changes: List<Int>, val lyrics: List<Int>? = null) : ChartItem { override val key get() = "l${changes.first()}" }
    /** With words: a line of the chart ([ChordChartLayout.lyricRows] [row]), its words before its bars. */
    data class Words(val row: Int, val bars: IntRange) : ChartItem { override val key get() = "w${bars.first}" }
}

/** Where an item stands in a boxed chorus: [first] and [last] close the frame above and below. */
private data class Band(val first: Boolean, val last: Boolean)

/** The section each item of the chart belongs to, or null. */
private fun sectionOfItem(layout: ChordChartLayout, item: ChartItem): Int? = when (item) {
    ChartItem.Top -> null
    is ChartItem.Heading -> item.section
    is ChartItem.Bars -> layout.sectionOf(item.bars.first()).takeIf { it >= 0 }
    is ChartItem.Words -> layout.lyricRows.getOrNull(item.row)?.section
    is ChartItem.Line -> layout.sections.indexOfFirst { item.changes.first() in it.start until it.end }.takeIf { it >= 0 }
}

/** Each item's place in a chorus's frame (null outside choruses, as [isChorus] tells them). */
private fun chorusBands(layout: ChordChartLayout, items: List<ChartItem>, isChorus: (ChartSection) -> Boolean): List<Band?> {
    val chorus = layout.sections.map(isChorus)
    val sections = items.map { sectionOfItem(layout, it)?.takeIf { s -> chorus.getOrElse(s) { false } } }
    return sections.indices.map { i ->
        val s = sections[i] ?: return@map null
        Band(first = sections.getOrNull(i - 1) != s, last = sections.getOrNull(i + 1) != s)
    }
}

/** A thin frame around a chorus, drawn a little out into the list's margin, one item's part at a time. */
private fun Modifier.chorusBox(band: Band?, color: Color): Modifier = if (band == null) this else drawBehind {
    val out = 8.dp.toPx()
    val r = 8.dp.toPx()
    val top = if (band.first) 2.dp.toPx() else -r * 2
    val bottom = if (band.last) size.height - 2.dp.toPx() else size.height + r * 2
    clipRect(left = -out - 2f, top = 0f, right = size.width + out + 2f, bottom = size.height) {
        drawRoundRect(color.copy(alpha = 0.04f), topLeft = Offset(-out, top), size = Size(size.width + out * 2, bottom - top), cornerRadius = CornerRadius(r))
        drawRoundRect(color.copy(alpha = 0.45f), topLeft = Offset(-out, top), size = Size(size.width + out * 2, bottom - top), cornerRadius = CornerRadius(r),
            style = Stroke(width = 1.dp.toPx()))
    }
}

private fun chartItems(layout: ChordChartLayout, perRow: Int, lyricsMode: Boolean, isOpen: (Int) -> Boolean): List<ChartItem> {
    val items = mutableListOf<ChartItem>(ChartItem.Top)
    // Written with words: every bar of every pass (their words differ), a line each as the lyrics break it
    if (lyricsMode && layout.chart.metered) {
        var section: Int? = null
        for ((i, row) in layout.lyricRows.withIndex()) {
            if (row.section != null && row.section != section) items += ChartItem.Heading(row.section)
            section = row.section
            items += ChartItem.Words(i, row.bars)
        }
        return items
    }
    if (lyricsMode) {
        for (block in layout.lineBlocks) {
            block.section?.let { items += ChartItem.Heading(it) }
            block.lines.forEach { items += ChartItem.Line(it, layout.lineLyrics[it.first()].orEmpty()) }
        }
        return items
    }
    if (!layout.chart.metered) {
        for (block in layout.lineBlocks) {
            val section = block.section?.let { layout.sections[it] }
            block.section?.let { items += ChartItem.Heading(it) }
            // A section played several times in a row, folded: the lines of its first pass
            val folded = section != null && !isOpen(block.section) && section.times > 1 && section.passLength != section.end - section.start
            val lines = if (!folded) block.lines else block.lines.filter { it.first() < section!!.start + section.passLength }
            lines.forEach { items += ChartItem.Line(it) }
        }
        return items
    }
    for (block in layout.blocks) {
        val section = block.section
        val open = section == null || isOpen(section)
        if (section != null) {
            items += ChartItem.Heading(section)
            if (layout.sections[section].repeatOf != null && !open) continue
        }
        val folded = !open && block.bars != block.allBars
        (if (folded) block.bars else block.allBars).chunked(perRow).forEach { items += ChartItem.Bars(it, folded) }
    }
    return items
}

/**
 * Keeps the row playing in view: it rests in a band from the top to about two thirds down, and once it leaves it, the
 * row glides (never jumps) to about a quarter of the way down, so what comes next is there to read ahead. A hand
 * scrolling the chart is never fought; the next row brings the chart back. Opened, it is simply there. Not while
 * editing: the chart stays where the user put it.
 */
@Composable
private fun FollowPlayback(listState: LazyListState, target: Int, enabled: Boolean) {
    var placed by remember { mutableStateOf(false) }
    LaunchedEffect(target, enabled) {
        if (!enabled || target < 0 || listState.isScrollInProgress) return@LaunchedEffect
        val info = listState.layoutInfo
        val height = info.viewportSize.height
        val top = 0
        val rest = top + (height - top) / 4
        // Items' offsets count from the list's top padding (the toolbar's room): in the list's own pixels, that added
        val before = -info.viewportStartOffset
        val row = info.visibleItemsInfo.firstOrNull { it.index == target }
        if (row != null) {
            val y = row.offset + before
            if (y >= top && y + row.size <= height * 2 / 3) {
                placed = true
                return@LaunchedEffect
            }
            if (placed) listState.animateScrollBy((y - rest).toFloat(), tween(durationMillis = 520, easing = FastOutSlowInEasing))
            else listState.scrollBy((y - rest).toFloat())
        } else if (placed) {
            listState.animateScrollToItem(target, -(rest - before).coerceAtLeast(0))
        } else {
            listState.scrollToItem(target, -(rest - before).coerceAtLeast(0))
        }
        placed = true
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChartTop(
    layout: ChordChartLayout,
    semitones: Int,
    simple: Boolean,
    editing: Boolean,
    fitted: Boolean,
    automaticCaptions: Boolean,
    barsHidden: Boolean,
    onSimpleChange: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onToggleBars: () -> Unit
) {
    val context = LocalContext.current
    val chart = layout.chart
    val theme = LocalAppTheme.current
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    // One quiet line, as a songbook heads a song: the key, then tempo and time; the view's two controls small at its end
    Column(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val facts = buildList {
                ChartText.tempo(context, chart.tempo)?.let { add(it) }
                chart.meter?.let { (beats, type) -> add(context.getString(R.string.header_meter, beats, type)) }
                if (semitones != 0) add(context.getString(R.string.header_transposed, ChartText.signed(semitones)))
            }
            val separator = stringResource(R.string.header_separator)
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)) { append(ChartText.songKey(context, chart, semitones)) }
                    // Each fact kept whole on a line ("4/4 time" never split)
                    if (facts.isNotEmpty()) withStyle(SpanStyle(color = quiet, fontSize = 13.sp)) {
                        append(separator + facts.joinToString(separator) { it.replace(' ', '\u00A0') })
                    }
                },
                modifier = Modifier.weight(1f).padding(start = BAR_PAD).semantics { heading() },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!editing) {
                SmallIcon(Icons.Outlined.Edit, stringResource(R.string.edit_chart_description), onClick = onEdit)
                Box {
                    var open by remember { mutableStateOf(false) }
                    SmallIcon(Icons.Default.MoreVert, stringResource(R.string.chart_more)) { open = true }
                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.chords_simple)) },
                            leadingIcon = { Icon(Icons.Default.Check, contentDescription = null, tint = if (simple) theme.primaryColor else Color.Transparent) },
                            onClick = { open = false; onSimpleChange(!simple) },
                            modifier = Modifier.semantics { toggleableState = if (simple) ToggleableState.On else ToggleableState.Off }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(if (barsHidden) R.string.chart_show_bars else R.string.chart_full_screen)) },
                            leadingIcon = { Icon(if (barsHidden) Icons.Default.FullscreenExit else Icons.Default.Fullscreen, contentDescription = null) },
                            onClick = { open = false; onToggleBars() }
                        )
                    }
                }
            }
        }
        val notes = listOfNotNull(
            R.string.chords_by_time.takeIf { !chart.metered },
            R.string.sections_from_earlier_chart.takeIf { fitted },
            R.string.lyrics_automatic.takeIf { automaticCaptions }
        )
        notes.forEach { Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = quiet, modifier = Modifier.padding(start = BAR_PAD)) }
    }
}

/** A small icon button (40 dp to touch), its name in a tooltip on a long press or hover, and for TalkBack. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SmallIcon(
    icon: ImageVector,
    label: String,
    enabled: Boolean = true,
    tint: Color = LocalAppTheme.current.primaryColor,
    onClick: () -> Unit
) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Below),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState()
    ) {
        IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(40.dp).semantics { contentDescription = label }) {
            Icon(icon, contentDescription = null, tint = if (enabled) tint else MaterialTheme.colorScheme.outline, modifier = Modifier.size(20.dp))
        }
    }
}

/**
 * The edit bar, one slim row pinned above the chart: Done, undo and redo (their keys in the tooltips), what is in hand,
 * and the rare actions in a menu ([menu]: resets, pasting lyrics).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditBar(
    canUndo: Boolean,
    canRedo: Boolean,
    title: String?,
    onDone: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    modifier: Modifier = Modifier,
    menu: @Composable ColumnScope.(close: () -> Unit) -> Unit
) {
    val theme = LocalAppTheme.current
    Surface(
        modifier = modifier.fillMaxWidth().padding(horizontal = 8.dp).widthIn(max = 1000.dp),
        shape = RoundedCornerShape(12.dp),
        // The piano roll's own surface, as its toolbar's buttons
        color = ColorSurface,
        border = androidx.compose.foundation.BorderStroke(1.dp, Ink.copy(alpha = 0.10f)),
        shadowElevation = 2.dp
    ) {
        Row(Modifier.padding(horizontal = 4.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            val done = stringResource(R.string.edit_sections_done)
            TooltipBox(
                positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Below),
                tooltip = { PlainTooltip { Text(done) } },
                state = rememberTooltipState()
            ) {
                FilledTonalIconButton(
                    onClick = onDone,
                    modifier = Modifier.size(40.dp).semantics { contentDescription = done },
                    colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = theme.primaryColor.copy(alpha = 0.18f), contentColor = Ink)
                ) { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(20.dp)) }
            }
            SmallIcon(Icons.AutoMirrored.Filled.Undo, stringResource(R.string.edit_undo_shortcut), enabled = canUndo, onClick = onUndo)
            SmallIcon(Icons.AutoMirrored.Filled.Redo, stringResource(R.string.edit_redo_shortcut), enabled = canRedo, onClick = onRedo)
            Text(
                title.orEmpty(),
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End
            )
            Box {
                var open by remember { mutableStateOf(false) }
                SmallIcon(Icons.Default.MoreVert, stringResource(R.string.edit_more)) { open = true }
                DropdownMenu(expanded = open, onDismissRequest = { open = false }) { menu { open = false } }
            }
        }
    }
}

/**
 * The strip at the chart's foot while editing, on the keyboard when it is up: what the last action did (with Undo
 * where it undid much), then [content], the tools for what is in hand.
 */
@Composable
private fun EditDock(status: EditStatus?, onStatusUndo: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = ColorSurface,
        border = androidx.compose.foundation.BorderStroke(1.dp, Ink.copy(alpha = 0.08f)),
        shadowElevation = 2.dp
    ) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 2.dp)) {
            if (status != null) StatusLine(status, onStatusUndo, Modifier.fillMaxWidth())
            content()
        }
    }
}

/** What the last action did, said once (TalkBack too), with the way back where it undid much. */
@Composable
private fun StatusLine(status: EditStatus, onUndo: () -> Unit, modifier: Modifier = Modifier) {
    val theme = LocalAppTheme.current
    Row(
        modifier = modifier
            .heightIn(min = 32.dp)
            .padding(start = 4.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(status.text, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (status.offerUndo) TextButton(onClick = onUndo, contentPadding = PaddingValues(horizontal = 10.dp), modifier = Modifier.heightIn(min = 32.dp)) {
            Text(stringResource(R.string.edit_undo), color = theme.primaryColor, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** A row of tools that scrolls sideways when the screen is narrow. */
@Composable
private fun ToolRow(content: @Composable RowScope.() -> Unit) {
    val scroll = rememberScrollState()
    val surface = ColorSurface
    Box(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(scroll).heightIn(min = 44.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
        // More tools past the edge: the row fades out there, so it reads as one to slide
        if (scroll.canScrollForward) Box(
            Modifier
                .align(Alignment.CenterEnd)
                .width(28.dp)
                .height(40.dp)
                .background(Brush.horizontalGradient(listOf(surface.copy(alpha = 0f), surface)))
        )
        if (scroll.canScrollBackward) Box(
            Modifier
                .align(Alignment.CenterStart)
                .width(20.dp)
                .height(40.dp)
                .background(Brush.horizontalGradient(listOf(surface, surface.copy(alpha = 0f))))
        )
    }
}

/** A thin upright line between groups of tools. */
@Composable
private fun ToolDivider() {
    Box(Modifier.padding(horizontal = 4.dp).size(width = 1.dp, height = 20.dp).background(MaterialTheme.colorScheme.outlineVariant))
}

/**
 * A tool: with an icon, a small icon button, its name ([label], or [description] where there is one) in a tooltip and
 * for TalkBack; without, a small chip of its name (a section's name to give). 40 dp to touch either way.
 */
@Composable
private fun Tool(
    icon: ImageVector?,
    label: String,
    description: String? = null,
    enabled: Boolean = true,
    @Suppress("UNUSED_PARAMETER") iconAfter: Boolean = false,
    onClick: () -> Unit
) {
    if (icon != null) return SmallIcon(icon, description ?: label, enabled = enabled, onClick = onClick)
    val theme = LocalAppTheme.current
    Box(
        modifier = Modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { description?.let { contentDescription = it } }
            .padding(vertical = 6.dp)
            .border(1.dp, theme.primaryColor.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (enabled) Ink else MaterialTheme.colorScheme.outline, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

/** A chord to put in with one tap, set as the chart sets it. */
@Composable
private fun ChordChip(text: String, onClick: () -> Unit) {
    val theme = LocalAppTheme.current
    Box(
        modifier = Modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .semantics { contentDescription = text }
            .padding(vertical = 6.dp)
            .background(theme.primaryColor.copy(alpha = 0.10f), RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(ChordTypeset.typed(text, 15.sp), color = Ink, fontWeight = FontWeight.SemiBold)
    }
}

/** The chords of [key] and the kinds of chord on [root]: one tap each, kept at once; and why the typed one can't be. */
@Composable
private fun ChordTools(
    key: com.lumenchord.pianoweave.sheet.ChartKey,
    root: String,
    invalid: Boolean,
    onChord: (String) -> Unit,
    onDiscard: () -> Unit,
    tools: @Composable RowScope.() -> Unit
) {
    // What is wrong, and the one way to let go of it (it is never dropped otherwise)
    if (invalid) Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.chord_invalid),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f, fill = false).padding(horizontal = 4.dp, vertical = 2.dp).semantics { liveRegion = LiveRegionMode.Polite }
        )
        val description = stringResource(R.string.chord_discard_description)
        TextButton(onClick = onDiscard, modifier = Modifier.semantics { contentDescription = description }) {
            Text(stringResource(R.string.chord_discard), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
        }
    }
    // One strip: what can be done to the chord first (never past the edge), then chords to put in with a tap
    ToolRow {
        tools()
        ToolDivider()
        ChordEditing.diatonic(key).forEach { ChordChip(it) { onChord(it) } }
        ToolDivider()
        listOf("", "m", "7", "maj7", "m7", "sus4", "sus2", "dim", "add9", "madd9").forEach { q -> ChordChip(root + q) { onChord(root + q) } }
    }
}

/** A section in hand: the usual names, naming all with its chords, the guess back; and its bars: edges, merge, passes, removal. */
@Composable
private fun NameTools(
    section: ChartSection?,
    index: Int,
    layout: ChordChartLayout,
    editable: SectionLayout,
    layoutIndex: Int,
    wholeGroup: Boolean,
    onWholeGroup: (Boolean) -> Unit,
    onName: (String) -> Unit,
    onSuggested: (ChartSection) -> Unit,
    onMoveEdge: (ChartSection, Boolean, Int) -> Unit,
    onMerge: (ChartSection) -> Unit,
    onTimes: (ChartSection, Int) -> Unit,
    onRemove: (ChartSection) -> Unit
) {
    section ?: return
    val context = LocalContext.current
    val groupSize = layout.sections.count { it.group == section.group }
    val i = layoutIndex
    fun can(op: (SectionLayout) -> SectionLayout) = i >= 0 && op(editable).sections != editable.sections
    // One strip: the section's bars first (edges, passes, merge, removal), then names to give it with a tap
    ToolRow {
        Text(stringResource(R.string.section_start_label), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Tool(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "", stringResource(R.string.section_start_earlier),
            enabled = can { SectionEdits.moveEdge(it, i, true, -1, 1) }) { onMoveEdge(section, true, -1) }
        Tool(Icons.AutoMirrored.Filled.KeyboardArrowRight, "", stringResource(R.string.section_start_later),
            enabled = can { SectionEdits.moveEdge(it, i, true, 1, 1) }) { onMoveEdge(section, true, 1) }
        Text(stringResource(R.string.section_end_label), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Tool(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "", stringResource(R.string.section_end_earlier),
            enabled = can { SectionEdits.moveEdge(it, i, false, -1, 1) }) { onMoveEdge(section, false, -1) }
        Tool(Icons.AutoMirrored.Filled.KeyboardArrowRight, "", stringResource(R.string.section_end_later),
            enabled = can { SectionEdits.moveEdge(it, i, false, 1, 1) }) { onMoveEdge(section, false, 1) }
        Spacer(Modifier.width(4.dp))
        val choices = SectionEdits.timesChoices(editable, i)
        val times = editable.sections.getOrNull(i)?.times ?: 1
        val fewer = choices.lastOrNull { it < times }
        val more = choices.firstOrNull { it > times }
        Text(stringResource(R.string.section_passes), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Tool(Icons.Default.Remove, "", stringResource(R.string.section_passes_fewer), enabled = fewer != null) { fewer?.let { onTimes(section, it) } }
        Text(stringResource(R.string.section_times_mark, times), style = MaterialTheme.typography.titleSmall, color = Ink,
            modifier = Modifier.semantics { contentDescription = context.getString(R.string.section_times_description, times) })
        Tool(Icons.Default.Add, "", stringResource(R.string.section_passes_more), enabled = more != null) { more?.let { onTimes(section, it) } }
        Spacer(Modifier.width(4.dp))
        Tool(Icons.Default.CallMerge, stringResource(R.string.section_merge), enabled = index in 0 until layout.sections.size - 1) { onMerge(section) }
        Tool(Icons.Outlined.DeleteOutline, stringResource(R.string.section_remove)) { onRemove(section) }
        ToolDivider()
        if (section.label != null) Tool(Icons.Outlined.Restore, stringResource(R.string.rename_use_suggested, ChartText.suggestedName(context, section))) { onSuggested(section) }
        if (groupSize > 1) FilterChip(
            selected = wholeGroup,
            onClick = { onWholeGroup(!wholeGroup) },
            label = { Text(stringResource(R.string.rename_whole_group, groupSize)) },
            leadingIcon = if (wholeGroup) { { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) } } else null
        )
        ChartText.suggestions(context).forEach { name -> Tool(null, name) { onName(name) } }
    }
}

@Composable
private fun SectionHeading(
    layout: ChordChartLayout,
    index: Int,
    name: String,
    repeatOf: String?,
    isExpanded: Boolean,
    isCurrent: Boolean,
    semitones: Int,
    editing: Boolean,
    isSelected: Boolean,
    focusTurn: FocusTurn,
    field: TextFieldValue?,
    onFieldChange: (TextFieldValue) -> Unit,
    onFieldDone: () -> Unit,
    onToggle: () -> Unit,
    onSelect: () -> Unit
) {
    val context = LocalContext.current
    val theme = LocalAppTheme.current
    val section = layout.sections[index]
    val timesWords = if (section.times > 1) stringResource(R.string.section_times_description, section.times) else null
    val select by rememberUpdatedState(onSelect)
    // A songbook's label: small capitals, quiet, the chart's left edge
    val nameStyle = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, letterSpacing = 1.2.sp, color = theme.chordInk())
    // Clear space between sections; a section's own rows stay close under its name
    Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = if (editing) 40.dp else 28.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (isSelected) theme.primaryColor.copy(alpha = 0.10f) else Color.Transparent)
                .pointerInput(editing, isSelected) {
                    if (!isSelected) detectTapGestures(onTap = { if (editing) select() }, onLongPress = { select() })
                }
                .semantics(mergeDescendants = !isSelected) {
                    heading()
                    if (editing && !isSelected) onClick(context.getString(R.string.rename_label)) { onSelect(); true }
                    if (!editing) onLongClick(context.getString(R.string.edit_this_cell)) { onSelect(); true }
                },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Spacer(Modifier.width(BAR_PAD))
            if (isSelected && field != null) {
                // The name typed where it stands, in its own type
                val focus = remember { FocusRequester() }
                LaunchedEffect(focusTurn.serial) { if (focusTurn.take()) runCatching { focus.requestFocus() } }
                BasicTextField(
                    value = field,
                    onValueChange = onFieldChange,
                    singleLine = true,
                    textStyle = nameStyle.copy(color = Ink, fontSize = 16.sp, letterSpacing = 0.sp),
                    cursorBrush = SolidColor(theme.primaryColor),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, capitalization = KeyboardCapitalization.Words),
                    keyboardActions = KeyboardActions(onDone = { onFieldDone() }),
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focus)
                        .semantics { contentDescription = context.getString(R.string.rename_label) }
                        .drawWithCache {
                            val y = size.height + 2.dp.toPx()
                            onDrawBehind { drawLine(theme.primaryColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 2.dp.toPx()) }
                        }
                )
            } else {
                Text(
                    name.uppercase(),
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .semantics { contentDescription = name }
                        // Editing: a name is a place to tap, as beats are
                        .then(if (editing) Modifier.drawWithCache {
                            val y = size.height
                            onDrawBehind { drawLine(theme.primaryColor.copy(alpha = 0.3f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx()) }
                        } else Modifier),
                    style = nameStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (section.times > 1) Text(
                stringResource(R.string.section_times_mark, section.times),
                modifier = Modifier
                    .padding(start = 8.dp)
                    .semantics { contentDescription = timesWords.orEmpty() },
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = theme.primaryColor
            )
            if (!isSelected) Spacer(Modifier.weight(0.01f))
            section.key?.let {
                Text(
                    context.getString(R.string.section_key, ChartText.keyName(context, ChordSymbols.key(it, semitones))),
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .border(1.dp, theme.primaryColor.copy(alpha = 0.4f), PillShape)
                        .padding(horizontal = 8.dp, vertical = 1.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = theme.primaryColor,
                    maxLines = 1
                )
            }
        }
        if (repeatOf != null) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = BAR_PAD)) {
            Text(
                stringResource(R.string.section_repeat_of, repeatOf),
                modifier = Modifier.weight(1f, fill = false),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            TextButton(onClick = onToggle) {
                Text(stringResource(if (isExpanded) R.string.section_hide_bars else R.string.section_show_bars), color = theme.primaryColor)
            }
        } else if (section.times > 1 && section.passLength != section.end - section.start) {
            TextButton(onClick = onToggle, contentPadding = PaddingValues(horizontal = BAR_PAD)) {
                val words = when {
                    !layout.chart.unitIsBars -> if (isExpanded) R.string.section_show_one else R.string.section_show_all
                    isExpanded -> R.string.section_hide_bars
                    else -> R.string.section_show_bars
                }
                Text(stringResource(words), color = theme.primaryColor)
            }
        }
    }
}

/**
 * A line of the chart written with words: on a wide screen its words on the left and its bars to the right (four to a
 * row), as a chord sheet writes them; on a narrow one the words above the bars.
 */
@Composable
private fun WordsRow(wide: Boolean, isCurrent: Boolean, chunks: Int, words: @Composable (Modifier) -> Unit, bars: @Composable (chunk: Int) -> Unit) {
    val theme = LocalAppTheme.current
    // The line being sung, lit as a whole: its words and its bars
    val glow by animateFloatAsState(if (isCurrent) 1f else 0f, tween(durationMillis = 260), label = "line")
    val lit = Modifier.drawBehind { if (glow > 0f) drawRoundRect(theme.primaryColor.copy(alpha = 0.07f * glow), cornerRadius = CornerRadius(8.dp.toPx())) }
    // Wide, as a songbook writes it: the words, then their bars on the same line
    if (wide) Row(Modifier.fillMaxWidth().then(lit), verticalAlignment = Alignment.CenterVertically) {
        words(Modifier.weight(1f - WORDS_BARS_SHARE).padding(start = BAR_PAD, end = 12.dp))
        Column(Modifier.weight(WORDS_BARS_SHARE)) { for (c in 0 until chunks) bars(c) }
    } else Column(Modifier.fillMaxWidth().then(lit)) {
        for (c in 0 until chunks) {
            bars(c)
            // Under the chords they are sung to, on the left edge the chords keep
            if (c == 0) words(Modifier.fillMaxWidth().padding(start = BAR_PAD, bottom = 4.dp))
        }
    }
}

/**
 * How far in a line's words start: under beat [beat] of bar [at] of a row of [perRow] bars [room] wide, as the bars
 * draw it; at that bar's first beat if the words ([text] wide) would run off the row from there, else at the row's.
 */
private fun wordsIndent(room: Dp, perRow: Int, at: Int, beat: Int, beats: Int, text: Dp): Dp {
    val bar = room / perRow
    val barStart = bar * at + BAR_PAD
    val onBeat = barStart + (bar - BAR_PAD * 1.5f) / beats * beat
    return when {
        onBeat + text <= room -> onBeat
        barStart + text <= room -> barStart
        else -> BAR_PAD
    }
}

/**
 * The words of a line of the chart: each lyric line starting on it (captions split lines anywhere, so there may be
 * several), lit while it is sung. A tap moves the song there, a long press starts editing it; editing, a tap puts a
 * field in place of the words, and a line without words offers to add some.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun LyricWords(
    lines: List<LyricLine>,
    indices: List<Int>,
    rowStartMs: Long,
    isCurrent: Boolean,
    editing: Boolean,
    selected: Selection.Lyric?,
    field: TextFieldValue,
    focusTurn: FocusTurn,
    onFieldChange: (TextFieldValue) -> Unit,
    onFieldDone: () -> Unit,
    onSeek: (Long) -> Unit,
    onSelect: (Selection.Lyric) -> Unit,
    modifier: Modifier,
    offerAdd: Boolean = false
) {
    val theme = LocalAppTheme.current
    val editLabel = stringResource(R.string.edit_this_cell)
    val style = TextStyle(fontSize = LYRIC_SIZE, lineHeight = 24.sp, color = if (isCurrent) theme.primaryColor else Ink)
    // A line without words offers some only while it is in hand: nowhere else, so the chart stays a chart
    val adding = selected?.isNew == true && selected.startMs == rowStartMs
    if (indices.isEmpty() && !(editing && (offerAdd || adding))) {
        Spacer(modifier)
        return
    }
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        for ((k, i) in indices.withIndex()) {
            val line = lines.getOrNull(i) ?: continue
            // Lines that share a line of the chart: a quiet slash between them, as lyric sheets mark a line break
            if (k > 0) Text("/", style = style.copy(color = MaterialTheme.colorScheme.outline), modifier = Modifier.padding(vertical = 3.dp))
            if (selected != null && !selected.isNew && selected.startMs == line.startMs) {
                LyricField(field, focusTurn, onFieldChange, onFieldDone, style, Modifier.fillMaxWidth())
            } else Text(
                line.text,
                style = style,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .combinedClickable(
                        onClickLabel = if (editing) editLabel else null,
                        onLongClickLabel = editLabel,
                        onLongClick = { onSelect(Selection.Lyric(line.startMs)) },
                        onClick = { if (editing) onSelect(Selection.Lyric(line.startMs)) else onSeek(line.startMs) }
                    )
                    // Editing: words are a place to tap, as beats are
                    .then(if (editing) Modifier.drawWithCache {
                        val y = size.height - 1.dp.toPx()
                        onDrawBehind { drawLine(theme.primaryColor.copy(alpha = 0.35f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx()) }
                    } else Modifier)
                    .padding(vertical = 3.dp)
            )
        }
        if (indices.isEmpty()) {
            if (selected?.isNew == true && selected.startMs == rowStartMs) {
                LyricField(field, focusTurn, onFieldChange, onFieldDone, style, Modifier.fillMaxWidth())
            } else Row(
                modifier = Modifier
                    .heightIn(min = 32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClickLabel = stringResource(R.string.lyric_add)) { onSelect(Selection.Lyric(rowStartMs, isNew = true)) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Quiet: a place to write, not a button that asks
                val quiet = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                Icon(Icons.Default.Add, contentDescription = null, tint = quiet, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(2.dp))
                Text(stringResource(R.string.lyric_add), style = MaterialTheme.typography.labelMedium, color = quiet)
            }
        }
    }
}

/** A lyric line's words typed in place, in their own type, wrapping as they do; Enter (or the keyboard's Done) keeps them. */
@Composable
private fun LyricField(
    value: TextFieldValue,
    focusTurn: FocusTurn,
    onValueChange: (TextFieldValue) -> Unit,
    onDone: () -> Unit,
    style: TextStyle,
    modifier: Modifier
) {
    val context = LocalContext.current
    val theme = LocalAppTheme.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(focusTurn.serial) { if (focusTurn.take()) runCatching { focus.requestFocus() } }
    BasicTextField(
        value = value,
        onValueChange = { v ->
            // One line of words: Enter keeps them, as Done does
            if ('\n' in v.text) {
                onValueChange(v.copy(text = v.text.replace("\n", "").take(Lyrics.MAX_TEXT)))
                onDone()
            } else onValueChange(v.copy(text = v.text.take(Lyrics.MAX_TEXT)))
        },
        textStyle = style.copy(color = Ink),
        cursorBrush = SolidColor(theme.primaryColor),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, capitalization = KeyboardCapitalization.Sentences),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = modifier
            .focusRequester(focus)
            .semantics { contentDescription = context.getString(R.string.lyric_field) }
            .background(ColorSurface, RoundedCornerShape(6.dp))
            .drawWithCache {
                val y = size.height + 1.dp.toPx()
                onDrawBehind { drawLine(theme.primaryColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 2.dp.toPx()) }
            }
            .padding(horizontal = 4.dp, vertical = 3.dp)
    )
}

/**
 * A chord typed in place of the one shown, at its beat and in its type (the quality set small and raised as it is
 * typed), over the dots it covers; red-edged while it isn't a chord the chart can write.
 */
@Composable
private fun ChordField(
    value: TextFieldValue,
    invalid: Boolean,
    focusTurn: FocusTurn,
    onValueChange: (TextFieldValue) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val theme = LocalAppTheme.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(focusTurn.serial) { if (focusTurn.take()) runCatching { focus.requestFocus() } }
    val edge = if (invalid) MaterialTheme.colorScheme.error else theme.primaryColor
    val hint = stringResource(R.string.chord_field_hint)
    // A long chord in a narrow field is set smaller as it is typed, as the chart shrinks one to fit its beats
    val measurer = rememberTextMeasurer(cacheSize = 8)
    val density = LocalDensity.current
    var room by remember { mutableIntStateOf(0) }
    val size = remember(value.text, room) {
        val fits = room - with(density) { 16.dp.roundToPx() }
        var points = FIELD_CHORD_SIZE.value
        while (room > 0 && points > 12f &&
            measurer.measure(ChordTypeset.typed(value.text, points.sp), TextStyle(fontWeight = FontWeight.SemiBold)).size.width > fits) points -= 1f
        points.sp
    }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = size, color = Ink),
        cursorBrush = SolidColor(theme.primaryColor),
        visualTransformation = { text -> TransformedText(ChordTypeset.typed(text.text, size), OffsetMapping.Identity) },
        keyboardOptions = KeyboardOptions(
            imeAction = ImeAction.Done,
            keyboardType = KeyboardType.Ascii,
            // Never capitals by itself: "Cm7" is not "CM7"
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false
        ),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = modifier
            .onSizeChanged { room = it.width }
            .focusRequester(focus)
            .semantics {
                contentDescription = context.getString(R.string.chord_field)
                if (invalid) error(context.getString(R.string.chord_invalid))
            },
        decorationBox = { inner ->
            Box(
                Modifier
                    .fillMaxSize()
                    .background(ColorSurface, RoundedCornerShape(8.dp))
                    .border(1.5.dp, edge, RoundedCornerShape(8.dp))
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (value.text.isEmpty()) Text(hint, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f), fontSize = 15.sp)
                inner()
            }
        }
    )
}

/**
 * A row of bars in a steady grid: every bar the same width, a thin bar line before each and after the last. A chord
 * stands at its beat, set as printed (quality small and raised) and shrunk only when it wouldn't fit before the next
 * chord; a beat without a change is a small quiet dot. Under the chords is a line's room left free, for lyrics.
 */
@Composable
private fun BarRow(
    layout: ChordChartLayout,
    bars: List<Int>,
    perRow: Int,
    scale: Float,
    litBar: Int,
    simple: Boolean,
    semitones: Int,
    editing: Boolean,
    selected: ChordChartLayout.Cell?,
    field: TextFieldValue,
    focusTurn: FocusTurn,
    invalid: Boolean,
    onFieldChange: (TextFieldValue) -> Unit,
    onFieldDone: () -> Unit,
    onSeek: (Long) -> Unit,
    onSelect: (ChordChartLayout.Cell) -> Unit
) {
    val context = LocalContext.current
    val noChord = stringResource(R.string.chords_no_chord)
    val noChordSpoken = stringResource(R.string.chords_no_chord_spoken)
    Row(Modifier.fillMaxWidth()) {
        for ((i, b) in bars.withIndex()) {
            val bar = layout.bars[b]
            val chords = remember(layout, bar, simple, semitones) { bar.cells.map { layout.cellParts(it, bar.index, simple, semitones) } }
            // Said as a reader would play it: each chord once, by name, dots left out
            val description = remember(chords, bar) {
                val said = bar.cells.indices.mapNotNull { k ->
                    when {
                        chords[k] != null -> ChartText.spoken(context, chords[k]!!)
                        bar.cells[k] == ChordChartLayout.NO_CHORD -> noChordSpoken
                        else -> null
                    }
                }
                context.getString(R.string.chords_bar_description, bar.number, said.joinToString(", "))
            }
            val beat = selected?.takeIf { it.bar == b }?.beat
            Bar(
                cells = bar.cells,
                chords = chords,
                noChord = noChord,
                isCurrent = b == litBar,
                closes = i == bars.size - 1,
                description = description,
                editing = editing,
                selectedBeat = beat,
                scale = scale,
                onSeek = { onSeek(bar.startMs) },
                onSelect = { k -> onSelect(ChordChartLayout.Cell(b, k)) },
                modifier = Modifier.weight(1f).zIndex(if (beat != null) 1f else 0f)
            ) {
                ChordField(field, invalid, focusTurn, onValueChange = onFieldChange, onDone = onFieldDone, modifier = it)
            }
        }
        // A short last row keeps the grid
        repeat(perRow - bars.size) { Spacer(Modifier.weight(1f)) }
    }
}

/**
 * Not metered: a line of chords as a chord sheet writes it, up to four, each in an equal cell (with its time above it
 * while editing: there are no bars to place it by), and a line's room under it for lyrics. The chord sounding is lit; a tap moves
 * the song to a chord, or, editing, takes it in hand: a field in its place.
 */
@Composable
private fun LineRow(
    layout: ChordChartLayout,
    changes: List<Int>,
    current: Int,
    simple: Boolean,
    semitones: Int,
    editing: Boolean,
    selected: Int?,
    field: TextFieldValue,
    focusTurn: FocusTurn,
    invalid: Boolean,
    onFieldChange: (TextFieldValue) -> Unit,
    onFieldDone: () -> Unit,
    onSeek: (Long) -> Unit,
    onSelect: (Int) -> Unit
) {
    val context = LocalContext.current
    val theme = LocalAppTheme.current
    val chart = layout.chart
    val select by rememberUpdatedState(onSelect)
    val seek by rememberUpdatedState(onSeek)
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        for (index in changes) {
            val change = chart.changes[index]
            val parts = ChordSymbols.parts(chart.chords[change.chord!!], simple, semitones, chart.key.fifths)
            val time = ChordChartLayout.clock(change.ms)
            val isCurrent = index == current
            val isSelected = index == selected
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 6.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isCurrent) theme.primaryColor.copy(alpha = 0.16f) else Color.Transparent)
                    .pointerInput(editing, isSelected) {
                        if (!isSelected) detectTapGestures(onTap = { if (editing) select(index) else seek(change.ms) }, onLongPress = { select(index) })
                    }
                    .semantics(mergeDescendants = !isSelected) {
                        contentDescription = context.getString(R.string.chords_change_description, ChartText.spoken(context, parts), time)
                        onClick(if (editing) context.getString(R.string.edit_this_cell) else null) { if (editing) onSelect(index) else onSeek(change.ms); true }
                        if (!editing) onLongClick(context.getString(R.string.edit_this_cell)) { onSelect(index); true }
                    }
                    .heightIn(min = BAR_HEIGHT)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.Center
            ) {
                // Its time only while editing (where to move it); read, the line is the place, as a songbook has it
                if (editing) Text(time, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (isSelected) ChordField(field, invalid, focusTurn, onValueChange = onFieldChange, onDone = onFieldDone,
                    modifier = Modifier.fillMaxWidth().height(34.dp))
                else Text(ChordTypeset.annotated(parts, CHORD_SIZE), fontWeight = FontWeight.Bold, color = theme.chordInk(), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        repeat(ChordChartLayout.LINE_CHORDS - changes.size) { Spacer(Modifier.weight(1f)) }
    }
    Spacer(Modifier.height(LYRICS_ROOM))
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
            if (onRetry != null) RollButton(onClick = onRetry, horizontalPadding = 18.dp) { Text(stringResource(R.string.chords_try_again)) }
        }
    }
}

/**
 * One bar, drawn: its chords at their beats (one after another where one runs on: never over each other), set at
 * [scale] of the chart's size, the same in every bar, on one baseline; dots between. Not editing, a tap moves the song
 * here and a long press starts editing at the beat pressed; editing, a tap takes that beat in hand, and [field] stands
 * in place of its chord, from where the chord stands to the bar's end, never over the chord before it.
 */
@Composable
private fun Bar(
    cells: IntArray,
    chords: List<ChordSymbols.Parts?>,
    noChord: String,
    isCurrent: Boolean,
    closes: Boolean,
    description: String,
    editing: Boolean,
    selectedBeat: Int?,
    scale: Float,
    onSeek: () -> Unit,
    onSelect: (Int) -> Unit,
    modifier: Modifier,
    field: @Composable (Modifier) -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val theme = LocalAppTheme.current
    val measurer = rememberTextMeasurer(cacheSize = 32)
    // Chords bold in the accent, as a songbook sets them apart from the words
    val chordColor = theme.chordInk()
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val line = MaterialTheme.colorScheme.outlineVariant
    val highlight = theme.primaryColor
    val glow by animateFloatAsState(if (isCurrent) 1f else 0f, tween(durationMillis = 260), label = "bar")
    val pad = with(density) { BAR_PAD.toPx() }
    val gap = with(density) { CHORD_GAP.toPx() }
    // The gesture outlives a recomposition: it calls what is current
    val select by rememberUpdatedState(onSelect)
    val seek by rememberUpdatedState(onSeek)
    fun beatAt(x: Float, width: Int) = (((x - pad) / ((width - pad * 1.5f) / cells.size)).toInt()).coerceIn(0, cells.size - 1)
    val editLabel = stringResource(R.string.edit_this_cell)
    BoxWithConstraints(
        modifier = modifier
            .height(BAR_HEIGHT + LYRICS_ROOM)
            .pointerInput(editing, cells.size) {
                detectTapGestures(
                    onTap = { if (editing) select(beatAt(it.x, size.width)) else seek() },
                    onLongPress = { select(beatAt(it.x, size.width)) }
                )
            }
            .semantics(mergeDescendants = selectedBeat == null) {
                contentDescription = description
                if (selectedBeat != null) selected = true
                if (editing) {
                    onClick(editLabel) { onSelect(cells.indices.firstOrNull { cells[it] != ChordChartLayout.HOLD } ?: 0); true }
                    // Every beat a way in, for TalkBack
                    customActions = cells.indices.map { k ->
                        CustomAccessibilityAction(context.getString(R.string.edit_beat_action, k + 1)) { onSelect(k); true }
                    }
                } else {
                    onClick(null) { onSeek(); true }
                    onLongClick(editLabel) { onSelect(0); true }
                }
            }
    ) {
        val width = with(density) { maxWidth.toPx() }
        val beat = (width - pad * 1.5f) / cells.size
        // Set and placed once per bar: the chart's size, smaller still only for a bar that can't hold its chords at it
        val set = remember(chords, cells, width, scale, density, chordColor, quiet) {
            fun measure(k: Int, s: Float): TextLayoutResult? {
                if (cells[k] == ChordChartLayout.HOLD) return null
                val size = (CHORD_SIZE.value * s).sp
                return chords[k]?.let { measurer.measure(ChordTypeset.annotated(it, size), TextStyle(color = chordColor, fontWeight = FontWeight.Bold)) }
                    ?: measurer.measure(noChord, TextStyle(color = quiet, fontSize = size * 0.7f))
            }
            var texts = cells.indices.map { measure(it, scale) }
            val widths = texts.map { it?.size?.width?.toFloat() }
            val own = BarFit.scale(widths, width, pad, gap, BAR_MIN_SCALE / scale)
            if (own < 1f) texts = cells.indices.map { measure(it, scale * own) }
            texts to BarFit.place(texts.map { it?.size?.width?.toFloat() }, beat, pad, gap, limit = width - pad * 0.5f)
        }
        val (texts, xs) = set
        Box(
            Modifier
                .fillMaxSize()
                .drawWithCache {
                    val chordHeight = BAR_HEIGHT.toPx()
                    val dotRadius = 1.4.dp.toPx()
                    // One baseline for every chord of the chart, whatever its size
                    val baseline = chordHeight * CHORD_BASELINE
                    val placed = texts.indices.mapNotNull { k -> texts[k]?.let { it to Offset(xs[k], baseline - it.firstBaseline) } }
                    val taken = placed.map { (text, at) -> at.x - gap to at.x + text.size.width + gap }
                    val dots = cells.indices.filter { cells[it] == ChordChartLayout.HOLD }
                        .map { pad + it * beat + beat / 2f }
                        .filter { cx -> taken.none { (from, to) -> cx + dotRadius > from && cx - dotRadius < to } }
                        .map { Offset(it, baseline - CHORD_SIZE.toPx() * scale * 0.3f) }
                    val corner = CornerRadius(8.dp.toPx())
                    val lineTop = chordHeight * 0.22f
                    // Editing: each beat a faint place to tap
                    val slots = if (!editing) emptyList() else cells.indices.map { k -> Offset(pad + k * beat, chordHeight - 6.dp.toPx()) }
                    onDrawBehind {
                        if (glow > 0f) drawRoundRect(highlight.copy(alpha = 0.16f * glow), size = Size(size.width, chordHeight), cornerRadius = corner)
                        if (selectedBeat != null) drawRoundRect(highlight.copy(alpha = 0.08f), size = Size(size.width, chordHeight), cornerRadius = corner,
                            style = Stroke(width = 1.dp.toPx()))
                        drawLine(if (isCurrent) highlight else line, Offset(0f, lineTop), Offset(0f, chordHeight - lineTop), strokeWidth = 1.dp.toPx())
                        if (closes) drawLine(line, Offset(size.width - 0.5f, lineTop), Offset(size.width - 0.5f, chordHeight - lineTop), strokeWidth = 1.dp.toPx())
                        for (slot in slots) drawLine(highlight.copy(alpha = 0.15f), slot, slot.copy(x = slot.x + beat - 4.dp.toPx()), strokeWidth = 1.dp.toPx())
                        for (dot in dots) drawCircle(quiet.copy(alpha = 0.32f), dotRadius, dot)
                        clipRect(right = size.width - 1f) { for ((text, at) in placed) drawText(text, topLeft = at) }
                    }
                }
        )
        if (selectedBeat != null) {
            // From where its chord stands (or its beat) to the bar's end, never over the chord before it; too narrow,
            // it reaches over the next bar unless the row ends here
            val before = (0 until selectedBeat).lastOrNull { texts[it] != null }
            val after = before?.let { xs[it] + texts[it]!!.size.width + gap } ?: 0f
            val startPx = if (!xs[selectedBeat].isNaN()) xs[selectedBeat] else maxOf(pad + selectedBeat * beat, after)
            val left = with(density) { (startPx - FIELD_INSET.toPx()).coerceAtLeast(after - FIELD_INSET.toPx()).coerceAtLeast(0f).toDp() }
            val need = FIELD_MIN_WIDTH
            val width = if (closes) maxWidth - left else max(maxWidth - left, need)
            field(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(top = 4.dp)
                    .offset(x = left)
                    .wrapContentWidth(Alignment.Start, unbounded = true)
                    .width(width)
                    .height(BAR_HEIGHT - 8.dp)
            )
        }
    }
}

private val CHORD_SIZE = 18.sp

/** Chords and section names: the theme's accent, deepened toward the ink enough to read as text on the stage. */
private fun AppTheme.chordInk(): Color = lerp(primaryColor, Ink, if (isLightAccent) 0.55f else 0.2f)
private val LYRIC_SIZE = 16.sp
/** From this width a line's words stand before its bars, as a songbook writes them; narrower, under its chords. */
private val WORDS_BESIDE_WIDTH = 600.dp
/** The bars' share of a line beside the words. */
private const val WORDS_BARS_SHARE = 0.56f
/** A little smaller while typed, so a long chord fits its field in a narrow bar. */
private val FIELD_CHORD_SIZE = 18.sp
/** Below this much room for the chart (the keyboard's part taken off), the edit bar is one row. */
private val COMPACT_HEIGHT = 360.dp
/** What the chart leaves free above it for the edit bar before it is measured. */
private val EDIT_BAR_ROOM = 48.dp
/** The least a whole chart's chords are set at ([BarFit.chart]); below [COMFORTABLE_SCALE] it first takes fewer bars a row. */
private const val MIN_SCALE = 0.6f
private const val COMFORTABLE_SCALE = 0.8f
/** The least one crowded bar's chords are set at, of [CHORD_SIZE]. */
private const val BAR_MIN_SCALE = 0.45f
/** Where every chord's baseline stands, as a share of [BAR_HEIGHT]. */
private const val CHORD_BASELINE = 0.64f
/** Between two chords that stand close. */
private val CHORD_GAP = 3.dp
/** A chord field's edge stands this far before the chord it replaces. */
private val FIELD_INSET = 3.dp
private val BAR_HEIGHT = 36.dp
private val BAR_PAD = 6.dp
/** A chord field is at least this wide where it can be, so "F#m7/C#" fits while typed. */
private val FIELD_MIN_WIDTH = 72.dp
/** Left under each row of bars: where lyrics go when shown; a little air otherwise. */
private val LYRICS_ROOM = 2.dp
