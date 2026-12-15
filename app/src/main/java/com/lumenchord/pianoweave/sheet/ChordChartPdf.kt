package com.lumenchord.pianoweave.sheet

import android.content.Context
import android.graphics.pdf.PdfDocument
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.lumenchord.pianoweave.R
import java.io.ByteArrayOutputStream

/**
 * A chord chart as a PDF, in the style of a printed chord sheet: the header ([PdfHeader]), then each section's name
 * and its bars, four to a row (`| D . . F#m7 |`), a repeated section by its name alone; not metered, the chords by
 * time in columns. With lyrics ([ChordChartLayout.lyrics]), each line's words before its bars, as a chord sheet with
 * words writes them ("Stojąc w Twej obecności | D . . F#m7 |"), every pass written out. A4, ink on white whatever the
 * app's theme.
 */
object ChordChartPdf {
    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 40f
    private const val BARS_PER_ROW = 4
    private const val ROW_HEIGHT = 24f
    private const val HEADING_HEIGHT = 22f
    const val MAX_PAGES = 60

    private val CHORD = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.Black)
    /** The smallest a chord is set to fit before the next one. */
    private const val MIN_CHORD_SIZE = 7f
    private val DOT = TextStyle(fontSize = 12.sp, color = Color.Gray)
    private val HEADING = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.Black)
    private val NOTE = TextStyle(fontSize = 9.sp, fontStyle = FontStyle.Italic, color = Color.DarkGray)
    private val TIME = TextStyle(fontSize = 8.sp, color = Color.Gray)
    private val WORDS = TextStyle(fontSize = 10.5.sp, color = Color.Black)
    /** The share of the width the words take, beside the bars. */
    private const val WORDS_SHARE = 0.38f

    fun render(
        context: Context,
        layout: ChordChartLayout,
        simple: Boolean,
        /** A repeated section by its name only, and a section played several times as one pass (as the view's setting). */
        foldRepeats: Boolean,
        semitones: Int,
        header: PdfHeader
    ): ByteArray {
        val density = Density(1f)
        val textMeasurer = TextMeasurer(createFontFamilyResolver(context), density, LayoutDirection.Ltr)
        val width = PAGE_WIDTH - 2 * MARGIN
        val heading = header.measure(textMeasurer, width)
        val noChord = context.getString(R.string.chords_no_chord)
        val document = PdfDocument()
        try {
            var page: PdfDocument.Page? = null
            var pages = 0
            var y = 0f
            // Draws on the current page; a new page when [height] doesn't fit (false: the page limit is reached)
            fun room(height: Float): Boolean {
                if (page != null && y + height <= PAGE_HEIGHT - MARGIN - 14f) return true
                page?.let { finish(document, it, pages, textMeasurer) }
                if (pages == MAX_PAGES) {
                    page = null
                    return false
                }
                pages++
                page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pages).create())
                y = MARGIN
                draw(page!!) { drawRect(Color.White, size = size) }
                if (pages == 1) {
                    draw(page!!) { heading.draw(this, MARGIN, MARGIN, PAGE_WIDTH - MARGIN) }
                    y += heading.height + 10f
                }
                return true
            }
            room(0f)
            val chart = layout.chart
            // A section's name, its own key beside it, where a player looks as it starts; false past the last page
            fun heading(index: Int): Boolean {
                val section = layout.sections[index]
                if (!room(HEADING_HEIGHT + ROW_HEIGHT)) return false
                val title = textMeasurer.measure(ChartText.sectionTitle(context, section), HEADING)
                val key = section.key?.let { textMeasurer.measure(context.getString(R.string.section_key, ChartText.keyName(context, ChordSymbols.key(it, semitones))), NOTE) }
                draw(page!!) {
                    drawText(title, topLeft = Offset(MARGIN, y + 4f))
                    key?.let { drawText(it, topLeft = Offset(MARGIN + title.size.width + 12f, y + 6f)) }
                }
                y += HEADING_HEIGHT
                return true
            }
            val words = layout.lyrics
            if (words.isNotEmpty() && chart.metered) {
                val wordsWidth = width * WORDS_SHARE
                val barsLeft = MARGIN + wordsWidth + 8f
                var section: Int? = null
                rows@ for (row in layout.lyricRows) {
                    if (row.section != null && row.section != section && !heading(row.section)) break
                    section = row.section
                    val text = row.lyrics.joinToString(" / ") { words[it].text }
                    val measured = if (text.isEmpty()) null else textMeasurer.measure(text, WORDS, maxLines = 4,
                        constraints = androidx.compose.ui.unit.Constraints(maxWidth = wordsWidth.toInt()))
                    val barRows = row.bars.toList().chunked(BARS_PER_ROW)
                    val height = maxOf(barRows.size * ROW_HEIGHT, (measured?.size?.height ?: 0) + 8f)
                    if (!room(height)) break@rows
                    draw(page!!) {
                        measured?.let { drawText(it, topLeft = Offset(MARGIN, y + 4f)) }
                        barRows.forEachIndexed { i, chunk ->
                            drawRow(layout, chunk.map { layout.bars[it] }, y + i * ROW_HEIGHT, width - wordsWidth - 8f, simple, semitones, noChord, textMeasurer, barsLeft)
                        }
                    }
                    y += height + 2f
                }
            } else if (!chart.metered) {
                // Not metered: no bars to trust, the chords in lines, each with its time
                room(HEADING_HEIGHT)
                draw(page!!) { drawText(textMeasurer.measure(context.getString(R.string.chords_by_time), NOTE), topLeft = Offset(MARGIN, y)) }
                y += HEADING_HEIGHT
                val column = width / ChordChartLayout.LINE_CHORDS
                lines@ for (block in layout.lineBlocks) {
                    if (block.section != null && !heading(block.section)) break
                    for (line in block.lines) {
                        // With lyrics: the line's words above its chords
                        val text = layout.lineLyrics[line.first()]?.joinToString(" / ") { words[it].text }.orEmpty()
                        if (words.isNotEmpty() && text.isNotEmpty()) {
                            val measured = textMeasurer.measure(text, WORDS, maxLines = 3, constraints = androidx.compose.ui.unit.Constraints(maxWidth = width.toInt()))
                            if (!room(measured.size.height + 2f + ROW_HEIGHT)) break@lines
                            draw(page!!) { drawText(measured, topLeft = Offset(MARGIN, y)) }
                            y += measured.size.height + 2f
                        }
                        if (!room(ROW_HEIGHT)) break@lines
                        draw(page!!) {
                            line.forEachIndexed { i, index ->
                                val change = chart.changes[index]
                                val x = MARGIN + i * column
                                drawText(textMeasurer.measure(ChordChartLayout.clock(change.ms), TIME), topLeft = Offset(x, y + 4f))
                                val parts = ChordSymbols.parts(chart.chords[change.chord!!], simple, semitones, chart.key.fifths)
                                drawText(textMeasurer.measure(ChordTypeset.annotated(parts, CHORD.fontSize), CHORD), topLeft = Offset(x + 30f, y))
                            }
                        }
                        y += ROW_HEIGHT
                    }
                    y += 4f
                }
            } else {
                blocks@ for (block in layout.blocks) {
                    val section = block.section?.let { layout.sections[it] }
                    if (section != null) {
                        if (!heading(block.section)) break
                        // A repeat is written by its name: the bars are those of its group's first
                        if (section.repeatOf != null && foldRepeats) {
                            val of = ChartText.sectionName(context, layout.sections[section.repeatOf])
                            draw(page!!) { drawText(textMeasurer.measure(context.getString(R.string.section_repeat_of, of), NOTE), topLeft = Offset(MARGIN, y)) }
                            y += ROW_HEIGHT - 6f
                            continue
                        }
                    }
                    // One pass of a section played several times in a row: its heading says how often
                    for (row in (if (foldRepeats) block.bars else block.allBars).chunked(BARS_PER_ROW)) {
                        if (!room(ROW_HEIGHT)) break@blocks
                        draw(page!!) { drawRow(layout, row.map { layout.bars[it] }, y, width, simple, semitones, noChord, textMeasurer) }
                        y += ROW_HEIGHT
                    }
                    y += 4f
                }
            }
            page?.let { finish(document, it, pages, textMeasurer) }
            val out = ByteArrayOutputStream()
            document.writeTo(out)
            return out.toByteArray()
        } finally {
            document.close()
        }
    }

    /** One row of bars: a bar line at each bar's edges, and its beats spread evenly between them. */
    private fun DrawScope.drawRow(
        layout: ChordChartLayout,
        bars: List<ChordChartLayout.Bar>,
        top: Float,
        width: Float,
        simple: Boolean,
        semitones: Int,
        noChord: String,
        textMeasurer: TextMeasurer,
        start: Float = MARGIN
    ) {
        val barWidth = width / BARS_PER_ROW
        for ((i, bar) in bars.withIndex()) {
            val left = start + i * barWidth
            drawLine(Color.Black, Offset(left, top + 2f), Offset(left, top + ROW_HEIGHT - 4f), strokeWidth = 0.8f)
            val cell = (barWidth - 8f) / bar.cells.size
            var textEnd = Float.NEGATIVE_INFINITY
            for ((beat, value) in bar.cells.withIndex()) {
                val parts = layout.cellParts(value, bar.index, simple, semitones)
                fun set(style: TextStyle) = if (parts != null) textMeasurer.measure(ChordTypeset.annotated(parts, style.fontSize), style)
                    else textMeasurer.measure(layout.cellText(value, bar.index, simple, semitones, noChord), if (value == ChordChartLayout.HOLD) DOT else style)
                var measured = set(CHORD)
                // A long chord in a busy bar: smaller, a little at a time, so it never runs into the next chord
                if (value != ChordChartLayout.HOLD) {
                    var span = 1
                    while (beat + span < bar.cells.size && bar.cells[beat + span] == ChordChartLayout.HOLD) span++
                    val room = span * cell - 2f
                    var size = CHORD.fontSize.value
                    while (measured.size.width > room && size > MIN_CHORD_SIZE) {
                        size -= 0.75f
                        measured = set(CHORD.copy(fontSize = size.sp))
                    }
                }
                // A chord after a wide one starts where that ends
                if (value == ChordChartLayout.HOLD && left + 6f + beat * cell < textEnd) continue
                textEnd = left + 6f + beat * cell + measured.size.width
                drawText(measured, topLeft = Offset(left + 6f + beat * cell, top + (ROW_HEIGHT - 4f - measured.size.height) / 2f))
            }
        }
        val end = start + bars.size * barWidth
        drawLine(Color.Black, Offset(end, top + 2f), Offset(end, top + ROW_HEIGHT - 4f), strokeWidth = 0.8f)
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
