package com.lumenchord.pianoweave.ui.screens.pianoroll

import com.lumenchord.pianoweave.ui.theme.LocalAppTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val ColorBg: Color
    @Composable get() = MaterialTheme.colorScheme.background

val ColorSurface: Color
    @Composable get() = MaterialTheme.colorScheme.surface

val ColorSlate: Color
    @Composable get() = MaterialTheme.colorScheme.tertiaryContainer

val ColorTextDim: Color
    @Composable get() = MaterialTheme.colorScheme.tertiary

/** Behind a short notice over the stage: a dark veil at night, a sunlit card by day. */
val ColorOverlay: Color
    @Composable get() = if (LocalAppTheme.current.isLight) MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
    else Color.Black.copy(alpha = 0.7f)

val ColorKeyWhite = Color(0xFFE6E6E6)
val ColorKeyBlack = Color(0xFF030507)
