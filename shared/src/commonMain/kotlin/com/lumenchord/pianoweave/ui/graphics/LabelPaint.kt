package com.lumenchord.pianoweave.ui.graphics

import androidx.compose.ui.graphics.drawscope.DrawScope

/** Where a label's x is: its left end or its middle. */
enum class LabelAlign { Left, Center }

/**
 * The paint of short labels drawn straight onto a canvas (note names, bar numbers), for drawing that measures and
 * places many labels a frame. Android draws them with its own Paint, as before; iOS with Skia.
 */
expect class LabelPaint(bold: Boolean = false, align: LabelAlign = LabelAlign.Center) {
    var textSize: Float

    /** ARGB; setting it also sets [alpha] to the colour's own, as Android's Paint does. */
    var color: Int

    /** 0..255. */
    var alpha: Int

    fun measureText(text: String): Float
}

/** Draws [text] with its baseline at [y], and at [x] as the paint's alignment says. */
expect fun DrawScope.drawLabel(text: String, x: Float, y: Float, paint: LabelPaint)
