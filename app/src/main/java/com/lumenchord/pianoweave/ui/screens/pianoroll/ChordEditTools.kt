package com.lumenchord.pianoweave.ui.screens.pianoroll

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.Stable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CallMerge
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.sheet.ChartKey
import com.lumenchord.pianoweave.sheet.ChartSection
import com.lumenchord.pianoweave.sheet.ChartText
import com.lumenchord.pianoweave.sheet.ChordChart
import com.lumenchord.pianoweave.sheet.ChordChartLayout
import com.lumenchord.pianoweave.sheet.ChordEditing
import com.lumenchord.pianoweave.sheet.ChordTypeset
import com.lumenchord.pianoweave.sheet.SectionEdits
import com.lumenchord.pianoweave.sheet.SectionLayout
import com.lumenchord.pianoweave.sheet.SheetScore
import com.lumenchord.pianoweave.sheet.SongbookPainter
import com.lumenchord.pianoweave.sheet.SongbookSizes
import com.lumenchord.pianoweave.ui.components.AppDropdownMenu
import com.lumenchord.pianoweave.ui.components.wholeWords
import com.lumenchord.pianoweave.ui.theme.DisplayFontFamily
import com.lumenchord.pianoweave.ui.theme.Ink
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme
import com.lumenchord.pianoweave.ui.theme.PillShape
import com.lumenchord.pianoweave.ui.theme.litColor

// What stands around the chord chart's lines: its first line, the sections' names, and the editor's bar and panel.

/** What the chart has in the bars over it: its facts and, on pages, where it stands and how to turn them; and its editor. */
@Stable
internal class ChartBar {
    var facts by mutableStateOf<AnnotatedString?>(null)
    var page by mutableIntStateOf(0)
    var pages by mutableIntStateOf(1)
    var onTurn: (Int) -> Unit = {}
    var onEdit: () -> Unit = {}
}

/** The arrows that turn a chart's pages, about "2 / 5"; nothing with a single page. */
@Composable
internal fun Pager(bar: ChartBar) {
    if (bar.pages < 2) return
    val said = stringResource(R.string.chart_page_description, bar.page + 1, bar.pages)
    Row(verticalAlignment = Alignment.CenterVertically) {
        EditIcon(Icons.Default.KeyboardArrowUp, stringResource(R.string.chart_page_previous), enabled = bar.page > 0) { bar.onTurn(-1) }
        Text(
            stringResource(R.string.chart_page, bar.page + 1, bar.pages), color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = DisplayFontFamily, fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp, maxLines = 1, textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = 44.dp).semantics { contentDescription = said }
        )
        EditIcon(Icons.Default.KeyboardArrowDown, stringResource(R.string.chart_page_next), enabled = bar.page < bar.pages - 1) { bar.onTurn(1) }
    }
}

/** The chart's key, tempo and time (or that there are no bars), with quiet dots between. */
@Composable
internal fun chartFactsLine(score: SheetScore, chart: ChordChart, semitones: Int): AnnotatedString {
    val context = LocalContext.current
    val noBars = stringResource(R.string.header_no_bars)
    val facts = buildList {
        add(ChartText.songKey(context, chart, semitones))
        if (!chart.metered) add(noBars)
        else {
            ChartText.tempo(context, chart.tempo)?.let { add(it) }
            ChartText.meters(score, chart)?.let { add(it) }
        }
        if (semitones != 0) add(context.getString(R.string.header_transposed, ChartText.signed(semitones)))
    }
    val separator = stringResource(R.string.header_separator)
    val dot = songbookColors().dot
    return buildAnnotatedString {
        facts.forEachIndexed { i, fact ->
            if (i > 0) withStyle(SpanStyle(color = dot)) { append(separator) }
            // Each fact kept whole on a line
            append(fact.replace(' ', '\u00A0'))
        }
    }
}

/** The one quiet line over the chart, its [facts], and a small pencil. */
@Composable
internal fun ChartTop(facts: AnnotatedString, isTablet: Boolean, showEdit: Boolean, onEdit: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = if (showEdit) 44.dp else 32.dp)
            .padding(top = if (isTablet) 12.dp else 0.dp, bottom = if (isTablet) 10.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            facts,
            modifier = Modifier.weight(1f).semantics { heading() },
            fontFamily = DisplayFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = if (isTablet) 15.sp else 13.sp,
            lineHeight = if (isTablet) 20.sp else 18.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        // Its icon at the chart's edge, its 44 dp reaching a little past it
        if (showEdit) Box(Modifier.offset(x = 12.dp)) {
            EditIcon(Icons.Outlined.Edit, stringResource(R.string.edit_chart_description), onClick = onEdit)
        }
    }
}

/** A quiet icon button, 44 dp to touch, its name in a tooltip on a long press or hover, and for TalkBack. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditIcon(icon: ImageVector, label: String, enabled: Boolean = true, size: Dp = 44.dp, onClick: () -> Unit) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState()
    ) {
        IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(size).semantics { contentDescription = label }) {
            Icon(
                icon, contentDescription = null, modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.35f)
            )
        }
    }
}

/** The edit bar, in the toolbar's place and shape: Done, what was just done (else "Editing"), undo, redo, and the rare actions in a menu. */
@Composable
internal fun EditBar(
    canUndo: Boolean,
    canRedo: Boolean,
    status: String?,
    /** Takes back what [status] tells of, by a button of its own; null: no button. */
    onStatusUndo: (() -> Unit)?,
    onDone: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    modifier: Modifier = Modifier,
    /** On a wide screen the chart's facts stand here too; and its pages' arrows. */
    facts: AnnotatedString? = null,
    pager: (@Composable () -> Unit)? = null,
    menu: @Composable ColumnScope.(close: () -> Unit) -> Unit
) {
    val theme = LocalAppTheme.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 6.dp)
            .height(52.dp)
            .background(ColorSurface.copy(alpha = if (theme.isLight) 0.9f else 0.85f), PillShape)
            .border(1.dp, theme.litColor.copy(alpha = if (theme.isLight) 0.3f else 0.22f), PillShape)
            .clip(PillShape)
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            Modifier
                .height(44.dp)
                .clip(PillShape)
                .clickable(role = Role.Button, onClick = onDone)
                .padding(start = 10.dp, end = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Check, contentDescription = null, tint = theme.primaryColor, modifier = Modifier.size(20.dp))
            Text(stringResource(R.string.edit_sections_done), Modifier.widthIn(max = 96.dp), color = theme.primaryColor, fontFamily = DisplayFontFamily, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 15.sp))
        }
        BoxWithConstraints(Modifier.weight(1f).padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
            // Only a word for what the bar is: left out where it doesn't fit, rather than broken
            val title = stringResource(R.string.edit_title)
            val room = constraints.maxWidth
            val measurer = rememberTextMeasurer()
            val smallest = TextStyle(fontFamily = DisplayFontFamily, fontWeight = FontWeight.Medium, fontSize = 9.sp)
            val isTitleShown = remember(title, room, measurer) { measurer.measure(title, smallest, maxLines = 1).size.width <= room }
            BasicText(
                status?.let { AnnotatedString(it) } ?: buildAnnotatedString {
                    if (isTitleShown) append(title)
                    facts?.let { if (isTitleShown) append(stringResource(R.string.header_separator)); append(it) }
                },
                modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                    lineHeight = 1.2.em,
                    textAlign = if (facts != null) TextAlign.Start else TextAlign.Center
                ),
                maxLines = if (onStatusUndo != null) 3 else 2,
                overflow = TextOverflow.Ellipsis,
                autoSize = if (onStatusUndo != null) TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 13.sp) else wholeWords(13.sp)
            )
        }
        pager?.invoke()
        // The message's own button stands in place of the arrows: after an edit there is nothing else to undo or redo first
        if (onStatusUndo != null) TextButton(onStatusUndo) {
            Text(stringResource(R.string.edit_undo), Modifier.widthIn(max = 80.dp), color = theme.primaryColor, fontFamily = DisplayFontFamily, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 15.sp))
        }
        else {
            EditIcon(Icons.AutoMirrored.Filled.Undo, stringResource(R.string.edit_undo_shortcut), enabled = canUndo, onClick = onUndo)
            EditIcon(Icons.AutoMirrored.Filled.Redo, stringResource(R.string.edit_redo_shortcut), enabled = canRedo, onClick = onRedo)
        }
        Box {
            var open by remember { mutableStateOf(false) }
            EditIcon(Icons.Default.MoreVert, stringResource(R.string.edit_more)) { open = true }
            AppDropdownMenu(expanded = open, onDismissRequest = { open = false }) { menu { open = false } }
        }
    }
}

/** Whether the panel stands beside the chart, its tools in rows one under another. */
internal val LocalPanelIsBeside = staticCompositionLocalOf { false }

/** The one slim panel at the chart's foot for what is in hand, on the keyboard when it is up; on a wide screen a card beside it. */
@Composable
internal fun EditPanel(modifier: Modifier, isOnKeyboard: Boolean, content: @Composable ColumnScope.() -> Unit) {
    val theme = LocalAppTheme.current
    val edge = theme.litColor.copy(alpha = 0.35f)
    if (LocalPanelIsBeside.current) return Column(
        modifier
            .fillMaxWidth()
            .background(if (theme.isLight) theme.palette.stageTop else ColorSurface, RoundedCornerShape(16.dp))
            .border(1.dp, songbookColors().box, RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(10.dp),
        content = content
    )
    Column(
        modifier
            .fillMaxWidth()
            .background(if (theme.isLight) theme.palette.stageTop else ColorSurface)
            .drawBehind { drawRect(edge, size = Size(size.width, 1.dp.toPx())) }
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = if (isOnKeyboard) 4.dp else 12.dp),
        content = content
    )
}

/** What is in hand ([name]) and where it is ([place]), and its menu. */
@Composable
internal fun PanelTitle(name: AnnotatedString, place: String, menu: (@Composable () -> Unit)? = null) {
    val colors = songbookColors()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 36.dp).padding(start = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            buildAnnotatedString {
                append(name)
                withStyle(SpanStyle(color = colors.quiet, fontSize = 12.sp, fontWeight = FontWeight.Normal)) { append("   $place") }
            },
            color = colors.chord,
            fontFamily = DisplayFontFamily,
            fontWeight = FontWeight.Black,
            fontSize = 16.sp,
            lineHeight = 20.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        menu?.invoke()
    }
}

/** A row of tools that scrolls sideways when the screen is narrow. */
@Composable
internal fun ToolRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    if (LocalPanelIsBeside.current) return FlowRow(modifier.fillMaxWidth(), itemVerticalAlignment = Alignment.CenterVertically, content = { content() })
    Row(
        modifier = modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).heightIn(min = 44.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

/** A thin upright line between groups of tools. */
@Composable
internal fun ToolDivider() {
    Box(Modifier.padding(horizontal = 4.dp).size(width = 1.dp, height = 24.dp).background(songbookColors().box))
}

@Composable
internal fun ToolWord(text: String) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 6.dp))
}

/** Something to put in with one tap: a chord, set as the chart sets it, or a section's name. */
@Composable
internal fun PanelChip(text: AnnotatedString, isOn: Boolean = false, onClick: () -> Unit) {
    val colors = songbookColors()
    Box(
        modifier = Modifier
            .heightIn(min = 44.dp)
            .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { if (isOn) selected = true }
            .padding(horizontal = 3.dp, vertical = 5.dp)
            .heightIn(min = 34.dp)
            .background(if (isOn) colors.band else LocalAppTheme.current.palette.surface, PillShape)
            .border(1.dp, colors.box, PillShape)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = colors.chord, fontFamily = DisplayFontFamily, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
    }
}

/** What can be done to the chord ([tools]), then chords to put in with one tap: its plain form, the key's, and the kinds on [root]. */
@Composable
internal fun ChordTools(
    key: ChartKey,
    /** The chord there now, as written; not offered again. */
    current: String,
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
            modifier = Modifier.weight(1f, fill = false).padding(horizontal = 8.dp, vertical = 2.dp).semantics { liveRegion = LiveRegionMode.Polite }
        )
        val description = stringResource(R.string.chord_discard_description)
        TextButton(onClick = onDiscard, modifier = Modifier.semantics { contentDescription = description }) {
            Text(stringResource(R.string.chord_discard), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        }
    }
    @Composable
    fun Tools(content: @Composable (Modifier) -> Unit) {
        if (LocalPanelIsBeside.current) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { tools() }
            HorizontalDivider(Modifier.padding(vertical = 6.dp), color = songbookColors().box)
            Text(stringResource(R.string.chord_replace_with), color = songbookColors().quiet, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(start = 8.dp, bottom = 4.dp))
            content(Modifier)
        } else Row(verticalAlignment = Alignment.CenterVertically) {
            tools()
            ToolDivider()
            content(Modifier.weight(1f))
        }
    }
    Tools { modifier ->
        ToolRow(modifier) {
            val isMinor = Regex("^[A-G][#b]?m(?!aj)").containsMatchIn(current)
            val plain = root + if (isMinor) "m" else ""
            val kinds = listOf("", "m", "7", "maj7", "m7", "sus4", "sus2", "dim", "add9", "madd9").map { root + it }
            (listOf(plain) + ChordEditing.diatonic(key) + kinds).distinct().filter { it != current }
                .forEach { PanelChip(ChordTypeset.typed(it, 14.sp)) { onChord(it) } }
        }
    }
}

/** A section in hand: renaming, its bars (edges, merge, passes, removal), then the usual names, naming all with its chords, and the guess back. */
@Composable
internal fun NameTools(
    section: ChartSection?,
    index: Int,
    layout: ChordChartLayout,
    editable: SectionLayout,
    layoutIndex: Int,
    wholeGroup: Boolean,
    onRename: () -> Unit,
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
    ToolRow {
        EditIcon(Icons.Outlined.Edit, stringResource(R.string.section_rename), onClick = onRename)
        EditIcon(Icons.Default.CallMerge, stringResource(R.string.section_merge), enabled = index in 0 until layout.sections.size - 1) { onMerge(section) }
        EditIcon(Icons.Outlined.DeleteOutline, stringResource(R.string.section_remove)) { onRemove(section) }
        ToolDivider()
        ToolWord(stringResource(R.string.section_start_label))
        EditIcon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.section_start_earlier),
            enabled = can { SectionEdits.moveEdge(it, i, true, -1, 1) }) { onMoveEdge(section, true, -1) }
        EditIcon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.section_start_later),
            enabled = can { SectionEdits.moveEdge(it, i, true, 1, 1) }) { onMoveEdge(section, true, 1) }
        ToolWord(stringResource(R.string.section_end_label))
        EditIcon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.section_end_earlier),
            enabled = can { SectionEdits.moveEdge(it, i, false, -1, 1) }) { onMoveEdge(section, false, -1) }
        EditIcon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.section_end_later),
            enabled = can { SectionEdits.moveEdge(it, i, false, 1, 1) }) { onMoveEdge(section, false, 1) }
        val choices = SectionEdits.timesChoices(editable, i)
        val times = editable.sections.getOrNull(i)?.times ?: 1
        val fewer = choices.lastOrNull { it < times }
        val more = choices.firstOrNull { it > times }
        ToolWord(stringResource(R.string.section_passes))
        EditIcon(Icons.Default.Remove, stringResource(R.string.section_passes_fewer), enabled = fewer != null) { fewer?.let { onTimes(section, it) } }
        Text(stringResource(R.string.section_times_mark, times), style = MaterialTheme.typography.titleSmall, color = Ink,
            modifier = Modifier.semantics { contentDescription = context.getString(R.string.section_times_description, times) })
        EditIcon(Icons.Default.Add, stringResource(R.string.section_passes_more), enabled = more != null) { more?.let { onTimes(section, it) } }
    }
    ToolRow {
        if (section.label != null) EditIcon(Icons.Outlined.Restore, stringResource(R.string.rename_use_suggested, ChartText.suggestedName(context, section))) { onSuggested(section) }
        if (groupSize > 1) PanelChip(AnnotatedString(stringResource(R.string.rename_whole_group, groupSize)), isOn = wholeGroup) { onWholeGroup(!wholeGroup) }
        ChartText.suggestions(context).forEach { name -> PanelChip(AnnotatedString(name)) { onName(name) } }
    }
}

/** The outline around what is in hand (a name), as the painter draws it around a chord. */
internal fun Modifier.heldOutline(painter: SongbookPainter): Modifier = drawBehind {
    val out = painter.px(4f)
    val size = Size(size.width + out * 2, size.height + out)
    val corner = CornerRadius(painter.px(5f))
    drawRoundRect(painter.colors.held, Offset(-out, -out / 2), size, corner)
    drawRoundRect(painter.colors.edge, Offset(-out, -out / 2), size, corner, style = Stroke(painter.px(2f)))
}

/** What a tap on a section's name does while reading: shows or hides the music of a repeat. */
internal enum class NameTap { NOTHING, SHOW, HIDE }

/**
 * A section's name, with how often it is played, its own key, and, written by its name only, what it repeats; [inline],
 * its music, on the same line.
 */
@Composable
internal fun SectionHeading(
    painter: SongbookPainter,
    section: ChartSection,
    name: String,
    keyName: String?,
    repeatOf: String?,
    nameTap: NameTap,
    editing: Boolean,
    isSelected: Boolean,
    field: FieldState?,
    /** The room of the name where the music beside it starts at the chart's column of bars. */
    nameWidth: Dp?,
    inline: (@Composable () -> Unit)?,
    onToggle: () -> Unit,
    onSelect: () -> Unit
) {
    val context = LocalContext.current
    val select by rememberUpdatedState(onSelect)
    val tap by rememberUpdatedState { if (editing) onSelect() else onToggle() }
    val tapLabel = when {
        editing -> stringResource(R.string.rename_label)
        nameTap == NameTap.SHOW -> stringResource(R.string.section_show_bars)
        nameTap == NameTap.HIDE -> stringResource(R.string.section_hide_bars)
        else -> null
    }
    @Composable
    fun Name(modifier: Modifier) = Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (isSelected && field != null) {
            // The name typed where it stands, in its own type
            val focus = remember { FocusRequester() }
            LaunchedEffect(field.focusTurn.serial) { if (field.focusTurn.take()) runCatching { focus.requestFocus() } }
            BasicTextField(
                value = field.value,
                onValueChange = { field.onChange(it.copy(text = it.text.replace("\n", "").take(SectionLayout.MAX_LABEL))) },
                singleLine = true,
                textStyle = painter.labelStyle.copy(color = Ink, letterSpacing = 0.02.em),
                cursorBrush = SolidColor(painter.colors.edge),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, capitalization = KeyboardCapitalization.Words),
                keyboardActions = KeyboardActions(onDone = { field.onDone() }),
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focus)
                    .onFocusChanged { field.focusTurn.onFocus(it.isFocused) }
                    .semantics { contentDescription = context.getString(R.string.rename_label) }
                    .heldOutline(painter)
            )
            return@Row
        }
        SectionLabel(painter, name, (if (isSelected) Modifier.heldOutline(painter) else Modifier).weight(1f, fill = false))
        val quiet = painter.labelStyle.copy(letterSpacing = 0.sp, fontWeight = FontWeight.Medium, color = painter.colors.quiet)
        if (section.times > 1) Text(
            stringResource(R.string.section_times_mark, section.times), style = painter.labelStyle.copy(letterSpacing = 0.sp), maxLines = 1,
            modifier = Modifier.padding(start = 6.dp).semantics { contentDescription = context.getString(R.string.section_times_description, section.times) }
        )
        keyName?.let { Text(it, style = quiet, maxLines = 1, modifier = Modifier.padding(start = 10.dp)) }
        repeatOf?.let {
            Text(stringResource(R.string.section_repeat_of, it), style = quiet, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 10.dp).weight(1f, fill = false))
        }
        if (!editing && nameTap != NameTap.NOTHING) Icon(
            if (nameTap == NameTap.HIDE) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, contentDescription = null,
            tint = painter.colors.quiet, modifier = Modifier.padding(start = 2.dp).size(16.dp)
        )
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val gestures = Modifier
            .pointerInput(tapLabel != null, isSelected && field != null) {
                // A second tap on the name in hand types in it
                if (!isSelected || field == null) detectTapGestures(onTap = if (tapLabel != null) { { tap() } } else null, onLongPress = { select() })
            }
            .semantics(mergeDescendants = field == null) {
                heading()
                if (isSelected) selected = true
                if (tapLabel != null && field == null) onClick(tapLabel) { tap(); true }
                if (!editing) onLongClick(context.getString(R.string.edit_this_cell)) { onSelect(); true }
            }
        when {
            inline == null -> Name(gestures.fillMaxWidth())
            nameWidth != null -> Name(gestures.width(nameWidth).padding(end = 8.dp))
            else -> Name(gestures.weight(1f, fill = false).padding(end = SongbookPainter.AFTER_NAME.dp))
        }
        inline?.invoke()
    }
}

/** Whether the chart is set for a tablet ([SongbookSizes.TABLET] or wider). */
internal val SongbookPainter.isTablet: Boolean get() = sizes !== SongbookSizes.PHONE
