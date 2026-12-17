package com.lumenchord.pianoweave.ui.graphics

import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import org.jetbrains.skia.Font
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontStyle
import org.jetbrains.skia.Paint
import org.jetbrains.skia.TextLine
import org.jetbrains.skia.Typeface

actual class LabelPaint actual constructor(bold: Boolean, private val align: LabelAlign) {
    private val font = Font(typeface(bold), 12f)
    internal val paint = Paint().apply { isAntiAlias = true; color = 0xFF000000.toInt() }

    actual var textSize: Float
        get() = font.size
        set(value) { font.size = value }

    actual var color: Int
        get() = paint.color
        set(value) { paint.color = value }

    actual var alpha: Int
        get() = paint.alpha
        set(value) { paint.alpha = value }

    actual fun measureText(text: String): Float = font.measureTextWidth(text)

    internal fun draw(scope: DrawScope, text: String, x: Float, y: Float) {
        val line = TextLine.make(text, font)
        val left = if (align == LabelAlign.Center) x - line.width / 2f else x
        scope.drawContext.canvas.nativeCanvas.drawTextLine(line, left, y, paint)
    }

    private companion object {
        private val regular: Typeface? by lazy { FontMgr.default.matchFamilyStyle(null, FontStyle.NORMAL) }
        private val boldFace: Typeface? by lazy { FontMgr.default.matchFamilyStyle(null, FontStyle.BOLD) }
        fun typeface(bold: Boolean): Typeface? = if (bold) boldFace else regular
    }
}

actual fun DrawScope.drawLabel(text: String, x: Float, y: Float, paint: LabelPaint) = paint.draw(this, text, x, y)
