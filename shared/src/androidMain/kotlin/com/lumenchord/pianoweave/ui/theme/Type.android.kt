package com.lumenchord.pianoweave.ui.theme

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.lumenchord.pianoweave.shared.R

@OptIn(ExperimentalTextApi::class)
internal actual fun commissionerFont(weight: FontWeight, variation: FontVariation.Settings): Font =
    Font(R.font.commissioner, weight = weight, variationSettings = variation)

internal actual fun loraFont(): Font = Font(R.font.lora)
