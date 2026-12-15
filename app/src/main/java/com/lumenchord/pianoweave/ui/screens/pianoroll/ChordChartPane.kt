package com.lumenchord.pianoweave.ui.screens.pianoroll

import androidx.compose.foundation.BorderStroke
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
import com.lumenchord.pianoweave.sheet.SectionNames
import com.lumenchord.pianoweave.ui.components.AccentButton
import com.lumenchord.pianoweave.ui.components.DialogHeader
import com.lumenchord.pianoweave.ui.components.DialogSurface
import com.lumenchord.pianoweave.ui.components.RibbonLoader
import com.lumenchord.pianoweave.ui.theme.Ink
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme
import com.lumenchord.pianoweave.ui.theme.PillShape
import com.lumenchord.pianoweave.ui.viewmodel.ChartStatus
import com.lumenchord.pianoweave.ui.viewmodel.SheetMusicState

/** A rename being typed: section [index], its [name] so far, and whether it goes to the whole group. */
private data class Rename(val index: Int, val name: String, val wholeGroup: Boolean)

/**
 * The song's chord chart, in place of the falling notes or the sheet music: key, tempo and meter at the top, then each
 * section's name and its bars, written as a chord sheet writes them (`| D . . F#m7 |`), four to a row on a phone and
 * eight on a wider screen. The bar playing is lit and kept in view while the song plays; a tap on a bar moves the song
 * there, a tap elsewhere plays or pauses. A section that repeats an earlier one shows its name only, its bars a tap
 * away. A song without a steady beat (no tempo map) has no bars to trust: its chords are shown by time instead.
 *
 * Chords are moved [transposeOffset] as the song is played, and written simple or full ([simple]); section names are
 * the user's ([names]) where given: a tap on a name renames it, the chart showing the new name as it is typed.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChordChartPane(
    state: SheetMusicState?,
    names: SectionNames,
    headMs: Long,
    isPlaying: Boolean,
    transposeOffset: Int,
    simple: Boolean,
    topPadding: Dp,
    onSimpleChange: (Boolean) -> Unit,
    onRename: (chart: ChordChart, index: Int, name: String, wholeGroup: Boolean) -> Unit,
    onExport: () -> Unit,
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
        val chart = ((state as? SheetMusicState.Ready)?.chart as? ChartStatus.Found)?.chart
        when {
            chart != null -> ChartContent(
                layout = remember(state, chart) { ChordChartLayout((state as SheetMusicState.Ready).score, chart) },
                names = names,
                headMs = headMs,
                isPlaying = isPlaying,
                semitones = transposeOffset,
                simple = simple,
                topPadding = topPadding,
                onSimpleChange = onSimpleChange,
                onRename = onRename,
                onExport = onExport,
                onSeek = onSeek
            )
            state is SheetMusicState.Failed -> Problem(state.message, if (state.canRetry) onRetry else null)
            state is SheetMusicState.Ready && state.chart is ChartStatus.Failed -> {
                val failed = state.chart as ChartStatus.Failed
                Problem(failed.message, if (failed.canRetry) onRetry else null)
            }
            state is SheetMusicState.Ready && state.chart == ChartStatus.None -> Problem(stringResource(R.string.chords_none), null)
            // Loading, or sheet music kept from before charts, being asked again for its chart
            else -> Column(modifier = Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                RibbonLoader(size = 120.dp)
                Text(stringResource(R.string.chords_loading), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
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
            if (onRetry != null) RollButton(onClick = onRetry, horizontalPadding = 18.dp) { Text(stringResource(R.string.chords_try_again)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChartContent(
    layout: ChordChartLayout,
    names: SectionNames,
    headMs: Long,
    isPlaying: Boolean,
    semitones: Int,
    simple: Boolean,
    topPadding: Dp,
    onSimpleChange: (Boolean) -> Unit,
    onRename: (ChordChart, Int, String, Boolean) -> Unit,
    onExport: () -> Unit,
    onSeek: (Long) -> Unit
) {
    val context = LocalContext.current
    val chart = layout.chart
    val theme = LocalAppTheme.current
    // The rename being typed shows in the chart at once; nothing is kept until it is saved
    var rename by remember { mutableStateOf<Rename?>(null) }
    val shownNames = rename?.let { names.renamed(chart, it.index, it.name, it.wholeGroup, Long.MAX_VALUE) } ?: names
    // Repeats shown in full, by section index
    val expanded = remember(chart) { mutableStateMapOf<Int, Boolean>() }
    val noChord = stringResource(R.string.chords_no_chord)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val perRow = if (maxWidth >= 720.dp) 8 else 4
        // The list's items: the top, then per block its heading and its rows of bars (a repeat folded: its heading)
        val items = remember(layout, perRow, expanded.toMap()) { chartItems(layout, perRow, expanded) }
        val listState = rememberLazyListState()
        val currentBar = if (chart.metered) layout.barAt(headMs) else -1
        val currentChange = if (chart.metered) -1 else layout.timelineAt(headMs)
        FollowPlayback(listState, items, currentBar, isPlaying)

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = topPadding, bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(items.size) { i ->
                when (val item = items[i]) {
                    ChartItem.Top -> ChartTop(layout, semitones, simple, onSimpleChange, onExport)
                    is ChartItem.Heading -> SectionHeading(
                        layout = layout,
                        index = item.section,
                        name = ChartText.sectionName(context, chart, item.section, shownNames),
                        repeatOf = chart.sections[item.section].repeatOf?.let { ChartText.sectionName(context, chart, it, shownNames) },
                        isExpanded = expanded[item.section] == true,
                        isCurrent = currentBar in chart.sections[item.section].start until chart.sections[item.section].end,
                        semitones = semitones,
                        onToggle = { expanded[item.section] = expanded[item.section] != true },
                        onRename = { rename = Rename(item.section, ChartText.sectionName(context, chart, item.section, names), false) }
                    )
                    is ChartItem.Bars -> Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                        for (b in item.bars) {
                            val bar = layout.bars[b]
                            BarCell(
                                texts = bar.cells.map { layout.cellText(it, bar.index, simple, semitones, noChord) },
                                isCurrent = b == currentBar,
                                description = stringResource(R.string.chords_bar_description, bar.number,
                                    layout.barText(bar, simple, semitones, noChord)),
                                onClick = { onSeek(bar.startMs) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        // A short last row keeps the bars' width
                        repeat(perRow - item.bars.size) { Spacer(Modifier.weight(1f)) }
                    }
                    ChartItem.Timeline -> FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        layout.timeline.forEachIndexed { t, change ->
                            val symbol = ChordSymbols.symbol(chart.chords[change.chord!!], simple, semitones, chart.key.fifths)
                            val time = ChordChartLayout.clock(change.ms)
                            val current = t == currentChange
                            Column(
                                modifier = Modifier
                                    .border(1.dp, if (current) theme.primaryColor else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                                    .background(if (current) theme.primaryColor.copy(alpha = 0.18f) else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(10.dp))
                                    .clickable { onSeek(change.ms) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .semantics { contentDescription = context.getString(R.string.chords_change_description, symbol, time) },
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(time, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(symbol, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                            }
                        }
                    }
                }
            }
        }
    }

    rename?.let { editing ->
        RenameSectionDialog(
            chart = chart,
            editing = editing,
            suggested = ChartText.suggestedName(context, chart.sections[editing.index]),
            hasOwnName = names.nameOf(chart, editing.index) != null,
            onChange = { rename = it },
            onSave = {
                onRename(chart, editing.index, editing.name, editing.wholeGroup)
                rename = null
            },
            onUseSuggested = {
                onRename(chart, editing.index, "", editing.wholeGroup)
                rename = null
            },
            onDismiss = { rename = null }
        )
    }
}

/** What the chart's list shows, one row each. */
private sealed interface ChartItem {
    data object Top : ChartItem
    data class Heading(val section: Int) : ChartItem
    data class Bars(val bars: List<Int>) : ChartItem
    data object Timeline : ChartItem
}

private fun chartItems(layout: ChordChartLayout, perRow: Int, expanded: Map<Int, Boolean>): List<ChartItem> {
    val items = mutableListOf<ChartItem>(ChartItem.Top)
    if (!layout.chart.metered) {
        items += ChartItem.Timeline
        return items
    }
    for (block in layout.blocks) {
        val section = block.section
        if (section != null) {
            items += ChartItem.Heading(section)
            if (layout.chart.sections[section].repeatOf != null && expanded[section] != true) continue
        }
        block.bars.chunked(perRow).forEach { items += ChartItem.Bars(it) }
    }
    return items
}

/**
 * Keeps the bar playing in view while the song plays: once it leaves the lower part of the screen (or above it), its
 * row is brought to a quarter of the way down. Scrolling by hand is left alone until the bar moves on.
 */
@Composable
private fun FollowPlayback(listState: LazyListState, items: List<ChartItem>, currentBar: Int, isPlaying: Boolean) {
    val density = LocalDensity.current
    // The row of the bar, or of the heading of the folded repeat holding it
    val target = remember(items, currentBar) {
        if (currentBar < 0) -1 else items.indexOfFirst { it is ChartItem.Bars && currentBar in it.bars }
    }
    var placed by remember(items) { mutableStateOf(false) }
    LaunchedEffect(target) {
        if (target < 0) return@LaunchedEffect
        val info = listState.layoutInfo
        val viewport = info.viewportEndOffset - info.viewportStartOffset
        val row = info.visibleItemsInfo.firstOrNull { it.index == target }
        val inView = row != null && row.offset >= info.viewportStartOffset && row.offset + row.size <= info.viewportStartOffset + viewport * 3 / 4
        if (inView) {
            placed = true
            return@LaunchedEffect
        }
        val offset = -(viewport / 4)
        // Opened: simply there; playing: moved along
        if (!placed) listState.scrollToItem(target, offset) else if (isPlaying) listState.animateScrollToItem(target, offset)
        placed = true
    }
}

@Composable
private fun ChartTop(
    layout: ChordChartLayout,
    semitones: Int,
    simple: Boolean,
    onSimpleChange: (Boolean) -> Unit,
    onExport: () -> Unit
) {
    val context = LocalContext.current
    val chart = layout.chart
    val theme = LocalAppTheme.current
    Column(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val facts = buildList {
            add(context.getString(R.string.header_key, ChartText.songKey(context, chart, semitones)))
            ChartText.tempo(context, chart.tempo)?.let { add(it) }
            chart.meter?.let { (beats, type) -> add(context.getString(R.string.header_meter, beats, type)) }
            if (semitones != 0) add(context.getString(R.string.header_transposed, ChartText.signed(semitones)))
        }
        Text(facts.joinToString(stringResource(R.string.header_separator)), color = Ink, style = MaterialTheme.typography.titleSmall)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = simple,
                onClick = { onSimpleChange(!simple) },
                label = { Text(stringResource(R.string.chords_simple)) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = theme.primaryColor.copy(alpha = 0.25f))
            )
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onExport) {
                Icon(Icons.Default.PictureAsPdf, contentDescription = stringResource(R.string.chords_export), tint = theme.primaryColor)
            }
        }
        when {
            !chart.metered -> Text(stringResource(R.string.chords_by_time), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            chart.sections.isNotEmpty() -> Text(stringResource(R.string.chords_rename_tip), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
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
    onToggle: () -> Unit,
    onRename: () -> Unit
) {
    val context = LocalContext.current
    val theme = LocalAppTheme.current
    val section = layout.chart.sections[index]
    Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.clip(PillShape).clickable(onClick = onRename).padding(vertical = 2.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    name,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = if (isCurrent) theme.primaryColor else Ink
                )
                Icon(Icons.Default.Edit, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f), modifier = Modifier.padding(start = 6.dp).height(14.dp))
            }
            section.key?.let {
                Text(
                    context.getString(R.string.section_key, ChartText.keyName(context, ChordSymbols.key(it, semitones))),
                    style = MaterialTheme.typography.labelMedium,
                    color = theme.primaryColor
                )
            }
        }
        if (repeatOf != null) Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.section_repeat_of, repeatOf), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = onToggle) {
                Text(stringResource(if (isExpanded) R.string.section_hide_bars else R.string.section_show_bars), color = theme.primaryColor)
            }
        }
    }
}

/** One bar: a bar line, then its beats spread evenly, each a chord or a dot; long chords shrink to fit. */
@Composable
private fun BarCell(texts: List<String>, isCurrent: Boolean, description: String, onClick: () -> Unit, modifier: Modifier) {
    val theme = LocalAppTheme.current
    val line = MaterialTheme.colorScheme.outlineVariant
    Row(
        modifier = modifier
            .fillMaxHeight()
            .background(if (isCurrent) theme.primaryColor.copy(alpha = 0.2f) else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(1.dp).fillMaxHeight().padding(vertical = 6.dp).background(line))
        for (text in texts) {
            val isDot = text == ChordChartLayout.DOT
            BasicText(
                text = text,
                modifier = Modifier.weight(if (isDot) 0.7f else 1f + text.length * 0.12f).padding(horizontal = 1.dp),
                style = TextStyle(
                    color = if (isDot) MaterialTheme.colorScheme.onSurfaceVariant else Ink,
                    fontWeight = if (isDot) FontWeight.Normal else FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                ),
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 17.sp, stepSize = 1.sp)
            )
        }
    }
}

/**
 * Renames a section: the chart behind shows the name as it is typed ([onChange]); Save keeps it, "Use the suggested
 * name" gives the guess back. With a group of several sections, the name can go to all of them (numbered in order).
 */
@Composable
private fun RenameSectionDialog(
    chart: ChordChart,
    editing: Rename,
    suggested: String,
    hasOwnName: Boolean,
    onChange: (Rename) -> Unit,
    onSave: () -> Unit,
    onUseSuggested: () -> Unit,
    onDismiss: () -> Unit
) {
    val theme = LocalAppTheme.current
    val groupSize = chart.sections.count { it.group == chart.sections[editing.index].group }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        // Hardly dimmed, and at the bottom: the chart above is the live preview
        (androidx.compose.ui.platform.LocalView.current.parent as? DialogWindowProvider)?.window?.setDimAmount(0.15f)
        Box(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 16.dp), contentAlignment = Alignment.BottomCenter) {
            DialogSurface(
                light = theme.primaryColor,
                modifier = Modifier.fillMaxWidth(0.98f).wrapContentHeight(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiaryContainer)
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    DialogHeader(title = stringResource(R.string.rename_title), icon = Icons.Default.Edit, onClose = onDismiss, titleColor = theme.primaryColor)
                    OutlinedTextField(
                        value = editing.name,
                        onValueChange = { onChange(editing.copy(name = it.take(SectionNames.MAX_NAME).replace("\n", ""))) },
                        label = { Text(stringResource(R.string.rename_label)) },
                        supportingText = { Text(stringResource(R.string.rename_suggested, suggested)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (groupSize > 1) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { onChange(editing.copy(wholeGroup = !editing.wholeGroup)) }) {
                        Checkbox(
                            checked = editing.wholeGroup,
                            onCheckedChange = { onChange(editing.copy(wholeGroup = it)) },
                            colors = CheckboxDefaults.colors(checkedColor = theme.primaryColor)
                        )
                        Text(stringResource(R.string.rename_whole_group, groupSize), style = MaterialTheme.typography.bodyMedium)
                    }
                    if (hasOwnName) TextButton(onClick = onUseSuggested) { Text(stringResource(R.string.rename_use_suggested), color = theme.primaryColor) }
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).heightIn(min = 46.dp), shape = PillShape) {
                            Text(stringResource(R.string.rename_cancel), fontWeight = FontWeight.Bold)
                        }
                        AccentButton(
                            onClick = onSave,
                            enabled = editing.name.isNotBlank(),
                            modifier = Modifier.weight(1f).heightIn(min = 46.dp),
                            shape = PillShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = theme.primaryColor,
                                contentColor = if (theme.isLightAccent) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onPrimary
                            )
                        ) { Text(stringResource(R.string.rename_save), fontWeight = FontWeight.Black) }
                    }
                }
            }
        }
    }
}
