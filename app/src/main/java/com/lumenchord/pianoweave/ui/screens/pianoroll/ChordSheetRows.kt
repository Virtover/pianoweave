package com.lumenchord.pianoweave.ui.screens.pianoroll

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.sheet.ChartText
import com.lumenchord.pianoweave.sheet.ChordChartLayout
import com.lumenchord.pianoweave.sheet.ChordSymbols
import com.lumenchord.pianoweave.sheet.ChordTypeset
import com.lumenchord.pianoweave.sheet.LyricLine
import com.lumenchord.pianoweave.sheet.Lyrics
import com.lumenchord.pianoweave.sheet.SongbookColors
import com.lumenchord.pianoweave.sheet.SongbookLine
import com.lumenchord.pianoweave.sheet.SongbookPainter
import com.lumenchord.pianoweave.sheet.SongbookSizes
import com.lumenchord.pianoweave.ui.theme.Ink
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme
import com.lumenchord.pianoweave.ui.theme.litColor
import kotlin.math.roundToInt
import com.lumenchord.pianoweave.billing.APP_LOCALE

// The rows of a chord chart as a songbook writes it, drawn by SongbookPainter: for the chord view (read and edited in
// place) and the settings' preview.

/** The chart's colours from the theme: ink and bronze on parchment by day, the accent on the dark stage by night. */
@Composable
internal fun songbookColors(): SongbookColors {
    val theme = LocalAppTheme.current
    val accent = theme.primaryColor
    val lit = theme.litColor
    val ink = Ink
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val held = if (theme.isLight) lerp(theme.palette.surface, Color.White, 0.5f) else lerp(theme.palette.surface, accent, 0.12f)
    return remember(theme, ink, quiet, held) {
        if (theme.isLight) SongbookColors(words = ink, chord = lerp(accent, ink, 0.6f), label = accent, line = accent.copy(alpha = 0.38f),
            dot = accent.copy(alpha = 0.5f), band = lit.copy(alpha = 0.3f), mark = lit, box = accent.copy(alpha = 0.25f), quiet = quiet, edge = lerp(accent, lit, 0.4f), held = held)
        else SongbookColors(words = ink, chord = lerp(accent, ink, if (theme.isLightAccent) 0.25f else 0.35f), label = accent, line = lerp(quiet, accent, 0.3f).copy(alpha = 0.5f),
            dot = quiet.copy(alpha = 0.7f), band = accent.copy(alpha = 0.16f), mark = accent, box = accent.copy(alpha = 0.3f), quiet = quiet, edge = accent, held = held)
    }
}

/** A tablet, in either orientation: larger type and margins. */
@Composable
internal fun isSongbookWide(): Boolean = LocalConfiguration.current.smallestScreenWidthDp >= 600

@Composable
internal fun rememberSongbookPainter(sizes: SongbookSizes): SongbookPainter {
    val measurer = rememberTextMeasurer(cacheSize = 4)
    val density = LocalDensity.current
    val colors = songbookColors()
    val noChord = stringResource(R.string.chords_no_chord)
    return remember(measurer, density, sizes, colors, noChord) { SongbookPainter(measurer, density, sizes, colors, noChord) }
}

/**
 * A field's turn to take the cursor (and the keyboard): once per [serial], whichever field is there to take it, and
 * again by the one that stands in for a field that had it ([onFocus] says which has), as when a name typed grows so
 * long that the chart is laid out anew under it.
 */
internal class FocusTurn(val serial: Int, val onFocus: (Boolean) -> Unit, val take: () -> Boolean)

/** What an editor's field holds and does, wherever it stands in the chart. */
internal class FieldState(
    val value: TextFieldValue,
    val invalid: Boolean,
    val focusTurn: FocusTurn,
    val onChange: (TextFieldValue) -> Unit,
    val onDone: () -> Unit
)

/** The soft band behind the line being sung, a little out into the margin. */
@Composable
internal fun Modifier.lineBand(isCurrent: Boolean, painter: SongbookPainter): Modifier {
    val glow by animateFloatAsState(if (isCurrent) 1f else 0f, tween(durationMillis = 220), label = "line")
    return drawBehind {
        if (glow <= 0f) return@drawBehind
        val out = painter.px(painter.sizes.bleed)
        drawRoundRect(painter.colors.band.copy(alpha = painter.colors.band.alpha * glow), Offset(-out, 0f), Size(size.width + out * 2, size.height), CornerRadius(painter.px(6f)))
    }
}

/**
 * A line's bars ([SongbookPainter.Grid]), each in its place, as many rows as it takes. A tap moves the song to the bar,
 * a long press edits; editing, a tap takes the beat there in hand. [lit] is the beat playing, [held] the one in hand,
 * [field] standing in its place while it is typed.
 */
@Composable
internal fun BarsBlock(
    painter: SongbookPainter,
    layout: ChordChartLayout,
    grid: SongbookPainter.Grid,
    bars: List<Int>,
    simple: Boolean,
    semitones: Int,
    lit: ChordChartLayout.Cell? = null,
    editing: Boolean = false,
    held: ChordChartLayout.Cell? = null,
    field: FieldState? = null,
    onSeek: ((Long) -> Unit)? = null,
    onSelect: (ChordChartLayout.Cell) -> Unit = {}
) {
    val density = LocalDensity.current
    fun dp(px: Float): Dp = with(density) { px.toDp() }
    val rows = grid.rows(bars)
    // Each bar placed by itself, not in a row of its own: one that moves to another row stays the same bar, and the
    // field typed in it keeps the cursor
    Box(Modifier.size(dp(grid.width * (rows.maxOfOrNull { it.size } ?: 0)), dp(grid.height(bars)))) {
        rows.forEachIndexed { r, row ->
            row.forEachIndexed { k, index -> key(index) {
                val set = grid.bars.getValue(index)
                val width = grid.width
                val beat = held?.takeIf { it.bar == index }?.beat
                Box(Modifier
                    .offset { IntOffset((k * width).roundToInt(), (r * (grid.lineHeight + grid.rowGap)).roundToInt()) }
                    .size(dp(width), dp(grid.lineHeight))
                    .then(if (onSeek == null) Modifier else Modifier.barGestures(layout, set, editing, beat != null, simple, semitones, onSeek, onSelect))
                ) {
                    Canvas(Modifier.fillMaxSize()) {
                        with(painter) { drawBar(grid, set, 0f, 0f, width, index == row.last(), lit?.takeIf { it.bar == index }?.beat, beat, field != null) }
                    }
                    if (beat != null && field != null) {
                        val token = set.tokens.indexOfFirst { it.beat == beat }
                        if (token >= 0) ChordField(field, painter, painter.chordStyle(grid.type, set.scale), set.edges(token).start + painter.barLine / 2, 0f)
                    }
                }
            } }
        }
    }
}

@Composable
private fun Modifier.barGestures(
    layout: ChordChartLayout, set: SongbookPainter.SetBar, editing: Boolean, isHeld: Boolean, simple: Boolean, semitones: Int,
    onSeek: (Long) -> Unit, onSelect: (ChordChartLayout.Cell) -> Unit
): Modifier {
    val context = LocalContext.current
    val bar = layout.bars[set.index]
    val beats = bar.cells.size
    val editLabel = stringResource(R.string.edit_this_cell)
    val noChord = stringResource(R.string.chords_no_chord_spoken)
    // Said as a reader would play it: each chord once, by name, dots left out
    val description = remember(layout, bar, simple, semitones) {
        val said = bar.cells.toList().mapNotNull { c ->
            if (c == ChordChartLayout.NO_CHORD) noChord else layout.cellParts(c, bar.index, simple, semitones)?.let { ChartText.spoken(context, it) }
        }
        context.getString(R.string.chords_bar_description, bar.number, said.joinToString(", "))
    }
    // The gesture outlives a recomposition: it calls what is current
    val tap by rememberUpdatedState<(Float) -> Unit> { x -> if (editing) onSelect(ChordChartLayout.Cell(set.index, set.beatAt(x, beats))) else onSeek(bar.startMs) }
    val press by rememberUpdatedState<(Float) -> Unit> { x -> onSelect(ChordChartLayout.Cell(set.index, set.beatAt(x, beats))) }
    return this
        .pointerInput(Unit) { detectTapGestures(onTap = { tap(it.x) }, onLongPress = { press(it.x) }) }
        .semantics {
            contentDescription = description
            if (isHeld) selected = true
            if (editing) {
                onClick(editLabel) { onSelect(ChordChartLayout.Cell(set.index, 0)); true }
                // Every beat a way in, for TalkBack
                customActions = (0 until beats).map { k ->
                    CustomAccessibilityAction(context.getString(R.string.edit_beat_action, bar.beatNumber(k))) { onSelect(ChordChartLayout.Cell(set.index, k)); true }
                }
            } else {
                onClick(null) { onSeek(bar.startMs); true }
                onLongClick(editLabel) { onSelect(ChordChartLayout.Cell(set.index, 0)); true }
            }
        }
}

/** A line with its chords over the words (or alone). Taps: on a chord its own, elsewhere the words'. */
@Composable
internal fun OverLine(
    painter: SongbookPainter,
    layout: ChordChartLayout,
    line: SongbookLine,
    set: SongbookPainter.SetLine,
    simple: Boolean,
    semitones: Int,
    modifier: Modifier = Modifier,
    lit: Int = -1,
    editing: Boolean = false,
    held: Int = -1,
    field: FieldState? = null,
    onSeek: ((Long) -> Unit)? = null,
    onChord: (SongbookLine.Change) -> Unit = {},
    onWords: () -> Unit = {}
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val words = line.lyrics.firstOrNull()?.let { layout.lyrics[it].text }.orEmpty()
    val spoken = remember(layout, line, simple, semitones) {
        line.chords.map { c ->
            if (c.chord < 0) context.getString(R.string.chords_no_chord_spoken)
            else ChartText.spoken(context, ChordSymbols.parts(layout.chart.chords[c.chord], simple, semitones, c.cell?.let { layout.fifthsAt(it.bar) } ?: layout.chart.key.fifths))
        }
    }
    val editLabel = stringResource(R.string.edit_this_cell)
    val start = line.lyrics.firstOrNull()?.let { layout.lyrics[it].startMs } ?: line.startMs
    val reach = with(density) { 8.dp.toPx() }
    val tap by rememberUpdatedState<(Offset) -> Unit> { at ->
        val chord = set.chordNear(at, reach)?.let { line.chords[it] }
        when {
            !editing -> onSeek?.invoke(chord?.ms ?: start)
            chord != null -> onChord(chord)
            words.isNotEmpty() -> onWords()
        }
    }
    val press by rememberUpdatedState<(Offset) -> Unit> { at ->
        val chord = set.chordNear(at, reach)?.let { line.chords[it] }
        if (chord != null) onChord(chord) else if (words.isNotEmpty()) onWords()
    }
    Box(modifier.height(with(density) { set.height.toDp() })
        .then(if (onSeek == null) Modifier else Modifier
            .pointerInput(Unit) { detectTapGestures(onTap = { tap(it) }, onLongPress = { press(it) }) }
            .semantics {
                contentDescription = listOf(words, spoken.joinToString(", ")).filter { it.isNotEmpty() }.joinToString(". ")
                if (editing) customActions = line.chords.mapIndexed { i, c ->
                    CustomAccessibilityAction(context.getString(R.string.chords_change_description, spoken[i], ChordChartLayout.clock(c.ms))) { onChord(c); true }
                }
                onClick(if (editing) editLabel else null) { if (!editing) onSeek(start) else if (words.isNotEmpty()) onWords() else line.chords.firstOrNull()?.let(onChord); true }
                if (!editing) onLongClick(editLabel) { if (words.isNotEmpty()) onWords() else line.chords.firstOrNull()?.let(onChord); true }
            })
    ) {
        Canvas(Modifier.fillMaxSize()) { with(painter) { drawOver(set, Offset.Zero, lit, held, field != null, dotted = editing) } }
        if (held >= 0 && field != null) set.chordAt(held)?.let { at ->
            ChordField(field, painter, painter.chordStyle(set.type), at.left, at.top)
        }
    }
}

/** The words beside a line's bars: each lyric line on its own, wrapping under itself; tapped, they are sung from, or edited in place. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun WordsColumn(
    painter: SongbookPainter,
    lines: List<LyricLine>,
    indices: List<Int>,
    isCurrent: Boolean,
    modifier: Modifier,
    editing: Boolean = false,
    /** The start of the line in hand, its words typed in [field]. */
    held: Long? = null,
    field: FieldState? = null,
    onSeek: ((Long) -> Unit)? = null,
    onSelect: (Long) -> Unit = {}
) {
    val editLabel = stringResource(R.string.edit_this_cell)
    Column(modifier) {
        for (i in indices) {
            val line = lines.getOrNull(i) ?: continue
            if (held == line.startMs && field != null) {
                LyricField(field, painter, painter.wordsStyle, Modifier.fillMaxWidth())
                continue
            }
            var set by remember { mutableStateOf<TextLayoutResult?>(null) }
            Text(
                line.text,
                style = painter.wordsStyle,
                fontWeight = if (isCurrent) FontWeight.Medium else null,
                onTextLayout = { set = it },
                modifier = Modifier
                    .then(if (onSeek == null) Modifier else Modifier.combinedClickable(
                        interactionSource = null,
                        indication = null,
                        onClickLabel = if (editing) editLabel else null,
                        onLongClickLabel = editLabel,
                        onLongClick = { onSelect(line.startMs) },
                        onClick = { if (editing) onSelect(line.startMs) else onSeek(line.startMs) }
                    ))
                    .then(if (!editing) Modifier else Modifier.drawBehind {
                        val text = set ?: return@drawBehind
                        with(painter) {
                            for (l in 0 until text.lineCount) drawDots(text.getLineLeft(l), text.getLineRight(l), text.getLineBaseline(l) + px(4f))
                        }
                    })
            )
        }
    }
}

/** A lyric line's words typed in place, in their own type, wrapping as they do; Enter (or the keyboard's Done) keeps them. */
@Composable
internal fun LyricField(field: FieldState, painter: SongbookPainter, style: TextStyle, modifier: Modifier) {
    val context = LocalContext.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(field.focusTurn.serial) { if (field.focusTurn.take()) runCatching { focus.requestFocus() } }
    BasicTextField(
        value = field.value,
        onValueChange = { v ->
            // One line of words: Enter keeps them, as Done does
            field.onChange(v.copy(text = v.text.replace("\n", "").take(Lyrics.MAX_TEXT)))
            if ('\n' in v.text) field.onDone()
        },
        textStyle = style,
        cursorBrush = SolidColor(painter.colors.edge),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, capitalization = KeyboardCapitalization.Sentences),
        keyboardActions = KeyboardActions(onDone = { field.onDone() }),
        modifier = modifier
            .focusRequester(focus)
            .onFocusChanged { field.focusTurn.onFocus(it.isFocused) }
            .semantics { contentDescription = context.getString(R.string.lyric_field) }
            .drawBehind {
                val out = painter.px(4f)
                drawRoundRect(painter.colors.held, Offset(-out, 0f), Size(size.width + out * 2, size.height), CornerRadius(painter.px(5f)))
                drawRect(painter.colors.edge, Offset(0f, size.height - painter.px(1.5f)), Size(size.width, painter.px(1.5f)))
            }
    )
}

/**
 * A chord typed where it stands, at its own size and in its own type (the quality raised as it is typed), from [left]
 * and [top] (px); as wide as what is typed. Red-edged while it isn't a chord the chart can write.
 */
@Composable
internal fun ChordField(field: FieldState, painter: SongbookPainter, style: TextStyle, left: Float, top: Float) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(field.focusTurn.serial) { if (field.focusTurn.take()) runCatching { focus.requestFocus() } }
    val measurer = rememberTextMeasurer(cacheSize = 8)
    val error = MaterialTheme.colorScheme.error
    val edge = if (field.invalid) error else painter.colors.edge
    val typed = ChordTypeset.typed(field.value.text, style.fontSize)
    val width = with(density) { maxOf(measurer.measure(typed, style, softWrap = false).size.width.toDp() + 3.dp, 18.dp) }
    BasicTextField(
        value = field.value,
        onValueChange = { field.onChange(it.copy(text = it.text.replace("\n", "").take(16))) },
        singleLine = true,
        textStyle = style,
        cursorBrush = SolidColor(painter.colors.edge),
        visualTransformation = { text -> TransformedText(ChordTypeset.typed(text.text, style.fontSize), OffsetMapping.Identity) },
        keyboardOptions = KeyboardOptions(
            imeAction = ImeAction.Done,
            keyboardType = KeyboardType.Ascii,
            // Never capitals by itself: "Cm7" is not "CM7"
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false
        ),
        keyboardActions = KeyboardActions(onDone = { field.onDone() }),
        modifier = Modifier
            .offset { IntOffset(left.toInt(), top.toInt()) }
            .wrapContentWidth(Alignment.Start, unbounded = true)
            .width(width)
            .focusRequester(focus)
            .onFocusChanged { field.focusTurn.onFocus(it.isFocused) }
            .semantics {
                contentDescription = context.getString(R.string.chord_field)
                if (field.invalid) error(context.getString(R.string.chord_invalid))
            }
            .drawBehind {
                val out = painter.px(2f)
                val corner = CornerRadius(painter.px(5f))
                drawRoundRect(painter.colors.held, Offset(-out, 0f), Size(size.width + out * 2, size.height), corner)
                drawRoundRect(edge, Offset(-out, 0f), Size(size.width + out * 2, size.height), corner, style = androidx.compose.ui.graphics.drawscope.Stroke(painter.px(2f)))
            }
    )
}

/** A section's name as a songbook sets it: small bronze capitals, spaced. */
@Composable
internal fun SectionLabel(painter: SongbookPainter, name: String, modifier: Modifier = Modifier) {
    Text(name.uppercase(APP_LOCALE), style = painter.labelStyle, modifier = modifier.semantics { contentDescription = name })
}
