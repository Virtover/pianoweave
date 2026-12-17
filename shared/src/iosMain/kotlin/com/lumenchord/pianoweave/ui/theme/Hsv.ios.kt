package com.lumenchord.pianoweave.ui.theme

actual fun colorToHsv(argb: Int, hsv: FloatArray) = skiaColorToHsv(argb, hsv)

actual fun hsvToColor(hsv: FloatArray): Int = skiaHsvToColor(hsv)
