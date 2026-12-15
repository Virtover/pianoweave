package com.lumenchord.pianoweave.ui.screens.pianoroll

import androidx.compose.foundation.BorderStroke
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material3.SuggestionChip
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import com.lumenchord.pianoweave.sheet.ChartSection
import com.lumenchord.pianoweave.sheet.SectionLayout
import com.lumenchord.pianoweave.sheet.SheetScore
import com.lumenchord.pianoweave.ui.viewmodel.ChartEditState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import com.lumenchord.pianoweave.sheet.ChordTypeset
import com.lumenchord.pianoweave.ui.theme.DisplayFontFamily
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.sheet.ChartText
import com.lumenchord.pianoweave.sheet.ChordChart
import com.lumenchord.pianoweave.sheet.ChordChartLayout
import com.lumenchord.pianoweave.sheet.ChordSymbols
import com.lumenchord.pianoweave.ui.components.AccentButton
import com.lumenchord.pianoweave.ui.components.DialogHeader
import com.lumenchord.pianoweave.ui.components.DialogSurface
import com.lumenchord.pianoweave.ui.components.RibbonLoader
import com.lumenchord.pianoweave.ui.theme.Ink
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme
import com.lumenchord.pianoweave.ui.theme.PillShape
import com.lumenchord.pianoweave.ui.viewmodel.ChartStatus
import com.lumenchord.pianoweave.ui.viewmodel.SheetMusicState

/** What the chord view can do, from its screen: kept together so the pane's parameters stay readable. */
internal class ChartActions(
    val onSimpleChange: (Boolean) -> Unit,
    /** Labels a section (blank: the guess back); with the last true, every section with its chords. */
    val onRename: (chart: ChordChart, unitTotal: Int, section: ChartSection, label: String, wholeGroup: Boolean) -> Unit,
    /** Back to the generated chart: its sections, its chords, or both. */
    val onReset: (sections: Boolean, chords: Boolean) -> Unit,
    val onUndo: () -> Unit,
    val onRedo: () -> Unit,
    val onExport: () -> Unit
)

/** A section name being typed, in place: the section starting at [start], the [text] so far, and whether it names its whole group. */
private data class Draft(val start: Int, val text: String, val wholeGroup: Boolean)

/**
 * The song's chord chart, in place of the falling notes or the sheet music: key, tempo and meter at the top, then each
 * section's name and its bars, written as a chord sheet writes them, four to a row on a phone and eight on a wider
 * screen, with a line's room under each row (for lyrics, to come). The bar playing is lit and kept in view while the
 * song plays; a tap on a bar moves the song there, a tap elsewhere plays or pauses. A section that repeats an earlier
 * one shows its name only, its bars a tap away; one played several times in a row shows one pass, "×2". A song without
 * a steady beat (no tempo map) has no bars to trust: its chords are shown in lines, each with its time.
 *
 * Chords are moved [transposeOffset] as the song is played and written simple or full ([simple]). The chart shows the
 * user's own sections and chord edits ([editState]). Editing happens in place: "Edit" turns the section names into
 * fields (the chart showing a new name as it is typed, suggestions under it), with undo, redo and resets in the top
 * bar (Ctrl+Z, Ctrl+Shift+Z or Ctrl+Y on a keyboard); no dialog.
 */
@Composable
internal fun ChordChartPane(
    state: SheetMusicState?,
    editState: ChartEditState,
    headMs: () -> Long,
    transposeOffset: Int,
    simple: Boolean,
    foldRepeats: Boolean,
    topPadding: Dp,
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
            .pointerInput(Unit) { detectTapGestures(onTap = { onTap() }, onDoubleTap = { onDoubleTap() }) }
    ) {
        val ready = state as? SheetMusicState.Ready
        val chart = (ready?.chart as? ChartStatus.Found)?.chart
        when {
            ready != null && chart != null -> ChartContent(
                score = ready.score,
                chart = chart,
                editState = editState,
                headMs = headMs,
                semitones = transposeOffset,
                simple = simple,
                foldRepeats = foldRepeats,
                topPadding = topPadding,
                actions = actions,
                onSeek = onSeek
            )
            state is SheetMusicState.Failed -> Problem(state.message, if (state.canRetry) onRetry else null)
            ready != null && ready.chart is ChartStatus.Failed -> {
                val failed = ready.chart as ChartStatus.Failed
                Problem(failed.message, if (failed.canRetry) onRetry else null)
            }
            ready != null && ready.chart == ChartStatus.None -> Problem(stringResource(R.string.chords_none), null)
            // Loading, or sheet music kept from before charts, being asked again for its chart
            else -> Column(modifier = Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                RibbonLoader(size = 120.dp)
                Text(stringResource(R.string.chords_loading), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ChartContent(
    score: SheetScore,
    chart: ChordChart,
    editState: ChartEditState,
    headMs: () -> Long,
    semitones: Int,
    simple: Boolean,
    foldRepeats: Boolean,
    topPadding: Dp,
    actions: ChartActions,
    onSeek: (Long) -> Unit
) {
    val context = LocalContext.current
    val edits = editState.edits
    val (layout, fitted) = remember(score, chart, edits) { ChordChartLayout.shown(score, chart, edits.layout, edits.chords) }
    val serverUnits = if (chart.unitIsBars) score.measures.size else chart.changes.size
    var editing by rememberSaveable { mutableStateOf(false) }
    var draft by remember { mutableStateOf<Draft?>(null) }
    // Repeats opened or folded by hand, by section index; the rest as the setting says (shown by default)
    val toggled = remember(layout, foldRepeats) { mutableStateMapOf<Int, Boolean>() }
    fun isOpen(section: Int) = toggled[section] ?: !foldRepeats
    // Read from the song's time without recomposing at every frame: only when the bar or chord changes
    val currentBar by remember(layout) { derivedStateOf { if (chart.metered) layout.barAt(headMs()) else -1 } }
    val currentChange by remember(layout) { derivedStateOf { if (chart.metered) -1 else layout.changeAt(headMs()) } }
    val numbered = { name: String, n: Int -> context.getString(R.string.section_numbered, name, n) }

    // A section's name as shown: the one being typed (for its group too, when it names the group), else its own
    fun nameOf(index: Int): String {
        val section = layout.sections[index]
        val typing = draft ?: return ChartText.sectionName(context, section)
        val target = layout.sections.firstOrNull { it.start == typing.start } ?: return ChartText.sectionName(context, section)
        val text = SectionLayout.clean(typing.text)
        if (text.isEmpty()) return ChartText.sectionName(context, section)
        return when {
            section.start == typing.start && !typing.wholeGroup -> text
            typing.wholeGroup && section.group == target.group -> {
                val members = layout.sections.filter { it.group == target.group }
                if (members.size > 1) numbered(text, members.indexOf(section) + 1) else text
            }
            else -> ChartText.sectionName(context, section)
        }
    }

    val focus = remember { FocusRequester() }
    LaunchedEffect(editing) { if (editing) runCatching { focus.requestFocus() } }
    BackHandler(enabled = editing && draft == null) { editing = false }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            // Undo and redo from a keyboard, as anywhere else
            .onPreviewKeyEvent { event ->
                if (!editing || event.type != KeyEventType.KeyDown || !event.isCtrlPressed) return@onPreviewKeyEvent false
                when {
                    event.key == Key.Z && event.isShiftPressed || event.key == Key.Y -> { actions.onRedo(); true }
                    event.key == Key.Z -> { actions.onUndo(); true }
                    else -> false
                }
            }
            .focusRequester(focus)
            .focusable()
    ) {
        val perRow = if (maxWidth >= 720.dp) 8 else 4
        val items = remember(layout, perRow, foldRepeats, toggled.toMap()) { chartItems(layout, perRow) { isOpen(it) } }
        val listState = rememberLazyListState()
        val target = remember(items, currentBar, currentChange) {
            when {
                currentBar >= 0 -> {
                    val shown = items.indexOfFirst { it is ChartItem.Bars && it.shows(layout, currentBar) }
                    shown
                }
                currentChange >= 0 -> items.indexOfFirst { it is ChartItem.Line && currentChange in it.changes }
                else -> -1
            }
        }
        FollowPlayback(listState, target, topPadding)

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = topPadding, bottom = 96.dp)
        ) {
            items(items.size, key = { items[it].key }) { i ->
                when (val item = items[i]) {
                    ChartItem.Top -> ChartTop(
                        layout = layout,
                        semitones = semitones,
                        simple = simple,
                        editing = editing,
                        fitted = fitted,
                        editState = editState,
                        actions = actions,
                        onEditingChange = {
                            editing = it
                            if (!it) draft = null
                        }
                    )
                    is ChartItem.Heading -> {
                        val section = layout.sections[item.section]
                        val typing = draft?.takeIf { it.start == section.start }
                        SectionHeading(
                            layout = layout,
                            index = item.section,
                            name = nameOf(item.section),
                            repeatOf = section.repeatOf?.let { nameOf(it) },
                            isExpanded = isOpen(item.section),
                            isCurrent = if (chart.metered) currentBar in section.start until section.end
                                else currentChange in section.start until section.end,
                            semitones = semitones,
                            editing = editing,
                            onToggle = { toggled[item.section] = !isOpen(item.section) },
                            onEdit = { draft = Draft(section.start, ChartText.sectionName(context, section), false) }
                        )
                        if (typing != null) InlineRename(
                            draft = typing,
                            section = section,
                            groupSize = layout.sections.count { it.group == section.group },
                            onChange = { draft = it },
                            onDone = {
                                val text = SectionLayout.clean(typing.text)
                                if (text != ChartText.sectionName(context, section) || typing.wholeGroup) {
                                    actions.onRename(chart, serverUnits, section, text, typing.wholeGroup)
                                }
                                draft = null
                            },
                            onUseSuggested = {
                                actions.onRename(chart, serverUnits, section, "", typing.wholeGroup)
                                draft = null
                            },
                            onCancel = { draft = null }
                        )
                    }
                    is ChartItem.Bars -> BarRow(
                        layout = layout,
                        bars = item.bars,
                        perRow = perRow,
                        // A folded repeat lights the same bar of the pass shown
                        litBar = if (item.folded) layout.shownBar(currentBar, folded = true) else currentBar,
                        simple = simple,
                        semitones = semitones,
                        onSeek = onSeek
                    )
                    is ChartItem.Line -> LineRow(layout, item.changes, currentChange, simple, semitones, onSeek)
                }
            }
        }
    }
}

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
    data class Line(val changes: List<Int>) : ChartItem { override val key get() = "l${changes.first()}" }
}

private fun chartItems(layout: ChordChartLayout, perRow: Int, isOpen: (Int) -> Boolean): List<ChartItem> {
    val items = mutableListOf<ChartItem>(ChartItem.Top)
    if (!layout.chart.metered) {
        for (block in layout.lineBlocks) {
            block.section?.let { items += ChartItem.Heading(it) }
            block.lines.forEach { items += ChartItem.Line(it) }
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
 * scrolling the chart is never fought; the next row brings the chart back. Opened, it is simply there.
 */
@Composable
private fun FollowPlayback(listState: LazyListState, target: Int, topPadding: Dp) {
    val density = LocalDensity.current
    var placed by remember { mutableStateOf(false) }
    LaunchedEffect(target) {
        if (target < 0 || listState.isScrollInProgress) return@LaunchedEffect
        val info = listState.layoutInfo
        val height = info.viewportSize.height
        val top = with(density) { topPadding.toPx() }.toInt()
        val rest = top + (height - top) / 4
        val row = info.visibleItemsInfo.firstOrNull { it.index == target }
        if (row != null) {
            if (row.offset >= top && row.offset + row.size <= height * 2 / 3) {
                placed = true
                return@LaunchedEffect
            }
            if (placed) listState.animateScrollBy((row.offset - rest).toFloat(), tween(durationMillis = 520, easing = FastOutSlowInEasing))
            else listState.scrollBy((row.offset - rest).toFloat())
        } else if (placed) {
            listState.animateScrollToItem(target, -(rest - top))
        } else {
            listState.scrollToItem(target, -(rest - top))
        }
        placed = true
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChartTop(
    layout: ChordChartLayout,
    semitones: Int,
    simple: Boolean,
    editing: Boolean,
    fitted: Boolean,
    editState: ChartEditState,
    actions: ChartActions,
    onEditingChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val chart = layout.chart
    val theme = LocalAppTheme.current
    var resetting by remember { mutableStateOf(false) }
    // After a reset, until the next edit or the end of editing: the way back, in place of a confirmation asked before
    var resetDone by remember { mutableStateOf(false) }
    LaunchedEffect(editing) { if (!editing) resetDone = false }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            ChartText.songKey(context, chart, semitones),
            color = Ink,
            fontFamily = DisplayFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 20.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        val facts = buildList {
            ChartText.tempo(context, chart.tempo)?.let { add(it) }
            chart.meter?.let { (beats, type) -> add(context.getString(R.string.header_meter, beats, type)) }
            if (semitones != 0) add(context.getString(R.string.header_transposed, ChartText.signed(semitones)))
        }
        if (facts.isNotEmpty()) Text(
            facts.joinToString(stringResource(R.string.header_separator)),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (!editing) {
                FilterChip(
                    selected = simple,
                    onClick = { actions.onSimpleChange(!simple) },
                    label = { Text(stringResource(R.string.chords_simple)) },
                    leadingIcon = if (simple) { { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) } } else null,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = theme.primaryColor.copy(alpha = 0.22f),
                        selectedLabelColor = Ink,
                        selectedLeadingIconColor = theme.primaryColor
                    )
                )
                Spacer(Modifier.weight(1f))
                if (chart.sections.isNotEmpty() || layout.sections.isNotEmpty()) IconButton(onClick = { onEditingChange(true) }) {
                    Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.edit_sections), tint = theme.primaryColor)
                }
                IconButton(onClick = actions.onExport) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = stringResource(R.string.chords_export), tint = theme.primaryColor)
                }
            } else {
                IconButton(onClick = actions.onUndo, enabled = editState.canUndo) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = stringResource(R.string.edit_undo), tint = if (editState.canUndo) theme.primaryColor else MaterialTheme.colorScheme.outline)
                }
                IconButton(onClick = actions.onRedo, enabled = editState.canRedo) {
                    Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = stringResource(R.string.edit_redo), tint = if (editState.canRedo) theme.primaryColor else MaterialTheme.colorScheme.outline)
                }
                TextButton(onClick = { resetting = !resetting }) { Text(stringResource(R.string.edit_reset), color = theme.primaryColor) }
                Spacer(Modifier.weight(1f))
                AccentButton(
                    onClick = { onEditingChange(false) },
                    shape = PillShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = theme.primaryColor,
                        contentColor = if (theme.isLightAccent) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onPrimary
                    )
                ) { Text(stringResource(R.string.edit_sections_done), fontWeight = FontWeight.Bold) }
            }
        }
        // Resets: what to reset, in place; done at once, with the way back offered after
        if (editing && resetting) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                Triple(R.string.reset_sections, true, false),
                Triple(R.string.reset_chords, false, true),
                Triple(R.string.reset_everything, true, true)
            ).forEach { (label, sections, chords) ->
                SuggestionChip(onClick = {
                    actions.onReset(sections, chords)
                    resetting = false
                    resetDone = true
                }, label = { Text(stringResource(label)) })
            }
        }
        if (resetDone) Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
                .background(theme.primaryColor.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
                .padding(start = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(R.string.reset_done), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = Ink)
            TextButton(onClick = {
                actions.onUndo()
                resetDone = false
            }) { Text(stringResource(R.string.edit_undo), color = theme.primaryColor, fontWeight = FontWeight.Bold) }
        }
        val note = when {
            !chart.metered -> R.string.chords_by_time
            fitted -> R.string.sections_from_earlier_chart
            editing -> R.string.edit_sections_tip
            else -> null
        }
        note?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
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
    onToggle: () -> Unit,
    onEdit: () -> Unit
) {
    val context = LocalContext.current
    val theme = LocalAppTheme.current
    val section = layout.sections[index]
    val timesWords = if (section.times > 1) stringResource(R.string.section_times_description, section.times) else null
    Column(Modifier.fillMaxWidth().padding(top = 14.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(10.dp))
                .then(if (editing) Modifier.clickable(onClick = onEdit, onClickLabel = stringResource(R.string.rename_label)) else Modifier)
                .semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically
        ) {
            // A calm mark in the accent before the section playing
            Box(
                Modifier
                    .padding(end = 10.dp)
                    .size(width = 3.dp, height = 20.dp)
                    .background(if (isCurrent) theme.primaryColor else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(2.dp))
            )
            Text(
                name,
                modifier = Modifier.weight(1f, fill = false),
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = if (isCurrent) theme.primaryColor else Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (section.times > 1) Text(
                stringResource(R.string.section_times_mark, section.times),
                modifier = Modifier
                    .padding(start = 8.dp)
                    .semantics { contentDescription = timesWords.orEmpty() },
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = theme.primaryColor
            )
            if (editing) Icon(
                Icons.Outlined.Edit,
                contentDescription = null,
                tint = theme.primaryColor.copy(alpha = 0.8f),
                modifier = Modifier.padding(start = 8.dp).size(16.dp)
            )
            Spacer(Modifier.weight(0.01f))
            section.key?.let {
                Text(
                    context.getString(R.string.section_key, ChartText.keyName(context, ChordSymbols.key(it, semitones))),
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .border(1.dp, theme.primaryColor.copy(alpha = 0.5f), PillShape)
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = theme.primaryColor,
                    maxLines = 1
                )
            }
        }
        if (repeatOf != null) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 13.dp)) {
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
            TextButton(onClick = onToggle, modifier = Modifier.padding(start = 3.dp)) {
                Text(stringResource(if (isExpanded) R.string.section_hide_bars else R.string.section_show_bars), color = theme.primaryColor)
            }
        }
    }
}

/**
 * A section's name typed in place, under its heading (which shows it as typed, as does the rest of the chart): the
 * field, then the usual names to pick, the choice to name every section with these chords, and the way back to the
 * guess. Done (or the keyboard's done) keeps it; Back or Cancel leaves it as it was.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InlineRename(
    draft: Draft,
    section: ChartSection,
    groupSize: Int,
    onChange: (Draft) -> Unit,
    onDone: () -> Unit,
    onUseSuggested: () -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    val theme = LocalAppTheme.current
    val focus = remember { FocusRequester() }
    var field by remember(draft.start) { mutableStateOf(TextFieldValue(draft.text, TextRange(0, draft.text.length))) }
    LaunchedEffect(draft.start) { runCatching { focus.requestFocus() } }
    BackHandler(onBack = onCancel)
    Column(Modifier.fillMaxWidth().padding(start = 13.dp, top = 2.dp, bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BasicTextField(
            value = field,
            onValueChange = {
                val text = it.text.replace("\n", "").take(SectionLayout.MAX_LABEL)
                field = it.copy(text = text)
                onChange(draft.copy(text = text))
            },
            singleLine = true,
            textStyle = TextStyle(fontFamily = DisplayFontFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Ink),
            cursorBrush = SolidColor(theme.primaryColor),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, capitalization = KeyboardCapitalization.Words),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focus)
                .semantics { contentDescription = context.getString(R.string.rename_label) }
                .drawBehind {
                    val y = size.height + 4.dp.toPx()
                    drawLine(theme.primaryColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 2.dp.toPx())
                }
                .padding(vertical = 6.dp)
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChartText.suggestions(context).forEach { name ->
                SuggestionChip(onClick = {
                    field = TextFieldValue(name, TextRange(name.length))
                    onChange(draft.copy(text = name))
                }, label = { Text(name) })
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.Center) {
            if (groupSize > 1) FilterChip(
                selected = draft.wholeGroup,
                onClick = { onChange(draft.copy(wholeGroup = !draft.wholeGroup)) },
                label = { Text(stringResource(R.string.rename_whole_group, groupSize)) },
                leadingIcon = if (draft.wholeGroup) { { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) } } else null
            )
            if (section.label != null) SuggestionChip(
                onClick = onUseSuggested,
                label = { Text(stringResource(R.string.rename_use_suggested, ChartText.suggestedName(context, section)), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            )
            TextButton(onClick = onCancel) { Text(stringResource(R.string.rename_cancel), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            TextButton(onClick = onDone) { Text(stringResource(R.string.rename_done), color = theme.primaryColor, fontWeight = FontWeight.Bold) }
        }
    }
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
    litBar: Int,
    simple: Boolean,
    semitones: Int,
    onSeek: (Long) -> Unit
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
            Bar(
                cells = bar.cells,
                chords = chords,
                noChord = noChord,
                isCurrent = b == litBar,
                closes = i == bars.size - 1,
                description = description,
                onClick = { onSeek(bar.startMs) },
                modifier = Modifier.weight(1f)
            )
        }
        // A short last row keeps the grid
        repeat(perRow - bars.size) { Spacer(Modifier.weight(1f)) }
    }
}

/**
 * Not metered: a line of chords as a chord sheet writes it, up to four, each in an equal cell with its time above it
 * (there are no bars to place it by), and a line's room under it for lyrics. The chord sounding is lit; a tap moves
 * the song to a chord.
 */
@Composable
private fun LineRow(layout: ChordChartLayout, changes: List<Int>, current: Int, simple: Boolean, semitones: Int, onSeek: (Long) -> Unit) {
    val context = LocalContext.current
    val theme = LocalAppTheme.current
    val chart = layout.chart
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        for (index in changes) {
            val change = chart.changes[index]
            val parts = ChordSymbols.parts(chart.chords[change.chord!!], simple, semitones, chart.key.fifths)
            val time = ChordChartLayout.clock(change.ms)
            val isCurrent = index == current
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 6.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isCurrent) theme.primaryColor.copy(alpha = 0.16f) else Color.Transparent)
                    .clickable { onSeek(change.ms) }
                    .semantics(mergeDescendants = true) {
                        contentDescription = context.getString(R.string.chords_change_description, ChartText.spoken(context, parts), time)
                    }
                    .heightIn(min = BAR_HEIGHT)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Text(time, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(ChordTypeset.annotated(parts, CHORD_SIZE), fontWeight = FontWeight.SemiBold, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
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

@Composable
private fun Bar(
    cells: IntArray,
    chords: List<ChordSymbols.Parts?>,
    noChord: String,
    isCurrent: Boolean,
    closes: Boolean,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier
) {
    val theme = LocalAppTheme.current
    val measurer = rememberTextMeasurer(cacheSize = 16)
    val ink = Ink
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val line = MaterialTheme.colorScheme.outlineVariant
    val highlight = theme.primaryColor
    val glow by animateFloatAsState(if (isCurrent) 1f else 0f, tween(durationMillis = 260), label = "bar")
    Box(
        modifier = modifier
            .height(BAR_HEIGHT + LYRICS_ROOM)
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .drawWithCache {
                val chordHeight = BAR_HEIGHT.toPx()
                val pad = 6.dp.toPx()
                val beat = (size.width - pad * 1.5f) / cells.size
                val gap = 3.dp.toPx()
                val dotRadius = 1.6.dp.toPx()
                val texts = ArrayList<Pair<TextLayoutResult, Offset>>()
                val dots = ArrayList<Offset>()
                var textEnd = Float.NEGATIVE_INFINITY
                for (k in cells.indices) {
                    val x = pad + k * beat
                    if (cells[k] == ChordChartLayout.HOLD) {
                        val cx = x + beat / 2f
                        if (cx - dotRadius > textEnd + gap) dots += Offset(cx, chordHeight / 2f)
                        continue
                    }
                    var span = 1
                    while (k + span < cells.size && cells[k + span] == ChordChartLayout.HOLD) span++
                    // Room until the next chord (or the bar's end): shrink to fit, a little at a time
                    val room = span * beat - gap
                    var scale = 1f
                    var text: TextLayoutResult
                    while (true) {
                        val size = (CHORD_SIZE.value * scale).sp
                        text = chords[k]?.let { measurer.measure(ChordTypeset.annotated(it, size), TextStyle(color = ink, fontWeight = FontWeight.SemiBold)) }
                            ?: measurer.measure(noChord, TextStyle(color = quiet, fontSize = size * 0.7f))
                        if (text.size.width <= room || scale <= MIN_SCALE) break
                        scale -= 0.08f
                    }
                    texts += text to Offset(x, (chordHeight - text.size.height) / 2f)
                    textEnd = x + text.size.width
                }
                val corner = CornerRadius(8.dp.toPx())
                val lineTop = chordHeight * 0.22f
                onDrawBehind {
                    if (glow > 0f) drawRoundRect(highlight.copy(alpha = 0.16f * glow), size = Size(size.width, chordHeight), cornerRadius = corner)
                    drawLine(if (isCurrent) highlight else line, Offset(0f, lineTop), Offset(0f, chordHeight - lineTop), strokeWidth = 1.dp.toPx())
                    if (closes) drawLine(line, Offset(size.width - 0.5f, lineTop), Offset(size.width - 0.5f, chordHeight - lineTop), strokeWidth = 1.dp.toPx())
                    for (dot in dots) drawCircle(quiet.copy(alpha = 0.55f), dotRadius, dot)
                    clipRect(right = size.width - 1f) { for ((text, at) in texts) drawText(text, topLeft = at) }
                }
            }
    )
}

private val CHORD_SIZE = 20.sp
private const val MIN_SCALE = 0.6f
private val BAR_HEIGHT = 52.dp
/** Left under each row of bars: where lyrics go when shown; a little air otherwise. */
private val LYRICS_ROOM = 8.dp
