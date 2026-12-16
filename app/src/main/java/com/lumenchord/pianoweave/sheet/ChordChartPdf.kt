package com.lumenchord.pianoweave.sheet

import android.content.Context
import android.graphics.pdf.PdfDocument
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.lumenchord.pianoweave.R
import java.io.ByteArrayOutputStream

/**
 * A chord chart as a PDF, as the chord view writes it ([SongbookPlan], [SongbookPainter]): the header ([PdfHeader]),
 * then each section's lines, the chords beside the words in bars, or over the words ([ChordPosition]) in two columns,
 * as a songbook's page; a song without a steady tempo always over them, one without words in bars only. A4, ink on
 * white whatever the app's theme.
 */
object ChordChartPdf {
    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 40f
    private const val COLUMN_GAP = 28f
    /** The share of the width the words take, beside the bars. */
    private const val WORDS_SHARE = 0.5f
    const val MAX_PAGES = 60

    private val PAPER = SongbookColors(words = Color.Black, chord = Color.Black, label = Color(0xFF444444), line = Color(0xFF8A8A8A), dot = Color(0xFF8A8A8A),
        band = Color.Transparent, mark = Color.Transparent, box = Color(0xFFB0B0B0), quiet = Color(0xFF555555), edge = Color.Black, held = Color.White)

    /** A row of the page: of section [section], [height] high with the space above it ([gap]); [draw] puts it at a place. */
    private class Row(val section: Int, val isHeading: Boolean, val isChorus: Boolean, val gap: Float, val height: Float, val draw: DrawScope.(Offset) -> Unit)

    fun render(
        context: Context,
        layout: ChordChartLayout,
        simple: Boolean,
        /** A repeated section by its name only, and a section played several times as one pass (as the view's setting). */
        foldRepeats: Boolean,
        position: ChordPosition,
        semitones: Int,
        header: PdfHeader
    ): ByteArray {
        val density = Density(1f)
        val textMeasurer = TextMeasurer(createFontFamilyResolver(context), density, LayoutDirection.Ltr)
        val width = PAGE_WIDTH - 2 * MARGIN
        val painter = SongbookPainter(textMeasurer, density, SongbookSizes.PAPER, PAPER, context.getString(R.string.chords_no_chord))
        val words = layout.lyrics.isNotEmpty()
        val over = !layout.chart.metered || position == ChordPosition.ABOVE && words
        val column = if (over) (width - COLUMN_GAP) / 2 else width
        val rows = rows(context, painter, layout, SongbookPlan.sections(layout, words, over) { foldRepeats }, over, column, simple, semitones)

        val heading = header.measure(textMeasurer, width)
        val bottom = PAGE_HEIGHT - MARGIN - 14f
        val noBars = if (layout.chart.metered) null else textMeasurer.measure(context.getString(R.string.header_no_bars), TextStyle(fontSize = 9.sp, color = PAPER.quiet))
        val first = MARGIN + heading.height + 10f + (noBars?.let { it.size.height + 4f } ?: 0f)
        fun top(page: Int) = if (page == 0) first else MARGIN
        val heights = rows.map { it.gap + it.height }
        // Each page's columns: two, or one after another down the page
        val headings = rows.indices.filter { rows[it].isHeading }.toSet()
        val pages: List<List<IntRange>> = if (over) Songbook.spreads(heights, headings) { bottom - top(it) }.map { listOf(it.first, it.second) }
            else onePerPage(heights, headings) { bottom - top(it) }.map { listOf(it) }

        val document = PdfDocument()
        try {
            for ((n, columns) in pages.ifEmpty { listOf(emptyList()) }.take(MAX_PAGES).withIndex()) {
                val page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, n + 1).create())
                draw(page) {
                    drawRect(Color.White, size = size)
                    if (n == 0) {
                        heading.draw(this, MARGIN, MARGIN, PAGE_WIDTH - MARGIN)
                        noBars?.let { drawText(it, topLeft = Offset(MARGIN, MARGIN + heading.height + 4f)) }
                    }
                    for ((c, range) in columns.withIndex()) drawColumn(painter, rows, range, Offset(MARGIN + c * (column + COLUMN_GAP), top(n)), column)
                }
                finish(document, page, n + 1, textMeasurer)
            }
            val out = ByteArrayOutputStream()
            document.writeTo(out)
            return out.toByteArray()
        } finally {
            document.close()
        }
    }

    /** Rows shared out on pages of one column: never a section's name alone at a page's foot. */
    private fun onePerPage(heights: List<Float>, headings: Set<Int>, rooms: (Int) -> Float): List<IntRange> {
        val out = ArrayList<IntRange>()
        var at = 0
        while (at < heights.size) {
            val room = rooms(out.size)
            var until = at
            var h = 0f
            while (until < heights.size && (until == at || h + heights[until] <= room)) h += heights[until++]
            while (until < heights.size && until - 1 > at && until - 1 in headings) until--
            out += at until until
            at = until
        }
        return out
    }

    private fun DrawScope.drawColumn(painter: SongbookPainter, rows: List<Row>, range: IntRange, at: Offset, width: Float) {
        var y = at.y
        for (i in range) {
            val row = rows[i]
            val first = i == range.first || rows[i - 1].section != row.section
            val last = i == range.last || rows[i + 1].section != row.section
            // A chorus's frame, its part beside this row
            if (row.isChorus) {
                val out = painter.px(painter.sizes.boxSide)
                val r = painter.px(painter.sizes.boxRadius)
                val from = y + if (first) row.gap - 5f else 0f
                val to = y + row.gap + row.height + if (last) 5f else 0f
                clipRect(at.x - out - 1f, from - 1f, at.x + width + out + 1f, to + 1f) {
                    val top = if (first) from else from - 40f
                    val end = if (last) to else to + 40f
                    drawRoundRect(painter.colors.box, Offset(at.x - out, top), Size(width + out * 2, end - top), CornerRadius(r), style = Stroke(0.8f))
                }
            }
            row.draw(this, Offset(at.x, y + row.gap))
            y += row.gap + row.height
        }
    }

    private fun rows(
        context: Context, painter: SongbookPainter, layout: ChordChartLayout, sections: List<SongbookSection>, over: Boolean, width: Float, simple: Boolean, semitones: Int
    ): List<Row> {
        val sizes = painter.sizes
        val plain = sections.none { it.hasWords }
        val rowGap = if (plain) sizes.plainGap else sizes.rowGap
        val sectionGap = if (plain) sizes.plainSectionGap else sizes.sectionGap
        val chorus = context.getString(R.string.section_chorus)
        val wordsRoom = width * WORDS_SHARE
        val quiet = painter.labelStyle.copy(letterSpacing = 0.em, fontWeight = FontWeight.Normal, color = painter.colors.quiet)
        val out = ArrayList<Row>()
        val names = sections.map { s -> s.section?.let { ChartText.sectionTitle(context, layout.sections[it]) } }
        val sets = sections.mapIndexed { i, s -> painter.section(layout, s, names[i], width, simple, semitones, null, over, wordsRoom, plain) }
        // The bars without words, the same throughout the song
        val even = sections.indices.filter { !sets[it].isInline }.flatMap { i -> sections[i].lines.filter { it.lyrics.isEmpty() }.flatMap { it.bars } }.distinct()
            .takeIf { it.isNotEmpty() }?.let { painter.evenGrid(layout, it, width, simple, semitones, plain) }
        for ((i, s) in sections.withIndex()) {
            val section = s.section?.let { layout.sections[it] }
            val name = names[i]
            val set = sets[i]
            val isChorus = section != null && !s.nameOnly && ChartText.sectionName(context, section).startsWith(chorus, ignoreCase = true)
            fun line(line: SongbookLine, room: Float): Pair<Float, DrawScope.(Offset) -> Unit> {
                val grid = if (line.lyrics.isNotEmpty() || set.isInline) set.grid else even.takeIf { line.bars.isNotEmpty() }
                if (grid == null) {
                    val one = painter.over(layout, line, line.lyrics.firstOrNull()?.let { layout.lyrics[it].text }, room, simple, semitones, columns = !set.isInline, plain = plain)
                    return one.height to { at -> with(painter) { drawOver(one, at) } }
                }
                val texts = line.lyrics.map { painter.wrapped(layout.lyrics[it].text, (wordsRoom - 10f).toInt()) }
                val barRows = line.bars.chunked(grid.perLine)
                val barsHigh = barRows.size * grid.lineHeight + (barRows.size - 1) * grid.rowGap
                val x = if (line.lyrics.isNotEmpty()) wordsRoom else 0f
                return maxOf(barsHigh, texts.sumOf { it.size.height }.toFloat()) to { at ->
                    var y = at.y
                    for (t in texts) { drawText(t, topLeft = Offset(at.x, y)); y += t.size.height }
                    for ((r, row) in barRows.withIndex()) {
                        var left = at.x + x
                        val places = grid.places(row.size)
                        for ((c, w) in places.withIndex()) {
                            with(painter) { drawBar(grid, row.getOrNull(c)?.let { grid.bars[it] }, left, at.y + r * (grid.lineHeight + grid.rowGap), w, c == places.lastIndex) }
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
                val inline = if (set.isInline) line(s.lines.single(), set.inlineRoom) else null
                // An intro without words stands beside its name: over the words' column, or after the name
                val x = width - set.inlineRoom
                val height = maxOf(title.size.height.toFloat(), inline?.first ?: 0f)
                out += Row(i, true, isChorus, if (out.isEmpty()) 4f else sectionGap, height + 1f) { at ->
                    drawText(title, topLeft = Offset(at.x, at.y + (height - title.size.height) / 2))
                    beside?.let { drawText(it, topLeft = Offset(at.x + title.size.width + 10f, at.y + (height - it.size.height) / 2)) }
                    inline?.second?.invoke(this, Offset(at.x + x, at.y))
                }
            }
            if (!set.isInline && !s.nameOnly) for ((n, l) in s.lines.flatMap { SongbookPlan.rows(layout, it, even?.perLine ?: 1) }.withIndex()) {
                val (height, drawn) = line(l, width)
                out += Row(i, false, isChorus, if (section == null && n == 0 && out.isNotEmpty()) sectionGap else rowGap + if (over) 1.5f else 0f, height, drawn)
            }
        }
        return out
    }

    private fun draw(page: PdfDocument.Page, block: DrawScope.() -> Unit) {
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(page.canvas), Size(PAGE_WIDTH.toFloat(), PAGE_HEIGHT.toFloat()), block)
    }

    private fun finish(document: PdfDocument, page: PdfDocument.Page, number: Int, textMeasurer: TextMeasurer) {
        draw(page) {
            val footer = textMeasurer.measure("$number", TextStyle(fontSize = 9.sp, color = Color.DarkGray))
            drawText(footer, topLeft = Offset(PAGE_WIDTH / 2f - footer.size.width / 2f, PAGE_HEIGHT - MARGIN / 2f - footer.size.height))
            val credit = textMeasurer.measure(SheetPdf.CREDIT, TextStyle(fontSize = 7.sp, color = Color.Gray))
            drawText(credit, topLeft = Offset(PAGE_WIDTH - MARGIN - credit.size.width, PAGE_HEIGHT - MARGIN / 2f - credit.size.height))
        }
        document.finishPage(page)
    }
}
