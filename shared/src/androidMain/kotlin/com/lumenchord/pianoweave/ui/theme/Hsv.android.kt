package com.lumenchord.pianoweave.ui.theme

actual fun colorToHsv(argb: Int, hsv: FloatArray) = android.graphics.Color.colorToHSV(argb, hsv)

actual fun hsvToColor(hsv: FloatArray): Int = android.graphics.Color.HSVToColor(hsv)
