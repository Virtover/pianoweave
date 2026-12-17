package com.lumenchord.pianoweave.ui.theme

/**
 * HSV conversions with android.graphics.Color's meaning: [hsv] is hue 0..360, saturation and value 0..1.
 * Android uses android.graphics.Color itself, so its colours stay exactly as they were.
 */
expect fun colorToHsv(argb: Int, hsv: FloatArray)

/** An opaque ARGB colour from [hsv] (hue 0..360, saturation and value 0..1). */
expect fun hsvToColor(hsv: FloatArray): Int

/** Skia's SkRGBToHSV, which android.graphics.Color.colorToHSV runs: the same numbers on every platform. */
internal fun skiaColorToHsv(argb: Int, hsv: FloatArray) {
    val r = (argb shr 16) and 0xFF
    val g = (argb shr 8) and 0xFF
    val b = argb and 0xFF
    val min = minOf(r, g, b)
    val max = maxOf(r, g, b)
    val delta = max - min
    val v = max / 255f
    if (delta == 0) {
        hsv[0] = 0f; hsv[1] = 0f; hsv[2] = v
        return
    }
    val s = delta.toFloat() / max
    var h = when (max) {
        r -> (g - b).toFloat() / delta
        g -> 2f + (b - r).toFloat() / delta
        else -> 4f + (r - g).toFloat() / delta
    }
    h *= 60f
    if (h < 0) h += 360f
    hsv[0] = h; hsv[1] = s; hsv[2] = v
}

/** Skia's SkHSVToColor, which android.graphics.Color.HSVToColor runs. */
internal fun skiaHsvToColor(hsv: FloatArray): Int {
    val s = hsv[1].coerceIn(0f, 1f)
    val v = hsv[2].coerceIn(0f, 1f)
    val value = round255(v)
    // Skia's SkScalarNearlyZero: a grey
    if (s <= 1f / 4096f) return argb(value, value, value)
    val hx = if (hsv[0] < 0 || hsv[0] >= 360f) 0f else hsv[0] / 60f
    val w = kotlin.math.floor(hx)
    val f = hx - w
    val p = round255((1f - s) * v)
    val q = round255((1f - s * f) * v)
    val t = round255((1f - s * (1f - f)) * v)
    return when (w.toInt()) {
        0 -> argb(value, t, p)
        1 -> argb(q, value, p)
        2 -> argb(p, value, t)
        3 -> argb(p, q, value)
        4 -> argb(t, p, value)
        else -> argb(value, p, q)
    }
}

private fun round255(x: Float): Int = kotlin.math.floor(x * 255f + 0.5f).toInt().coerceIn(0, 255)

private fun argb(r: Int, g: Int, b: Int): Int = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
