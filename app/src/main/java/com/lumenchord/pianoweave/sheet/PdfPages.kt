package com.lumenchord.pianoweave.sheet

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.pdf.PdfDocument
import android.os.Build
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import java.io.ByteArrayOutputStream

/**
 * A document for paper, page by page: A4, ink on white whatever the app's theme, text size or screen. The PDF
 * ([write]) and its preview ([bitmap]) are drawn by the same [draw], so one shows exactly what the other prints.
 * Made and drawn off the main thread, one page at a time.
 */
abstract class PdfPages(context: Context) {
    /** One point of paper is one pixel, whatever the screen; and the type is as heavy as it is meant, not as the phone is set. */
    protected val density = Density(1f)
    protected val textMeasurer = TextMeasurer(createFontFamilyResolver(plain(context)), density, LayoutDirection.Ltr)

    abstract val count: Int

    /** What stands on page [number] (from 0), on white. */
    protected abstract fun DrawScope.content(number: Int)

    private fun draw(canvas: android.graphics.Canvas, number: Int) = synchronized(this) {
        CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(canvas), Size(WIDTH.toFloat(), HEIGHT.toFloat())) {
            drawRect(Color.White, size = size)
            content(number)
        }
    }

    /** The page's number at its foot (unless it has it elsewhere: null; with [note], if any), and what made it. */
    protected fun DrawScope.foot(number: Int?, note: String? = null) {
        val quiet = Color(0xFF555555)
        val page = textMeasurer.measure(listOfNotNull(number?.let { "${it + 1}" }, note).joinToString(" · "), TextStyle(fontSize = 9.sp, color = quiet))
        drawText(page, topLeft = Offset(WIDTH / 2f - page.size.width / 2f, HEIGHT - MARGIN / 2f - page.size.height))
        val credit = textMeasurer.measure(SheetPdf.CREDIT, TextStyle(fontSize = 8.sp, color = quiet))
        drawText(credit, topLeft = Offset(WIDTH - MARGIN - credit.size.width, HEIGHT - MARGIN / 2f - credit.size.height))
    }

    /** The PDF's bytes. [check] is asked before each page, and throws to give it up. */
    fun write(check: () -> Unit = {}): ByteArray {
        val document = PdfDocument()
        try {
            for (number in 0 until count) {
                check()
                val page = document.startPage(PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, number + 1).create())
                draw(page.canvas, number)
                document.finishPage(page)
            }
            val out = ByteArrayOutputStream()
            document.writeTo(out)
            return out.toByteArray()
        } finally {
            document.close()
        }
    }

    /** Page [number] as a picture [width] pixels wide. */
    fun bitmap(number: Int, width: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, width * HEIGHT / WIDTH, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        canvas.scale(width / WIDTH.toFloat(), width / WIDTH.toFloat())
        draw(canvas, number)
        return bitmap
    }

    companion object {
        /** A4 in points. */
        const val WIDTH = 595
        const val HEIGHT = 842
        /** 16 mm, on every side. */
        const val MARGIN = 45f

        private fun plain(context: Context): Context = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) context
            else context.createConfigurationContext(Configuration().apply { fontScale = 1f; fontWeightAdjustment = 0 })
    }
}
