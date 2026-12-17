package com.lumenchord.pianoweave.ui.graphics

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas

actual class LabelPaint actual constructor(bold: Boolean, align: LabelAlign) {
    internal val paint = Paint().apply {
        isAntiAlias = true
        textAlign = if (align == LabelAlign.Center) Paint.Align.CENTER else Paint.Align.LEFT
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    actual var textSize: Float
        get() = paint.textSize
        set(value) { paint.textSize = value }

    actual var color: Int
        get() = paint.color
        set(value) { paint.color = value }

    actual var alpha: Int
        get() = paint.alpha
        set(value) { paint.alpha = value }

    actual fun measureText(text: String): Float = paint.measureText(text)
}

actual fun DrawScope.drawLabel(text: String, x: Float, y: Float, paint: LabelPaint) {
    drawContext.canvas.nativeCanvas.drawText(text, x, y, paint.paint)
}
