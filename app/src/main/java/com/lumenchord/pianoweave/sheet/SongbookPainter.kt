package com.lumenchord.pianoweave.sheet

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.lumenchord.pianoweave.ui.theme.DisplayFontFamily
import com.lumenchord.pianoweave.ui.theme.LetterFontFamily

/** The colours a chart is drawn in: the theme's on the screen ([words] its ink), ink on white on paper. */
data class SongbookColors(
    val words: Color,
    val chord: Color,
    val label: Color,
    /** Bar lines. */
    val line: Color,
    val dot: Color,
    /** Behind the line being sung, and under its chord. */
    val band: Color,
    val mark: Color,
    /** Around a chorus. */
    val box: Color,
    val quiet: Color,
    /** Around, and behind, the chord in hand. */
    val edge: Color,
    val held: Color
)

/** The chart's measures, type in sp and the rest in dp: for a phone, a tablet, and paper. */
class SongbookSizes(
    val words: Float, val wordsLine: Float, val chord: Float,
    /** Chords over the words: their size, their line's height, and the words' line. */
    val overChord: Float, val overChordLine: Float, val overWordsLine: Float, val aloneLine: Float,
    val label: Float, val labelLine: Float,
    val dot: Float, val pad: Float, val gap: Float, val overPad: Float, val aloneGap: Float,
    val margin: Float, val sectionGap: Float, val rowGap: Float, val bleed: Float,
    val boxSide: Float, val boxTop: Float, val boxBottom: Float, val boxRadius: Float
) {
    companion object {
        val PHONE = SongbookSizes(15f, 22f, 15f, 14f, 16f, 22f, 22f, 12f, 16f, 13f, 8f, 8f, 10f, 14f, 20f, 14f, 2f, 8f, 12f, 8f, 10f, 12f)
        val TABLET = SongbookSizes(18f, 27f, 18f, 16f, 19f, 26f, 24f, 14f, 20f, 15f, 10f, 10f, 12f, 16f, 56f, 20f, 2f, 12f, 16f, 10f, 12f, 14f)
        val PAPER = SongbookSizes(10.5f, 15.5f, 10.5f, 9.5f, 11.5f, 15f, 15f, 8.5f, 12f, 9f, 5.5f, 8f, 7f, 10f, 40f, 12f, 2f, 5f, 8f, 6f, 7f, 8f)
    }
}

/**
 * Sets and draws the lines of a songbook chart ([Songbook]), the same for the chord view, the settings' preview and the
 * PDF: bars beside the words ([grid], [drawBar]) and chords over them ([over], [drawOver]). What it measures is kept,
 * so a line set again costs nothing; one painter per size of type and width.
 */
class SongbookPainter(
    private val measurer: TextMeasurer,
    private val density: Density,
    val sizes: SongbookSizes,
    val colors: SongbookColors,
    private val noChord: String
) {
    private val centred = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

    val wordsStyle = TextStyle(fontFamily = LetterFontFamily, fontSize = sizes.words.sp, lineHeight = sizes.wordsLine.sp, color = colors.words, lineHeightStyle = centred)
    val overWordsStyle = wordsStyle.copy(lineHeight = sizes.overWordsLine.sp)
    val labelStyle = TextStyle(fontFamily = DisplayFontFamily, fontWeight = FontWeight.Black, fontSize = sizes.label.sp, lineHeight = sizes.labelLine.sp,
        letterSpacing = 0.09.em, color = colors.label, lineHeightStyle = centred)

    fun px(dp: Float): Float = with(density) { dp.dp.toPx() }
    private fun spPx(sp: Float): Float = with(density) { sp.sp.toPx() }

    /** A line's height: of words beside bars, and of the bars. */
    val lineHeight = spPx(sizes.wordsLine)
    private val overChordHeight = spPx(sizes.overChordLine)
    private val overWordsHeight = spPx(sizes.overWordsLine)
    private val aloneHeight = spPx(sizes.aloneLine)
    val barLine = px(1.5f)
    /** A dot's room grows with the text, never under its 13 dp. */
    private val dotWidth = px(sizes.dot) * density.fontScale.coerceIn(1f, 1.6f)
    private val dotRadius = px(1.2f) * density.fontScale.coerceIn(1f, 1.4f)
    private val baseline = measurer.measure("x", wordsStyle).firstBaseline
    private val space = measurer.measure("a a", wordsStyle).size.width - measurer.measure("aa", wordsStyle).size.width.toFloat()

    private val chordTexts = HashMap<String, TextLayoutResult>()
    private val wordTexts = HashMap<String, TextLayoutResult>()

    /** A chord's style at [scale] of the size beside the words, or over them. */
    fun chordStyle(scale: Float = 1f, over: Boolean = false, alone: Boolean = false) = TextStyle(
        fontFamily = DisplayFontFamily, fontWeight = FontWeight.Black, color = colors.chord, lineHeightStyle = centred,
        fontSize = ((if (over) sizes.overChord else sizes.chord) * scale).sp,
        lineHeight = (if (!over) sizes.wordsLine else if (alone) sizes.aloneLine else sizes.overChordLine).sp
    )

    fun chordText(parts: ChordSymbols.Parts?, scale: Float = 1f, over: Boolean = false, alone: Boolean = false): TextLayoutResult =
        chordTexts.getOrPut("${parts ?: ""}|$scale|$over|$alone") {
            val style = chordStyle(scale, over, alone)
            if (parts != null) measurer.measure(ChordTypeset.annotated(parts, style.fontSize), style, softWrap = false, maxLines = 1)
            else measurer.measure(noChord, style.copy(fontSize = style.fontSize * 0.8f, fontWeight = FontWeight.Medium, color = colors.quiet), softWrap = false, maxLines = 1)
        }

    private fun wordText(text: String) = wordTexts.getOrPut(text) { measurer.measure(text, overWordsStyle, softWrap = false, maxLines = 1) }

    // -- Beside the words --------------------------------------------------------------------------------------------

    /** A bar set: what stands on its beats, each one's left edge, and the width it needs. */
    class SetBar(val index: Int, val tokens: List<Songbook.Token>, val texts: List<TextLayoutResult?>, val xs: FloatArray, val width: Float, private val dot: Float) {
        fun edges(i: Int): ClosedFloatingPointRange<Float> = xs[i]..xs[i] + (texts[i]?.size?.width?.toFloat() ?: dot)

        /** The beat at [x]: the token nearest; past a chord held the whole bar, the beats it holds. */
        fun beatAt(x: Float, beats: Int): Int {
            if (tokens.size == 1 && beats > 1 && x > edges(0).endInclusive + dot * 0.4f) {
                return (1 + ((x - edges(0).endInclusive) / dot).toInt()).coerceAtMost(beats - 1)
            }
            val i = tokens.indices.minByOrNull { k -> edges(k).let { e -> if (x < e.start) e.start - x else if (x > e.endInclusive) x - e.endInclusive else 0f } } ?: return 0
            return tokens[i].beat
        }
    }

    /** A section's bars: as wide, place by place, in all its lines ([columns], one per bar of a line). */
    class Grid(val columns: List<Float>, val bars: Map<Int, SetBar>, val scale: Float) {
        val perLine get() = columns.size
        val width: Float = columns.sum()
        fun rows(count: Int) = (count + perLine - 1) / perLine
    }

    private fun setBar(layout: ChordChartLayout, index: Int, simple: Boolean, semitones: Int, everyBeat: Boolean, scale: Float): SetBar {
        val bar = layout.bars[index]
        val tokens = Songbook.tokens(bar.cells, everyBeat)
        val texts = tokens.map { t -> (t as? Songbook.Chord)?.let { chordText(layout.cellParts(it.value, bar.index, simple, semitones), scale) } }
        val (xs, width) = Songbook.place(tokens, { c -> texts[tokens.indexOf(c)]!!.size.width.toFloat() }, dotWidth, px(sizes.gap), 0f, px(sizes.pad))
        return SetBar(index, tokens, texts, xs, width, dotWidth)
    }

    /**
     * The bars of a section's [lines] within [room]: as many to a line as fit at [scale]; a bar too wide for the room by
     * itself is set smaller, so nothing is ever cut or overlaps. [everyBeat]: the bar being edited, with all its beats.
     */
    fun grid(layout: ChordChartLayout, lines: List<List<Int>>, room: Float, simple: Boolean, semitones: Int, everyBeat: Int? = null, scale: Float = 1f): Grid {
        var size = scale
        while (true) {
            val bars = lines.flatten().distinct().associateWith { setBar(layout, it, simple, semitones, it == everyBeat, size) }
            val widths = lines.map { l -> l.map { bars.getValue(it).width } }
            val perLine = Songbook.evenBarsPerLine(widths, room)
            val columns = Songbook.columns(widths.flatMap { it.chunked(perLine) }, perLine)
            if (columns.sum() <= room || size <= MIN_SCALE) return Grid(columns, bars, size)
            size -= 0.05f
        }
    }

    /** A section's name as it is drawn. */
    fun label(name: String): TextLayoutResult = measured(name.uppercase(), labelStyle)
    private fun labelWidth(name: String): Float = label(name).size.width.toFloat()

    fun measured(text: String, style: TextStyle): TextLayoutResult = measurer.measure(text, style, softWrap = false, maxLines = 1)

    /** Words beside the bars, wrapped within [width]. */
    fun wrapped(text: String, width: Int): TextLayoutResult = measurer.measure(text, wordsStyle, constraints = Constraints(maxWidth = width.coerceAtLeast(1)))

    /**
     * How a section is set: its bars' [grid] (none where its chords go over the words), the width its words have beside
     * them ([wordsRoom], 0 where they take what is left), and, when its only line stands beside its name ([isInline]),
     * the width that line has ([inlineRoom]).
     */
    class SectionSet(val grid: Grid?, val wordsRoom: Float, val isInline: Boolean, val inlineRoom: Float)

    /**
     * [section], named [name], set within [room]. [wordsRoom]: the words' column, the same throughout the chart, so the
     * bars start one under another (a tablet, paper); none: the bars stand at the line's end, the words before them.
     */
    fun section(
        layout: ChordChartLayout, section: SongbookSection, name: String?, room: Float, simple: Boolean, semitones: Int,
        heldBar: Int?, over: Boolean, wordsRoom: Float?
    ): SectionSet {
        val words = wordsRoom ?: 0f
        if (section.nameOnly || section.lines.isEmpty()) return SectionSet(null, words, false, 0f)
        val label = name?.let { labelWidth(it) } ?: 0f
        val alone = section.lines.singleOrNull()?.takeIf { it.lyrics.isEmpty() && name != null }
        if (over) {
            val beside = room - label - px(12f)
            return SectionSet(null, words, alone != null && alone.chords.size <= 8 && beside > room * 0.4f, beside)
        }
        val lines = section.lines.map { it.bars }
        fun grid(width: Float, scale: Float = 1f) = grid(layout, lines, width, simple, semitones, heldBar, scale)
        if (section.hasWords) {
            if (wordsRoom != null) return SectionSet(grid(room - wordsRoom), words, false, 0f)
            // The bars have a little over half the line; a bar wider than that by itself, up to two thirds
            val usual = grid(room * 0.56f)
            return SectionSet(if (usual.scale < 1f) grid(room * 0.68f) else usual, words, false, 0f)
        }
        val small = if (wordsRoom != null) 1f else 14f / 15f
        val count = lines.maxOf { it.size }
        if (alone != null && count <= 8) {
            val beside = if (wordsRoom != null) room - wordsRoom else room - label - px(10f)
            val set = grid(beside, small)
            if (set.scale >= small && set.perLine >= minOf(count, 4)) return SectionSet(set, words, true, beside)
        }
        val full = grid(room)
        val tight = if (full.perLine < minOf(count, 4)) grid(room, small) else full
        return SectionSet(if (tight.perLine > full.perLine) tight else full, words, false, 0f)
    }

    /**
     * One place of a line of bars, [width] wide, at [left], [top]: its bar line, and [bar]'s chords and dots (none: an
     * empty place); closed at its right edge when it [closes] the line. [lit]: the beat whose chord sounds; [held]: the
     * beat in hand, [typed] there (a field draws it).
     */
    fun DrawScope.drawBar(bar: SetBar?, left: Float, top: Float, width: Float, closes: Boolean, lit: Int? = null, held: Int? = null, typed: Boolean = false) {
        drawRect(colors.line, Offset(left, top), Size(barLine, lineHeight))
        if (closes) drawRect(colors.line, Offset(left + width, top), Size(barLine, lineHeight))
        bar ?: return
        val x = left + barLine / 2
        val mark = lit?.let { b -> bar.tokens.indices.lastOrNull { bar.tokens[it] is Songbook.Chord && bar.tokens[it].beat <= b } }
        for ((i, token) in bar.tokens.withIndex()) {
            val text = bar.texts[i]
            if (token.beat == held) drawHeld(Rect(x + bar.edges(i).start, top + lineHeight * 0.06f, x + bar.edges(i).endInclusive, top + lineHeight * 0.97f))
            if (text == null) {
                drawCircle(colors.dot, dotRadius, Offset(x + bar.xs[i] + dotWidth / 2, top + baseline - spPx(sizes.chord) * 0.28f))
                continue
            }
            if (i == mark) drawRect(colors.mark, Offset(x + bar.xs[i], top + baseline + px(3f)), Size(text.size.width.toFloat(), px(3f)))
            if (token.beat != held || !typed) drawText(text, topLeft = Offset(x + bar.xs[i], top + baseline - text.firstBaseline))
        }
    }

    /** The outline around the chord in hand. */
    private fun DrawScope.drawHeld(at: Rect) {
        val r = at.inflate(px(2f))
        drawRoundRect(colors.held, r.topLeft, r.size, CornerRadius(px(5f)))
        drawRoundRect(colors.edge, r.topLeft, r.size, CornerRadius(px(5f)), style = Stroke(px(2f)))
    }

    /** The baseline of a line of words (and its bars), from its top. */
    val firstBaseline: Float get() = baseline

    // -- Over the words ----------------------------------------------------------------------------------------------

    /** A line with its chords over the words, set within a width: its pieces' places and its height. */
    class SetLine(
        val pieces: List<Songbook.Piece>,
        val words: List<TextLayoutResult?>,
        val chords: List<TextLayoutResult?>,
        val flow: Songbook.Flow,
        /** Each row's top, and where its words start below it. */
        val tops: FloatArray,
        val wordTops: FloatArray,
        val height: Float,
        val width: Float
    ) {
        /** Where the chord [chord] of the line stands, or null. */
        fun chordAt(chord: Int): Rect? {
            val i = pieces.indexOfFirst { it.chord == chord }.takeIf { it >= 0 } ?: return null
            val text = chords[i] ?: return null
            val top = tops[flow.row[i]]
            return Rect(flow.x[i], top, flow.x[i] + text.size.width, top + text.size.height)
        }

        /** The chord standing near [at] (within [reach]), or null. */
        fun chordNear(at: Offset, reach: Float): Int? = pieces.mapNotNull { it.chord }
            .mapNotNull { c -> chordAt(c)?.let { c to it } }
            .filter { (_, r) -> r.inflate(reach).contains(at) && (at.y <= r.bottom + reach * 0.3f) }
            .minByOrNull { (_, r) -> kotlin.math.abs(r.center.x - at.x) }?.first
    }

    /** [line]'s words ([text], null: its chords alone) with its chords over them, within [room]. */
    fun over(layout: ChordChartLayout, line: SongbookLine, text: String?, room: Float, simple: Boolean, semitones: Int): SetLine {
        val alone = text.isNullOrEmpty()
        val pieces = if (alone) line.chords.indices.map { Songbook.Piece(it, "") }
            else Songbook.pieces(text!!, line.lyrics.firstOrNull()?.let { layout.lyrics[it].startMs } ?: line.startMs, sungUntil(layout, line), line.chords.map { it.ms })
        val words = pieces.map { p -> p.text.trimEnd().takeIf { it.isNotEmpty() }?.let { wordText(it) } }
        val chords = pieces.map { p ->
            p.chord?.let { c ->
                val change = line.chords[c]
                val fifths = change.cell?.let { layout.fifthsAt(it.bar) } ?: layout.chart.key.fifths
                chordText(if (change.chord < 0) null else ChordSymbols.parts(layout.chart.chords[change.chord], simple, semitones, fifths), over = true, alone = alone)
            }
        }
        val flow = Songbook.flow(pieces, { i -> (words[i]?.size?.width ?: 0) + if (pieces[i].text.endsWith(' ')) space else 0f },
            { i -> chords[i]!!.size.width.toFloat() }, px(if (alone) sizes.aloneGap else sizes.overPad), room)
        val tops = FloatArray(flow.rows)
        val wordTops = FloatArray(flow.rows)
        var y = 0f
        var width = 0f
        for (r in 0 until flow.rows) {
            tops[r] = y
            if (pieces.indices.any { flow.row[it] == r && chords[it] != null }) y += if (alone) aloneHeight else overChordHeight
            wordTops[r] = y
            if (pieces.indices.any { flow.row[it] == r && words[it] != null }) y += overWordsHeight
        }
        for (i in pieces.indices) width = maxOf(width, flow.x[i] + maxOf(words[i]?.size?.width ?: 0, chords[i]?.size?.width ?: 0))
        return SetLine(pieces, words, chords, flow, tops, wordTops, maxOf(y, if (alone) aloneHeight else overWordsHeight), width)
    }

    /** When the words of [line] are sung out: their own end where the captions say, else the line's. */
    private fun sungUntil(layout: ChordChartLayout, line: SongbookLine): Long {
        val lyric = line.lyrics.firstOrNull()?.let { layout.lyrics[it] } ?: return line.endMs
        return (lyric.endMs ?: line.endMs).coerceIn(minOf(lyric.startMs + 1, line.endMs), maxOf(line.endMs, lyric.startMs + 1))
    }

    /** [line] at [at]: [lit] the chord sounding, [held] the one in hand ([typed]: a field draws it), [dotted] under words that can be edited. */
    fun DrawScope.drawOver(line: SetLine, at: Offset, lit: Int = -1, held: Int = -1, typed: Boolean = false, dotted: Boolean = false) {
        for ((i, piece) in line.pieces.withIndex()) {
            val row = line.flow.row[i]
            val x = at.x + line.flow.x[i]
            line.chords[i]?.let { text ->
                val top = at.y + line.tops[row]
                if (piece.chord == held) drawHeld(Rect(x, top + text.size.height * 0.02f, x + text.size.width, top + text.size.height * 0.98f))
                if (piece.chord == lit) drawRect(colors.mark, Offset(x, top + text.firstBaseline + px(1.5f)), Size(text.size.width.toFloat(), px(3f)))
                if (piece.chord != held || !typed) drawText(text, topLeft = Offset(x, top))
            }
            line.words[i]?.let { text ->
                val top = at.y + line.wordTops[row]
                drawText(text, topLeft = Offset(x, top))
                if (dotted) drawDots(x, x + text.size.width, top + text.firstBaseline + px(4f))
            }
        }
    }

    /** The dotted line under words that can be edited. */
    fun DrawScope.drawDots(from: Float, to: Float, y: Float) {
        var x = from + px(0.75f)
        while (x < to) {
            drawCircle(colors.line, px(0.75f), Offset(x, y))
            x += px(3f)
        }
    }

    companion object {
        /** A chord set in a bar too wide for its room by itself is no smaller than this. */
        private const val MIN_SCALE = 0.5f
    }
}
