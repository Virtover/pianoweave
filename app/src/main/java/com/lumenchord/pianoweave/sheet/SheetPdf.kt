package com.lumenchord.pianoweave.sheet

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.sp
import com.lumenchord.pianoweave.str
import com.lumenchord.pianoweave.R

/** Sheet music on paper. */
object SheetPdf {
    internal const val SPACE = 5.5f
    /** Below the heading (title, facts, link), before the first staff's top. */
    internal const val TITLE_GAP = 22f
    /** About 200 bars a page at most: a song longer than this many pages is cut off with a note. */
    const val MAX_PAGES = 120
    /** At the foot of every page, as the server credits its MusicXML files. */
    val CREDIT: String get() = str(R.string.sheet_credit)

    val PRINT = SheetStyle(
        ink = Color.Black,
        staffLines = Color(0xFF333333),
        cursor = Color.Black,
        waiting = Color.Black,
        pressed = Color.Black,
        playing = Color.Black
    )

}

/** [score] as pages under [header]; [lyrics] are written under each system, each word at its note (null: no room made for them). */
class SheetPages(context: Context, private val score: SheetScore, private val header: PdfHeader, private val lyrics: SheetLyrics? = null) : PdfPages(context) {
    private val heading = header.measure(textMeasurer, WIDTH - 2 * MARGIN)
    private val words = lyrics?.let { SetLyrics(it, SheetPdf.SPACE, density, textMeasurer) }
    private val layout = SheetLayout(score, WIDTH.toFloat(), SheetPdf.SPACE, marginX = MARGIN + SheetPdf.SPACE * 2f,
        firstTop = MARGIN + heading.height + SheetPdf.TITLE_GAP, lyrics = words?.measured)
    private val pages = layout.pages(first = HEIGHT - MARGIN, other = HEIGHT - 2 * MARGIN, SheetPdf.MAX_PAGES)

    override val count: Int get() = pages.size.coerceAtLeast(1)

    override fun DrawScope.content(number: Int) {
        if (number == 0) heading.draw(this, MARGIN, MARGIN, WIDTH - MARGIN)
        val systems = pages.getOrNull(number) ?: return
        drawSheet(layout, systems, SheetPdf.PRINT, textMeasurer, scrollY = if (number == 0) 0f else systems.first().top - MARGIN, words = words?.texts.orEmpty())
        val isCut = number == SheetPdf.MAX_PAGES - 1 && systems.last().lastMeasure < score.measures.size - 1
        foot(number, str(R.string.sheet_cut_note).takeIf { isCut })
    }
}

/**
 * The head of a sheet music or chord chart PDF, as a printed chord sheet has it: the [title] large (two lines at
 * most), its [artist], under it the [facts] (key, tempo, meter, level, length, a transposition), then the song's [link] when it came
 * from one; the app and the date ([madeBy]) quietly at the top right, in the margin.
 */
class PdfHeader(val title: String, val artist: String?, val facts: String, val link: String?, val madeBy: String) {

    class Measured internal constructor(
        private val title: TextLayoutResult,
        private val artist: TextLayoutResult?,
        private val facts: TextLayoutResult,
        private val link: TextLayoutResult?,
        private val madeBy: TextLayoutResult
    ) {
        /** From the title's top to below the rule under the header. */
        val height: Float = title.size.height + (artist?.let { GAP + it.size.height } ?: 0f) + GAP + facts.size.height + (link?.let { GAP + it.size.height } ?: 0f) + RULE_GAP

        fun draw(scope: DrawScope, left: Float, top: Float, right: Float) = with(scope) {
            drawText(madeBy, topLeft = Offset(right - madeBy.size.width, top - madeBy.size.height - 10f))
            var y = top
            drawText(title, topLeft = Offset(left, y))
            y += title.size.height + GAP
            artist?.let {
                drawText(it, topLeft = Offset(left, y))
                y += it.size.height + GAP
            }
            drawText(facts, topLeft = Offset(left, y))
            y += facts.size.height
            link?.let {
                y += GAP
                drawText(it, topLeft = Offset(left, y))
                y += it.size.height
            }
            drawLine(Color.Gray, Offset(left, y + RULE_GAP / 2f), Offset(right, y + RULE_GAP / 2f), strokeWidth = 0.6f)
        }
    }

    fun measure(textMeasurer: TextMeasurer, width: Float): Measured {
        val constraints = Constraints.fixedWidth(width.toInt())
        fun line(text: String, style: TextStyle, lines: Int = 1) =
            textMeasurer.measure(text, style, overflow = TextOverflow.Ellipsis, constraints = constraints, maxLines = lines)
        return Measured(
            title = line(title.ifBlank { str(R.string.sheet_default_title) }, TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.Black), lines = 2),
            artist = artist?.let { line(it, TextStyle(fontSize = 12.sp, color = Color.Black)) },
            facts = line(facts, TextStyle(fontSize = 10.5.sp, color = Color(0xFF333333)), lines = 2),
            link = link?.let { line(it, TextStyle(fontSize = 9.sp, color = QUIET)) },
            madeBy = textMeasurer.measure(madeBy, TextStyle(fontSize = 9.sp, color = QUIET))
        )
    }

    private companion object {
        const val GAP = 3f
        val QUIET = Color(0xFF555555)
        const val RULE_GAP = 8f
    }
}
