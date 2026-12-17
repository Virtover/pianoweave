package com.lumenchord.pianoweave.ui.theme

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import com.lumenchord.pianoweave.util.bundledFile

// The same font files as Android's, copied into the app bundle by the Xcode project

private val commissioner: ByteArray by lazy { bundledFile("commissioner", "ttf") }
private val lora: ByteArray by lazy { bundledFile("lora", "ttf") }

@OptIn(ExperimentalTextApi::class)
internal actual fun commissionerFont(weight: FontWeight, variation: FontVariation.Settings): Font =
    Font("Commissioner-${weight.weight}", commissioner, weight, variationSettings = variation)

internal actual fun loraFont(): Font = Font("Lora", lora)
