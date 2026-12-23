package com.lumenchord.pianoweave.sheet

import android.content.Context
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.billing.APP_LOCALE

/**
 * A chord chart on paper, laid out as a tablet shows it ([SongbookPlan], [SongbookPainter]) whatever device makes it:
 * the header ([PdfHeader]), then each section's lines, the chords beside the words in one column of bars, or over the
 * words ([ChordPosition]) in two columns, as a songbook's page; a song without a steady tempo always over them, one
 * without words in equal bars. Pages are broken as the tablet's are ([Songbook.pages]); lines a little closer together
 * save a page that would hold only the song's last ones.
 */
class ChordChartPages(
    private val context: Context,
    chart: ChordChartLayout,
    private val simple: Boolean,
    /** A repeated section by its name only, and a section played several times as one pass (as the view's setting). */
    foldRepeats: Boolean,
    position: ChordPosition,
    private val semitones: Int,
    private val header: PdfHeader
) : PdfPages(context) {
    private val layout = chart.merged(simple)
    private val words = layout.lyrics.isNotEmpty()
    private val over = !layout.chart.metered || position == ChordPosition.ABOVE && words
    private val room = WIDTH - 2 * INSET
    private val sections = SongbookPlan.sections(layout, words, over) { foldRepeats }
    private val heading = header.measure(textMeasurer, room)
    private val again = textMeasurer.measure(header.title, TextStyle(fontSize = 9.sp, color = PAPER.quiet), overflow = TextOverflow.Ellipsis,
        constraints = Constraints(maxWidth = (room * 0.75f).toInt()), maxLines = 1)

    /** The chart's rows in type and space of [painter], and each page's columns of them. */
    private class Paged(val painter: SongbookPainter, val column: Float, val rows: List<Row>, val pages: List<List<Songbook.PageColumn>>)

    private val paged: Paged = paged(1, SongbookSizes.PAPER).let { one ->
        val plain = sections.none { it.hasWords }
        if (one.pages.size < 2 && !plain) return@let one
        // Chords over the words, or no words: two columns to a page, where the lines fit half of it, if need be in
        // smaller type. A song without words in one would be a table with more space than chords
        val half = (room - COLUMN_GAP) / 2
        val type = if (over || plain) one.painter.columnType(layout, sections, half, simple, semitones) else null
        val sizes = SongbookSizes.PAPER.smaller(type ?: 1f)
        val columns = if (type == null) 1 else 2
        val usual = if (type == null) one else paged(columns, sizes)
        if (usual.pages.size < 2) usual else sequenceOf(0.94f, 0.88f).map { paged(columns, sizes.closer(it)) }.firstOrNull { it.pages.size < usual.pages.size } ?: usual
    }

    override val count: Int get() = paged.pages.size.coerceIn(1, MAX_PAGES)

    private fun top(page: Int) = if (page == 0) MARGIN + heading.height + 10f else MARGIN + again.size.height + 12f

    private fun paged(columns: Int, sizes: SongbookSizes): Paged {
        val painter = SongbookPainter(textMeasurer, density, sizes, PAPER, context.getString(R.string.chords_no_chord))
        val column = if (columns == 2) (room - COLUMN_GAP) / 2 else room
        val rows = rows(painter, column, isWide = columns == 1)
        val items = rows.map { Songbook.PageItem(it.section, it.height, it.gap, it.isHeading, it.hasMusic) }
        val label = painter.label("A").size.height.toFloat()
        val bottom = HEIGHT - MARGIN - 8f
        return Paged(painter, column, rows, Songbook.pages(items, columns, wholeSections = columns == 2 || over, again = { label }) { bottom - top(it) })
    }

    override fun DrawScope.content(number: Int) {
        if (number == 0) heading.draw(this, INSET, MARGIN, WIDTH - INSET) else {
            drawText(again, topLeft = Offset(INSET, MARGIN))
            val page = textMeasurer.measure(context.getString(R.string.export_page_of, number + 1, count).lowercase(APP_LOCALE), TextStyle(fontSize = 9.sp, color = PAPER.quiet))
            drawText(page, topLeft = Offset(WIDTH - INSET - page.size.width, MARGIN))
        }
        val columns = paged.pages.getOrNull(number).orEmpty()
        columns.forEachIndexed { c, it -> drawColumn(it, Offset(INSET + c * (paged.column + COLUMN_GAP), top(number))) }
        if (columns.size > 1) {
            val x = INSET + paged.column + COLUMN_GAP / 2
            drawLine(HAIRLINE, Offset(x, top(number)), Offset(x, top(number) + columns.maxOf(::heightOf)), 0.5f)
        }
        foot(null)
    }

    private fun heightOf(column: Songbook.PageColumn): Float = column.items.sumOf { i ->
        val label = if (i == column.items.first && column.isContinued) paged.painter.label("A").size.height.toFloat() else 0f
        (label + (if (i == column.items.first && label == 0f) 0f else paged.rows[i].gap) + paged.rows[i].height).toDouble()
    }.toFloat()

    private fun DrawScope.drawColumn(of: Songbook.PageColumn, at: Offset) {
        val painter = paged.painter
        val column = paged.column
        val rows = paged.rows
        val range = of.items
        var y = at.y
        for (i in range) {
            val row = rows[i]
            val first = i == range.first || rows[i - 1].section != row.section
            val last = i == range.last || rows[i + 1].section != row.section
            val label = if (i == range.first && of.isContinued) painter.label(context.getString(R.string.section_continued, row.name)) else null
            val gap = if (i == range.first && label == null) 0f else row.gap
            val above = label?.size?.height?.toFloat() ?: 0f
            // A chorus's frame, its part beside this row
            if (row.isChorus) {
                val out = painter.px(painter.sizes.boxSide)
                val r = painter.px(painter.sizes.boxRadius)
                val from = y + if (!first) 0f else if (label != null) -5f else gap - 5f
                val to = y + above + gap + row.height + if (last) 5f else 0f
                clipRect(at.x - out - 1f, if (first) from - 1f else from, at.x + column + out + 1f, if (last) to + 1f else to) {
                    val top = if (first) from else from - 40f
                    val end = if (last) to else to + 40f
                    drawRoundRect(painter.colors.box, Offset(at.x - out, top), Size(column + out * 2, end - top), CornerRadius(r), style = Stroke(0.8f))
                }
            }
            label?.let { drawText(it, topLeft = Offset(at.x, y)) }
            row.draw(this, Offset(at.x, y + above + gap))
            y += above + gap + row.height
        }
    }

    private fun rows(painter: SongbookPainter, width: Float, isWide: Boolean): List<Row> {
        val sizes = painter.sizes
        val song = painter.song(layout, sections, width, simple, semitones, null, over, atEnd = false, isWide = isWide)
        val plain = song.plain
        val rowGap = if (plain) sizes.plainGap else sizes.rowGap
        val sectionGap = if (plain) sizes.plainSectionGap else sizes.sectionGap
        val chorus = context.getString(R.string.section_chorus)
        val wordsRoom = song.wordsRoom
        val quiet = painter.labelStyle.copy(letterSpacing = 0.em, fontWeight = FontWeight.Normal, color = painter.colors.quiet)
        val out = ArrayList<Row>()
        val names = sections.map { s -> s.section?.let { ChartText.sectionTitle(context, layout.sections[it]) } }
        val sets = sections.mapIndexed { i, s -> painter.section(layout, s, names[i], song, width, simple, semitones) }
        for ((i, s) in sections.withIndex()) {
            val section = s.section?.let { layout.sections[it] }
            val name = names[i]
            val set = sets[i]
            val drawn = painter.rows(layout, s, song, set, width, simple, semitones)
            val isChorus = section != null && !s.nameOnly && ChartText.sectionName(context, section).startsWith(chorus, ignoreCase = true)
            fun line(line: SongbookLine, room: Float): Pair<Float, DrawScope.(Offset) -> Unit> {
                val grid = song.gridOf(line)
                val before = if (song.isBare(line)) 0f else wordsRoom
                if (grid == null) {
                    val one = painter.over(layout, line, line.lyrics.firstOrNull()?.let { layout.lyrics[it].text }, room, simple, semitones, plain = plain)
                    return one.height to { at -> with(painter) { drawOver(one, at) } }
                }
                val texts = line.lyrics.map { painter.wrapped(layout.lyrics[it].text, (wordsRoom - sizes.wordsGap).toInt()) }
                val barRows = grid.rows(line.bars)
                return maxOf(grid.height(line.bars), texts.sumOf { it.size.height }.toFloat()) to { at ->
                    var y = at.y
                    for (t in texts) { drawText(t, topLeft = Offset(at.x, y)); y += t.size.height }
                    for ((r, row) in barRows.withIndex()) {
                        var left = at.x + before
                        for (bar in row) {
                            val w = grid.width
                            with(painter) { drawBar(grid, grid.bars.getValue(bar), left, at.y + r * (grid.lineHeight + grid.rowGap), w, bar == row.last()) }
                            left += w
                        }
                    }
                }
            }
            if (section != null) {
                val title = painter.label(name!!)
                val extra = listOfNotNull(
                    section.key?.let { context.getString(R.string.section_key, ChartText.keyName(context, ChordSymbols.key(it, semitones))) },
                    section.repeatOf?.takeIf { s.nameOnly }?.let { context.getString(R.string.section_repeat_of, ChartText.sectionName(context, layout.sections[it])) }
                ).joinToString("   ")
                val beside: TextLayoutResult? = extra.takeIf { it.isNotEmpty() }?.let { painter.measured(it, quiet) }
                val inline = if (set.isInline) line(drawn.first(), set.inlineRoom) else null
                // An intro without words stands beside its name: over the words' column, or after the name
                val x = if (wordsRoom > 0f) 0f else title.size.width + 10f
                val height = maxOf(title.size.height.toFloat(), inline?.first ?: 0f)
                // Repeats by name only are a list of names: one under another, not sections apart
                // Two choruses' frames, one under the other, keep clear of each other
                val apart = if (!s.nameOnly) sectionGap + (if (isChorus && out.lastOrNull()?.isChorus == true) 5f else 0f) else if (i > 0 && sections[i - 1].nameOnly) rowGap + 1f else sectionGap * 0.7f
                out += Row(i, name, true, inline != null, isChorus, apart, height + 1f) { at ->
                    drawText(title, topLeft = Offset(at.x, at.y + (height - title.size.height) / 2))
                    beside?.let { drawText(it, topLeft = Offset(at.x + title.size.width + 10f, at.y + (height - it.size.height) / 2)) }
                    inline?.second?.invoke(this, Offset(at.x + x, at.y))
                }
            }
            for ((n, l) in drawn.drop(if (set.isInline) 1 else 0).withIndex()) {
                val (height, paint) = line(l, width)
                out += Row(i, name.orEmpty(), false, true, isChorus, if (section == null && n == 0 && out.isNotEmpty()) sectionGap else rowGap + if (over) 1.5f else 0f, height, paint)
            }
        }
        return out
    }

    /** A row of the page: of section [section] (named [name]), [height] high with the space above it ([gap]); [draw] puts it at a place. */
    private class Row(val section: Int, val name: String, val isHeading: Boolean, val hasMusic: Boolean, val isChorus: Boolean, val gap: Float, val height: Float, val draw: DrawScope.(Offset) -> Unit)

    private companion object {
        /** The frames of two choruses side by side stay well clear of each other, and of the hairline between the columns. */
        const val COLUMN_GAP = 44f
        val HAIRLINE = Color(0xFFD0D0D0)
        /** From the paper's sides: a chorus's frame, which stands a little out, keeps the margin too. */
        const val INSET = 53f
        const val MAX_PAGES = 60
        /** Ink that stays clear in black and white. */
        val PAPER = SongbookColors(words = Color.Black, chord = Color.Black, label = Color(0xFF333333), line = Color(0xFF6E6E6E), dot = Color(0xFF777777),
            band = Color.Transparent, mark = Color.Transparent, box = Color(0xFF8E8E8E), quiet = Color(0xFF444444), edge = Color.Black, held = Color.White)
    }
}
