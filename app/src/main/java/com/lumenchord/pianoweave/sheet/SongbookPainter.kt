package com.lumenchord.pianoweave.sheet

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.lumenchord.pianoweave.ui.theme.DisplayFontFamily
import com.lumenchord.pianoweave.ui.theme.LetterFontFamily
import com.lumenchord.pianoweave.billing.APP_LOCALE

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
    val overChord: Float, val overChordLine: Float, val overWordsLine: Float,
    val label: Float, val labelLine: Float,
    val dot: Float, val pad: Float, val gap: Float, val overPad: Float, val aloneGap: Float,
    val margin: Float, val sectionGap: Float, val rowGap: Float, val bleed: Float,
    /** Between the words and the column of bars. */
    val wordsGap: Float,
    val boxSide: Float, val boxTop: Float, val boxBottom: Float, val boxRadius: Float,
    /** A song without words: its chords, their line, the space between its lines and sections, and before a bar's first chord. */
    val plainChord: Float, val plainLine: Float, val plainGap: Float, val plainSectionGap: Float, val plainLead: Float,
    /** The least room for a beat where bars are equally wide. */
    val evenBeat: Float = dot * 1.2f
) {
    companion object {
        val PHONE = SongbookSizes(15f, 22f, 15f, 14f, 16f, 22f, 12f, 16f, 13f, 8f, 9f, 10f, 14f, 20f, 14f, 2f, 8f, 10f, 12f, 8f, 10f, 12f, 17f, 30f, 6f, 18f, 10f)
        val TABLET = SongbookSizes(18f, 27f, 18f, 16f, 19f, 26f, 14f, 20f, 15f, 10f, 10f, 12f, 16f, 56f, 20f, 2f, 12f, 14f, 16f, 10f, 12f, 14f, 18f, 34f, 6f, 26f, 10f)
        /** A tablet on its side, chords over words in two columns: larger, as there is more of it. */
        val TABLET_WIDE = SongbookSizes(21f, 31f, 18f, 18f, 22f, 31f, 14f, 20f, 15f, 10f, 10f, 12f, 18f, 56f, 26f, 5f, 12f, 14f, 16f, 10f, 12f, 14f, 18f, 34f, 6f, 26f, 10f)
        val PAPER = SongbookSizes(11.5f, 16.5f, 11.5f, 11f, 13.5f, 15.5f, 9.5f, 13f, 9f, 6f, 9f, 9f, 11f, 45f, 13f, 2f, 5f, 11f, 9f, 6f, 8f, 8f, 12f, 17f, 3f, 14f, 6f,
            // Four bars of five beats still stand in half a page, as four of any fewer do
            evenBeat = 9f)

    }

    /** With the lines and sections closer together ([part] of the space), the type as large. */
    fun closer(part: Float) = SongbookSizes(words, wordsLine * part, chord, overChord, overChordLine * (1 + part) / 2, overWordsLine * part, label, labelLine, dot, pad, gap, overPad, aloneGap,
        margin, sectionGap * part * part, rowGap, bleed, wordsGap, boxSide, boxTop * part, boxBottom * part, boxRadius,
        plainChord, plainLine * part, plainGap * part, plainSectionGap * part, plainLead, evenBeat)

    /** With the words and the chords over them [part] as large ([Songbook.columnType]); the sections' names stay. */
    fun smaller(part: Float) = if (part == 1f) this else SongbookSizes(words * part, wordsLine * part, chord * part, overChord * part, overChordLine * part, overWordsLine * part, label, labelLine, dot, pad, gap, overPad, aloneGap,
        margin, sectionGap, rowGap, bleed, wordsGap, boxSide, boxTop, boxBottom, boxRadius, plainChord, plainLine, plainGap, plainSectionGap, plainLead, evenBeat)
}

/** How a chord is set: in bars beside the words, over them (and in the rows without words among them), or in a song without any. */
enum class ChordType { BARS, OVER, PLAIN }

/**
 * Sets and draws the lines of a songbook chart ([Songbook]), the same for the chord view, the settings' preview and the
 * PDF: bars beside the words ([slotGrid]) or across the whole width ([evenGrid]), both by [drawBar], and chords over words
 * or in columns of their own ([over], [drawOver]). What it measures is kept,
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

    /** Words that take two lines are broken evenly: no word is left alone on the second. */
    val wordsStyle = TextStyle(lineBreak = LineBreak.Heading, fontFamily = LetterFontFamily, fontSize = sizes.words.sp, lineHeight = sizes.wordsLine.sp, color = colors.words, lineHeightStyle = centred)
    val overWordsStyle = wordsStyle.copy(lineHeight = sizes.overWordsLine.sp)
    val labelStyle = TextStyle(fontFamily = DisplayFontFamily, fontWeight = FontWeight.Black, fontSize = sizes.label.sp, lineHeight = sizes.labelLine.sp,
        letterSpacing = 0.09.em, color = colors.label, lineHeightStyle = centred)

    fun px(dp: Float): Float = with(density) { dp.dp.toPx() }
    private fun spPx(sp: Float): Float = with(density) { sp.sp.toPx() }

    /** A line's height: of words beside bars, and of the bars. */
    val lineHeight = spPx(sizes.wordsLine)
    private val overWordsHeight = spPx(sizes.overWordsLine)
    val barLine = px(1.5f)
    /** A dot's room grows with the text, never under its 13 dp. */
    private val dotWidth = px(sizes.dot) * density.fontScale.coerceIn(1f, 1.6f)
    private val dotRadius = px(1.2f) * density.fontScale.coerceIn(1f, 1.4f)
    private val baseline = measurer.measure("x", wordsStyle).firstBaseline
    /** What a chord keeps clear before whatever follows it, in the even grid and in columns. */
    private val clear = px(9f) * density.fontScale.coerceIn(1f, 1.3f)
    private val space = measurer.measure("a a", wordsStyle).size.width - measurer.measure("aa", wordsStyle).size.width.toFloat()

    /** Nothing is set smaller than this: [MIN_SCALE], and in large type, which starts larger, as small as that is there. */
    private val leastScale = MIN_SCALE / density.fontScale.coerceIn(1f, 1.5f)

    private val chordTexts = HashMap<String, TextLayoutResult>()
    private val chordBaselines = HashMap<ChordType, Float>()
    private val wordTexts = HashMap<String, TextLayoutResult>()

    private fun chordLine(type: ChordType): Float = when (type) {
        ChordType.BARS -> sizes.wordsLine
        ChordType.OVER -> sizes.overChordLine
        ChordType.PLAIN -> sizes.plainLine
    }

    /** A chord's style at [scale] of its [type]'s size. */
    fun chordStyle(type: ChordType, scale: Float = 1f) = TextStyle(
        fontFamily = DisplayFontFamily, fontWeight = FontWeight.Black, color = colors.chord, lineHeightStyle = centred,
        fontSize = ((if (type == ChordType.BARS) sizes.chord else if (type == ChordType.PLAIN) sizes.plainChord else sizes.overChord) * scale).sp,
        lineHeight = chordLine(type).sp
    )

    /** A chord as set; [meter] before it, small, where its bar says its metre. */
    private fun chordText(parts: ChordSymbols.Parts?, type: ChordType, scale: Float = 1f, meter: Pair<Int, Int>? = null): TextLayoutResult =
        chordTexts.getOrPut("${parts ?: ""}|$scale|$type|${meter ?: ""}") {
            val style = chordStyle(type, scale)
            if (meter != null) measurer.measure(buildAnnotatedString {
                withStyle(SpanStyle(fontSize = style.fontSize * 0.72f, fontWeight = FontWeight.Bold, color = colors.label)) { append("${meter.first}/${meter.second}\u2002") }
                if (parts != null) append(ChordTypeset.annotated(parts, style.fontSize))
                else withStyle(SpanStyle(fontSize = style.fontSize * 0.8f, fontWeight = FontWeight.Medium, color = colors.quiet)) { append(noChord) }
            }, style, softWrap = false, maxLines = 1)
            else if (parts != null) measurer.measure(ChordTypeset.annotated(parts, style.fontSize), style, softWrap = false, maxLines = 1)
            else measurer.measure(noChord, style.copy(fontSize = style.fontSize * 0.8f, fontWeight = FontWeight.Medium, color = colors.quiet), softWrap = false, maxLines = 1)
        }

    private fun wordText(text: String) = wordTexts.getOrPut(text) { measurer.measure(text, overWordsStyle, softWrap = false, maxLines = 1) }

    // -- Beside the words --------------------------------------------------------------------------------------------

    /** A bar set: what stands on its beats, each one's left edge, and the width it needs. */
    class SetBar(
        val index: Int, val tokens: List<Songbook.Token>, val texts: List<TextLayoutResult?>, val xs: FloatArray, val width: Float, private val dot: Float,
        /** A bar too wide for its room is set smaller. */
        val scale: Float = 1f,
        /** Dots a chord before them leaves no room for aren't shown; where each beat's room starts, where they have columns. */
        val shown: BooleanArray? = null, private val columns: FloatArray? = null
    ) {
        fun edges(i: Int): ClosedFloatingPointRange<Float> = xs[i]..xs[i] + (texts[i]?.size?.width?.toFloat() ?: dot)

        /** The beat at [x]: the token nearest; past a chord held the whole bar, the beats it holds. */
        fun beatAt(x: Float, beats: Int): Int {
            if (columns != null) {
                tokens.indices.firstOrNull { texts[it] != null && x in edges(it) }?.let { return tokens[it].beat }
                return columns.indices.lastOrNull { columns[it] <= x }?.coerceIn(0, beats - 1) ?: 0
            }
            if (tokens.size == 1 && beats > 1 && x > edges(0).endInclusive + dot * 0.4f) {
                return (1 + ((x - edges(0).endInclusive) / dot).toInt()).coerceAtMost(beats - 1)
            }
            val i = tokens.indices.minByOrNull { k -> edges(k).let { e -> if (x < e.start) e.start - x else if (x > e.endInclusive) x - e.endInclusive else 0f } } ?: return 0
            return tokens[i].beat
        }
    }

    /**
     * A song's bars ([bars]) in their column ([Songbook.Slots]), all of one width: beside the words, or a whole line's equal bars
     * ([isEven], every beat in its column). A line ends with its last bar. Its chords are of [type], in rows
     * [lineHeight] high and [rowGap] apart.
     */
    class Grid(
        val slots: Songbook.Slots, val bars: Map<Int, SetBar>,
        val type: ChordType, val lineHeight: Float, val rowGap: Float, val baseline: Float, val isEven: Boolean
    ) {
        /** How wide every bar is. */
        val width: Float get() = slots.width
        /** The rows a line of [line]'s bars takes. */
        fun rows(line: List<Int>): List<List<Int>> = slots.rows(line.size).map { r -> line.subList(r.first, r.last + 1) }
        fun height(line: List<Int>): Float = rows(line).size.let { it * lineHeight + (it - 1) * rowGap }
    }

    /** Bar [index] with its tokens one after another, set smaller (to [least] of its size) where it is wider than [room]. */
    private fun setBar(layout: ChordChartLayout, index: Int, simple: Boolean, semitones: Int, everyBeat: Boolean, type: ChordType, room: Float, least: Float = leastScale): SetBar {
        val bar = layout.bars[index]
        val tokens = Songbook.tokens(bar.cells, everyBeat)
        val named = tokens.filterIsInstance<Songbook.Chord>()
        var scale = 1f
        while (true) {
            val texts = tokens.map { t -> (t as? Songbook.Chord)?.let { chordText(layout.cellParts(it.value, bar.index, simple, semitones), type, scale, bar.meter.takeIf { _ -> t.beat == 0 && bar.showsMeter }) } }
            val tight = if (scale < 1f) 0.8f else 1f
            val (xs, width) = Songbook.place(tokens, { c -> texts[tokens.indexOf(c)]!!.size.width.toFloat() }, dotWidth * tight, maxOf(px(sizes.gap) * tight, px(LEAST_GAP)), 0f, px(sizes.pad) * tight)
            if (width <= room || scale <= least + 0.01f) return SetBar(index, tokens, texts, xs, width, dotWidth * tight, scale)
            if (least <= MIN_SCALE && scale <= SMALL_SCALE && named.size < tokens.size) {
                // Too much for its room (many beats, or very large type): the chords without the dots between them
                val (at, end) = Songbook.place(named, { c -> texts[tokens.indexOf(c)]!!.size.width.toFloat() }, 0f, px(LEAST_GAP), 0f, px(sizes.pad) * tight)
                val places = FloatArray(tokens.size)
                for ((i, t) in tokens.withIndex()) places[i] = named.indexOf(t).let { if (it >= 0) at[it] else if (i > 0) places[i - 1] + (texts[i - 1]?.size?.width ?: 0) else 0f }
                if (end <= room || scale - 0.05f <= least + 0.01f) return SetBar(index, tokens, texts, places, end, dotWidth * tight, scale, BooleanArray(tokens.size) { texts[it] != null })
            }
            scale -= 0.05f
        }
    }

    /**
     * The song's bars of [lines] in one column within [room], all equally wide ([Songbook.slots]): a bar that needs more
     * has its own chords set smaller; in all they take [fill] at least. The bar in hand ([heldBar]) shows all its beats, in the same room.
     */
    fun slotGrid(layout: ChordChartLayout, lines: List<List<Int>>, room: Float, simple: Boolean, semitones: Int, heldBar: Int?, type: ChordType = ChordType.BARS, fill: Float = 0f): Grid {
        fun set(bar: Int, room: Float, least: Float = leastScale) = setBar(layout, bar, simple, semitones, bar == heldBar && least == leastScale, type, room, least)
        val all = lines.flatten().distinct()
        val slots = Songbook.slots(lines.map { it.size }, all.map { set(it, Float.MAX_VALUE, 1f).width }, all.map { set(it, 0f, SMALL_SCALE).width }, room).let { Songbook.Slots(maxOf(it.width, fill / it.count), it.count) }
        val line = measured("x", chordStyle(type))
        return Grid(slots, all.associateWith { spread(set(it, slots.width), slots.width, layout.bars[it]) }, type, spPx(chordLine(type)), px(sizes.rowGap), line.firstBaseline, isEven = false)
    }

    /** [bar] with its beats an equal way apart across [width], where everything on them has room so; else as it was. */
    private fun spread(bar: SetBar, width: Float, of: ChordChartLayout.Bar): SetBar {
        if (bar.tokens.size < 2 || bar.shown != null) return bar
        val pad = px(sizes.pad)
        val even = Songbook.evenBar(bar.tokens, { bar.texts[it]!!.size.width.toFloat() }, width, pad, px(LEAST_GAP)) { of.part(bar.tokens[it].beat) }
        if (even.end + px(4f) > width || even.shown.any { !it }) return bar
        val xs = FloatArray(even.xs.size) { if (bar.texts[it] != null) even.xs[it] else even.xs[it] + dotRadius - dotWidth / 2 }
        return SetBar(bar.index, bar.tokens, bar.texts, xs, width, dotWidth, bar.scale, null, columns(of, width, pad))
    }

    /** Where the room of each cell of [bar], [width] wide after [lead], starts. */
    private fun columns(bar: ChordChartLayout.Bar, width: Float, lead: Float) = FloatArray(bar.cells.size) { if (it == 0) 0f else lead * 0.5f + (width - lead) * bar.part(it) }

    /**
     * [bars], all a song has without words, as equal bars across [room]: ([isWide]) eight, four, two or one to a line throughout, as its
     * bars allow ([Songbook.evenPerLine]), every chord on its beat's column. A few bars busier than the rest have their
     * chords set a little smaller, as does one too wide even for a line.
     */
    fun evenGrid(layout: ChordChartLayout, bars: List<Int>, room: Float, simple: Boolean, semitones: Int, heldBar: Int? = null, isWide: Boolean = false, type: ChordType = ChordType.PLAIN): Grid {
        val lead = px(sizes.plainLead)
        val across = room - barLine
        val leastBeat = px(sizes.evenBeat) * density.fontScale.coerceIn(1f, 1.6f)
        val tokens = bars.associateWith { Songbook.tokens(layout.bars[it].cells, everyBeat = it == heldBar) }
        val most = bars.maxOfOrNull { layout.bars[it].beats } ?: 1
        fun texts(bar: Int, scale: Float) = tokens.getValue(bar).map { (it as? Songbook.Chord)?.let { c -> chordText(layout.cellParts(c.value, bar, simple, semitones), type, scale, layout.bars[bar].let { b -> b.meter.takeIf { c.beat == 0 && b.showsMeter } }) } }
        fun set(bar: Int, width: Float, scale: Float) = texts(bar, scale).let { t -> Songbook.evenBar(tokens.getValue(bar), { t[it]!!.size.width.toFloat() }, width, lead, clear * minOf(1f, scale * scale)) { layout.bars[bar].part(tokens.getValue(bar)[it].beat) } }
        fun fits(bar: Int, width: Float, scale: Float) = set(bar, width, scale).end + clear * scale <= width
        fun fits(perLine: Int): Boolean = (across / perLine).let { w ->
            if ((w - lead) / most < leastBeat) return false
            val busy = tokens.keys.filter { !fits(it, w, 1f) }
            busy.size * 5 <= tokens.size && busy.all { fits(it, w, SMALL_SCALE) }
        }
        val perLine = if (isWide && bars.size > 4 && fits(8)) 8 else Songbook.evenPerLine(::fits)
        val width = across / perLine
        val sets = tokens.mapValues { (b, t) ->
            var scale = 1f
            while (scale > leastScale + 0.01f && !fits(b, width, scale)) scale -= 0.05f
            val even = set(b, width, scale)
            // A dot's place is its middle
            val xs = FloatArray(t.size) { if (t[it] is Songbook.Chord) even.xs[it] else even.xs[it] + dotRadius - dotWidth / 2 }
            SetBar(b, t, texts(b, scale), xs, width, dotWidth, scale, even.shown, columns(layout.bars[b], width, lead))
        }
        return Grid(Songbook.Slots(width, perLine), sets, type, spPx(chordLine(type)), px(sizes.plainGap), measured("x", chordStyle(type)).firstBaseline, isEven = true)
    }

    /** A section's name as it is drawn. */
    fun label(name: String): TextLayoutResult = measured(name.uppercase(APP_LOCALE), labelStyle)
    private fun labelWidth(name: String): Float = label(name).size.width.toFloat()

    fun measured(text: String, style: TextStyle): TextLayoutResult = measurer.measure(text, style, softWrap = false, maxLines = 1)

    /** Words beside the bars, wrapped within [width]. */
    fun wrapped(text: String, width: Int): TextLayoutResult = measurer.measure(text, wordsStyle, constraints = Constraints(maxWidth = width.coerceAtLeast(1)))

    /**
     * How a whole song is set: its bars' [grid] (none where its chords are written without bars), which starts [wordsRoom] in, past the words' column
     * (0 where the chords go over the words, [over], or the song shows none, [plain]).
     */
    class SongSet(val grid: Grid?, val wordsRoom: Float, val over: Boolean, val plain: Boolean,
        /** Equal bars over the whole width, for the longer stretches without words of a song that has some. */
        private val bare: Grid? = null
    ) {
        /** Whether [line] is written in equal bars across the whole width, among others with words. */
        fun isBare(line: SongbookLine): Boolean = bare != null && line.inBars
        /** The bars [line] is drawn in; null where its chords are written without bars. */
        fun gridOf(line: SongbookLine): Grid? = if (isBare(line)) bare else if (over && !plain) null else grid.takeIf { line.bars.isNotEmpty() }
        /** [line]'s bars by row, where it is [SongbookPlan.isLong] and so written in bars; else null. */
        internal fun bareRows(line: SongbookLine): List<List<Int>>? = bare?.takeIf { SongbookPlan.isLong(line) }?.rows(line.bars)
    }

    /**
     * [sections] set within [room]. Beside words, one column of bars for the whole song: as narrow as its bars allow,
     * the words keeping two fifths at least; after the words, past the middle, the bars as wide as the rest; or ([atEnd]) at
     * the lines' end. [isWide]: a screen on its side, where a song without words has up to eight bars to a line.
     */
    fun song(layout: ChordChartLayout, sections: List<SongbookSection>, room: Float, simple: Boolean, semitones: Int, heldBar: Int?, over: Boolean, atEnd: Boolean, isWide: Boolean = false): SongSet {
        val plain = sections.none { it.hasWords }
        val lines = sections.flatMap { it.lines }
        if (!layout.chart.metered) return SongSet(null, 0f, true, plain)
        if (plain) return SongSet(evenGrid(layout, lines.flatMap { it.bars }.distinct(), room, simple, semitones, heldBar, isWide), 0f, over, true)
        val long = lines.filter(SongbookPlan::isLong).flatMap { it.bars }.distinct()
        val bare = if (long.isEmpty()) null else evenGrid(layout, long, room, simple, semitones, heldBar, isWide || !over, ChordType.BARS)
        if (over) return SongSet(null, 0f, true, false, bare)
        val gap = px(sizes.wordsGap)
        val texts = lines.flatMap { it.lyrics }.distinct().map { layout.lyrics[it].text }
        val longest = texts.maxOfOrNull { measured(it, wordsStyle).size.width } ?: 0
        // In very large type a long word may need more than that: the bars then leave it, down to two fifths themselves
        val word = if (longest + gap <= room * 0.4f) 0f else texts.flatMap { it.split(' ') }.distinct().map { measured(it, wordsStyle).size.width + gap + 1f }.filter { it <= room * 0.6f }.maxOrNull() ?: 0f
        val barsRoom = minOf(room * 0.6f, maxOf(room - word, room * 0.4f)) - barLine
        val grid = slotGrid(layout, lines.map { it.bars }, barsRoom, simple, semitones, heldBar)
        val most = room - grid.slots.room - barLine
        if (atEnd) return SongSet(grid, most, false, false, bare)
        // With rows of equal bars across the width among them, half of it each: the column then goes on under their second half
        val words = maxOf(longest + gap + 1f, room * (if (isWide && bare == null) 0.57f else 0.5f)).coerceAtMost(most)
        return SongSet(slotGrid(layout, lines.map { it.bars }, barsRoom, simple, semitones, heldBar, fill = room - words - barLine), words, false, false, bare)
    }

    /**
     * Whether [section] starts without words, and so on its name's line: its first bars in the song's column of bars, or
     * their chords right after the name; [inlineRoom] is the width that has.
     */
    class SectionSet(val isInline: Boolean, val inlineRoom: Float)

    fun section(layout: ChordChartLayout, section: SongbookSection, name: String?, song: SongSet, room: Float, simple: Boolean, semitones: Int): SectionSet {
        if (section.nameOnly || section.lines.isEmpty() || song.plain || song.bareRows(section.lines.first()) != null || section.lines.first().lyrics.isNotEmpty() || name == null) return SectionSet(false, 0f)
        val label = labelWidth(name)
        if (!song.over) return SectionSet(song.grid != null && label + px(8f) <= song.wordsRoom, room - song.wordsRoom)
        val beside = room - label - px(AFTER_NAME) - 1f
        val first = section.lines.first().chords.firstOrNull() ?: return SectionSet(false, 0f)
        return SectionSet(chordText(layout, first, simple, semitones, ChordType.OVER).size.width <= beside, beside)
    }

    /**
     * [section]'s rows as drawn, the first on its name's line where [set] says so: each line with words, the others row
     * by row: of bars, or, among words that chords stand over, of chords alone.
     */
    fun rows(layout: ChordChartLayout, section: SongbookSection, song: SongSet, set: SectionSet, room: Float, simple: Boolean, semitones: Int): List<SongbookLine> {
        if (section.nameOnly) return emptyList()
        if (!song.over || song.plain) return section.lines.flatMap { line ->
            val bare = song.bareRows(line)
            SongbookPlan.rows(layout, line, inBars = bare != null) { bars -> bare ?: song.grid!!.rows(bars) }
        }
        return section.lines.flatMapIndexed { i, line ->
            val bare = song.bareRows(line)
            if (line.lyrics.isNotEmpty()) listOf(line)
            else if (bare != null) SongbookPlan.rows(layout, line, inBars = true) { bare }
            else SongbookPlan.rows(line, Songbook.chordRows(line.chords.map { chordText(layout, it, simple, semitones, ChordType.OVER).size.width.toFloat() },
                px(sizes.aloneGap), if (i == 0 && set.isInline) set.inlineRoom else room, room))
        }
    }

    /**
     * One bar of a line of [grid], [width] wide, at [left], [top]: its bar line, its chords and dots; closed at its right
     * edge when it [closes] the line. [lit]: the beat whose chord sounds; [held]: the
     * beat in hand, [typed] there (a field draws it). In the even grid the bar playing has the band.
     */
    fun DrawScope.drawBar(grid: Grid, bar: SetBar, left: Float, top: Float, width: Float, closes: Boolean, lit: Int? = null, held: Int? = null, typed: Boolean = false) {
        val high = grid.lineHeight
        if (grid.isEven && lit != null) drawRect(colors.band, Offset(left, top), Size(width, high))
        drawRect(colors.line, Offset(left, top), Size(barLine, high))
        if (closes) drawRect(colors.line, Offset(left + width, top), Size(barLine, high))
        val x = left + barLine / 2
        val base = top + grid.baseline
        bar.tokens.indexOfFirst { it.beat == held }.takeIf { it >= 0 && held != null }?.let { i ->
            drawHeld(Rect(x + bar.edges(i).start, top + high * 0.06f, x + bar.edges(i).endInclusive, top + high * 0.97f))
        }
        val mark = lit?.let { b -> bar.tokens.indices.lastOrNull { bar.tokens[it] is Songbook.Chord && bar.tokens[it].beat <= b } }
        for ((i, token) in bar.tokens.withIndex()) {
            val text = bar.texts[i]
            if (text == null) {
                if (bar.shown?.get(i) != false) drawCircle(colors.dot, dotRadius, Offset(x + bar.xs[i] + dotWidth / 2, base - spPx(sizes.chord) * 0.28f))
                continue
            }
            if (i == mark) drawRect(colors.mark, Offset(x + bar.xs[i], base + px(3f)), Size(text.size.width.toFloat(), px(3f)))
            if (token.beat != held || !typed) drawText(text, topLeft = Offset(x + bar.xs[i], base - text.firstBaseline))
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

    /** A line with its chords over the words, set within a width: where they stand and its height. */
    class SetLine(
        val words: List<TextLayoutResult?>,
        val chords: List<TextLayoutResult>,
        val flow: Songbook.Flow,
        /** Each row's top, and where its words start below it. */
        val tops: FloatArray,
        val wordTops: FloatArray,
        val height: Float,
        val width: Float,
        /** How its chords are set, and their line's baseline from its top (a raised quality moves a text's own). */
        val type: ChordType,
        val baseline: Float
    ) {
        /** Where the chord [chord] of the line stands, or null. */
        fun chordAt(chord: Int): Rect? {
            val text = chords.getOrNull(chord) ?: return null
            val top = tops[flow.chordRow[chord]] + baseline - text.firstBaseline
            return Rect(flow.chordX[chord], top, flow.chordX[chord] + text.size.width, top + text.size.height)
        }

        /** The chord standing near [at] (within [reach]), or null. */
        fun chordNear(at: Offset, reach: Float): Int? = chords.indices
            .mapNotNull { c -> chordAt(c)?.let { c to it } }
            .filter { (_, r) -> r.inflate(reach).contains(at) && (at.y <= r.bottom + reach * 0.3f) }
            .minByOrNull { (_, r) -> kotlin.math.abs(r.center.x - at.x) }?.first
    }

    /** [change]'s chord as written over the words or in a row of chords. */
    private fun chordText(layout: ChordChartLayout, change: SongbookLine.Change, simple: Boolean, semitones: Int, type: ChordType): TextLayoutResult {
        val fifths = change.cell?.let { layout.fifthsAt(it.bar) } ?: layout.chart.key.fifths
        return chordText(if (change.chord < 0) null else ChordSymbols.parts(layout.chart.chords[change.chord], simple, semitones, fifths), type,
            meter = change.cell?.takeIf { it.beat == 0 }?.let { layout.bars[it.bar] }?.takeIf { it.showsMeter }?.meter)
    }

    /**
     * [line]'s words ([text], null: its chords alone) with its chords over them, within [room]. Alone, they follow one
     * another, set as those over the words; [plain]: in a song without words, in four columns and larger type.
     */
    fun over(layout: ChordChartLayout, line: SongbookLine, text: String?, room: Float, simple: Boolean, semitones: Int, plain: Boolean = false): SetLine {
        val alone = text.isNullOrBlank()
        val type = if (plain) ChordType.PLAIN else ChordType.OVER
        val chords = line.chords.map { chordText(layout, it, simple, semitones, type) }
        fun wide(c: Int) = chords[c].size.width.toFloat()
        val words = if (alone) emptyList() else Songbook.words(text!!, line.lyrics.firstOrNull()?.let { layout.lyrics[it].startMs } ?: line.startMs, line.lyrics.firstOrNull()?.let { SongbookPlan.sungUntil(layout.lyrics[it], line.endMs) } ?: line.endMs, line.chords.map { it.ms })
            .let { all -> Songbook.within(all, { wordText(it).size.width.toFloat() }, ::wide, px(sizes.overPad), room) }
        val texts = words.map { w -> w.text.trimEnd().takeIf { it.isNotEmpty() }?.let { wordText(it) } }
        // Words read from the right: set as the others, measured from their right, and then the line turned over
        val isRtl = !alone && Songbook.isRtl(text!!)
        val flow = when {
            plain && alone -> Songbook.fourColumns(chords.indices.map(::wide), room, clear)
            alone -> {
                val rows = Songbook.chordRows(chords.indices.map(::wide), px(sizes.aloneGap), room, room)
                val x = FloatArray(chords.size)
                for (r in rows) for (c in r) if (c > r.first) x[c] = x[c - 1] + wide(c - 1) + px(sizes.aloneGap)
                Songbook.Flow(IntArray(0), FloatArray(0), IntArray(chords.size) { c -> rows.indexOfFirst { c in it } }, x, rows.size)
            }
            else -> Songbook.balancedFlow(words, { w, spaced -> (texts[w]?.size?.width ?: 0) + if (spaced && words[w].text.endsWith(' ')) space else 0f },
                { w, letter -> if (letter == 0) 0f else texts[w]!!.getHorizontalPosition(letter, true).let { if (isRtl) texts[w]!!.size.width - it else it } }, ::wide, px(sizes.overPad), room)
        }
        val chordHeight = spPx(chordLine(type))
        val tops = FloatArray(flow.rows)
        val wordTops = FloatArray(flow.rows)
        var y = 0f
        for (r in 0 until flow.rows) {
            tops[r] = y
            if (r in flow.chordRow) y += chordHeight
            wordTops[r] = y
            if (texts.indices.any { flow.wordRow[it] == r && texts[it] != null }) y += overWordsHeight
        }
        val width = maxOf(texts.indices.maxOfOrNull { flow.wordX[it] + (texts[it]?.size?.width ?: 0) } ?: 0f, chords.indices.maxOfOrNull { flow.chordX[it] + wide(it) } ?: 0f)
        if (isRtl) {
            for (i in texts.indices) flow.wordX[i] = width - flow.wordX[i] - (texts[i]?.size?.width ?: 0)
            for (i in chords.indices) flow.chordX[i] = width - flow.chordX[i] - wide(i)
        }
        return SetLine(texts, chords, flow, tops, wordTops, maxOf(y, if (alone) chordHeight else overWordsHeight), width, type, chordBaselines.getOrPut(type) { measurer.measure("A", chordStyle(type)).firstBaseline })
    }

    /** How wide each line of [sections] is in one row, its chords over its words (a row of four chords, in a song without any). */
    fun lineWidths(layout: ChordChartLayout, sections: List<SongbookSection>, simple: Boolean, semitones: Int): List<Float> {
        val lines = sections.filter { !it.nameOnly }.flatMap { it.lines }
        val sung = lines.filter { it.lyrics.isNotEmpty() }
        return if (sung.isEmpty()) lines.flatMap { l -> l.chords.map { chordText(layout, it, simple, semitones, ChordType.PLAIN).size.width + clear } }.maxOrNull()?.let { listOf(it * 4) }.orEmpty()
            else sung.map { over(layout, it, layout.lyrics[it.lyrics.first()].text, 1e6f, simple, semitones).width }
    }

    /** About how high [sections] stand in one column [room] wide, the chords over the words. */
    fun heightOver(layout: ChordChartLayout, sections: List<SongbookSection>, room: Float, simple: Boolean, semitones: Int): Float =
        sections.sumOf { s ->
            val lines = if (s.nameOnly) emptyList() else s.lines
            (px(sizes.sectionGap + sizes.boxTop) + spPx(sizes.labelLine) + lines.sumOf { l ->
                (over(layout, l, l.lyrics.firstOrNull()?.let { layout.lyrics[it].text }, room, simple, semitones).height + px(sizes.rowGap + 3f)).toDouble()
            }.toFloat()).toDouble()
        }.toFloat()

    /**
     * How large the type is for [sections] to go in two columns of [half] (as [Songbook.columnType]), null: in one. In a
     * song without words, four bars are to fit a column.
     */
    fun columnType(layout: ChordChartLayout, sections: List<SongbookSection>, half: Float, simple: Boolean, semitones: Int): Float? =
        if (layout.chart.metered && sections.none { it.hasWords }) 1f.takeIf { evenGrid(layout, sections.flatMap { s -> s.lines.flatMap { it.bars } }.distinct(), half, simple, semitones).slots.count >= 4 }
        else Songbook.columnType(lineWidths(layout, sections, simple, semitones), half)

    /** [line] at [at]: [lit] the chord sounding, [held] the one in hand ([typed]: a field draws it), [dotted] under words that can be edited. */
    fun DrawScope.drawOver(line: SetLine, at: Offset, lit: Int = -1, held: Int = -1, typed: Boolean = false, dotted: Boolean = false) {
        for ((i, text) in line.chords.withIndex()) {
            val x = at.x + line.flow.chordX[i]
            val top = at.y + line.tops[line.flow.chordRow[i]] + line.baseline - text.firstBaseline
            if (i == held) drawHeld(Rect(x, top + text.size.height * 0.02f, x + text.size.width, top + text.size.height * 0.98f))
            if (i == lit) drawRect(colors.mark, Offset(x, top + text.firstBaseline + px(1.5f)), Size(text.size.width.toFloat(), px(3f)))
            if (i != held || !typed) drawText(text, topLeft = Offset(x, top))
        }
        for ((i, text) in line.words.withIndex()) {
            if (text == null) continue
            val x = at.x + line.flow.wordX[i]
            val top = at.y + line.wordTops[line.flow.wordRow[i]]
            drawText(text, topLeft = Offset(x, top))
            if (dotted) drawDots(x, x + text.size.width, top + text.firstBaseline + px(4f))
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
        private const val MIN_SCALE = 0.4f
        /** Between two chords, however small they are set, in dp. */
        private const val LEAST_GAP = 9f
        /** Nor than this where two bars stand in a row: else the song has one to a row. */
        private const val SMALL_SCALE = 0.75f

        /** Between a section's name and the chords beside it, in dp. */
        const val AFTER_NAME = 14f
    }
}
