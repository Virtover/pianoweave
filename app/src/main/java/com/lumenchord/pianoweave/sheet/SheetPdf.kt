package com.lumenchord.pianoweave.sheet

import android.content.Context
import android.graphics.pdf.PdfDocument
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import java.io.ByteArrayOutputStream

/** Sheet music as a PDF to print or share: A4 pages, ink on white whatever the app's theme. */
object SheetPdf {
    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 40f
    private const val SPACE = 5.5f
    private const val TITLE_ROOM = 56f
    /** About 200 bars a page at most: a song longer than this many pages is cut off with a note. */
    const val MAX_PAGES = 120
    /** At the foot of every page, as the server credits its MusicXML files. */
    const val CREDIT = "Generated with Piano Weave"

    val PRINT = SheetStyle(
        ink = Color.Black,
        staffLines = Color(0xFF333333),
        cursor = Color.Black,
        waiting = Color.Black,
        pressed = Color.Black,
        playing = Color.Black
    )

    /** The PDF's bytes. Runs off the main thread; a page is drawn and finished before the next is started. */
    fun render(context: Context, score: SheetScore, title: String): ByteArray {
        val density = Density(1f)
        val textMeasurer = TextMeasurer(createFontFamilyResolver(context), density, LayoutDirection.Ltr)
        val layout = SheetLayout(score, PAGE_WIDTH.toFloat(), SPACE, marginX = MARGIN + SPACE * 2f, firstTop = MARGIN + TITLE_ROOM)
        val pages = paginate(layout)
        val document = PdfDocument()
        try {
            for ((number, systems) in pages.withIndex()) {
                val page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, number + 1).create())
                val offset = if (number == 0) 0f else systems.first().top - MARGIN
                CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(page.canvas), Size(PAGE_WIDTH.toFloat(), PAGE_HEIGHT.toFloat())) {
                    drawRect(Color.White, size = size)
                    if (number == 0) {
                        val heading = textMeasurer.measure(
                            title.ifBlank { "Piano" },
                            TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.Black, textAlign = TextAlign.Center),
                            constraints = Constraints.fixedWidth((PAGE_WIDTH - 2 * MARGIN).toInt()),
                            maxLines = 2
                        )
                        drawText(heading, topLeft = Offset(MARGIN, MARGIN))
                    }
                    drawSheet(layout, systems, PRINT, textMeasurer, scrollY = offset)
                    val footer = textMeasurer.measure(
                        if (number == pages.size - 1 && pages.size == MAX_PAGES && systems.last().lastMeasure < score.measures.size - 1)
                            "${number + 1} · continued beyond the last page" else "${number + 1}",
                        TextStyle(fontSize = 9.sp, color = Color.DarkGray)
                    )
                    drawText(footer, topLeft = Offset(PAGE_WIDTH / 2f - footer.size.width / 2f, PAGE_HEIGHT - MARGIN / 2f - footer.size.height))
                    // What made it, quietly, at the foot of every page
                    val credit = textMeasurer.measure(CREDIT, TextStyle(fontSize = 7.sp, color = Color.Gray))
                    drawText(credit, topLeft = Offset(PAGE_WIDTH - MARGIN - credit.size.width, PAGE_HEIGHT - MARGIN / 2f - credit.size.height))
                }
                document.finishPage(page)
            }
            val out = ByteArrayOutputStream()
            document.writeTo(out)
            return out.toByteArray()
        } finally {
            document.close()
        }
    }

    /** The systems of each page, as many as fit between the margins. */
    private fun paginate(layout: SheetLayout): List<List<SheetLayout.System>> {
        val pages = ArrayList<List<SheetLayout.System>>()
        var current = ArrayList<SheetLayout.System>()
        var pageTop = 0f
        for (system in layout.systems) {
            val bottom = system.top + layout.systemHeight - pageTop + (if (pages.isEmpty()) 0f else MARGIN)
            if (current.isNotEmpty() && bottom > PAGE_HEIGHT - MARGIN) {
                pages += current
                if (pages.size == MAX_PAGES) return pages
                current = ArrayList()
                pageTop = system.top
            }
            current += system
        }
        if (current.isNotEmpty()) pages += current
        return pages
    }
}
