package com.lumenchord.pianoweave.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonElevation
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme
import com.lumenchord.pianoweave.ui.theme.goldLeaf
import com.lumenchord.pianoweave.ui.theme.onKeyButton

/**
 * A [Button] that gives a button filled with the theme's accent the theme's lit fill and soft glow
 * ([com.lumenchord.pianoweave.ui.theme.AppTheme.fill]: gold leaf by day, the accent lit from above by night), so every
 * accent button in the app shines the same way. Any other button is exactly a [Button].
 */
@Composable
fun AccentButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.shape,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    elevation: ButtonElevation? = ButtonDefaults.buttonElevation(),
    border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource? = null,
    /** Below 1 where several lit buttons sit together (see goldLeaf). */
    glowStrength: Float = 1f,
    content: @Composable RowScope.() -> Unit
) {
    val theme = LocalAppTheme.current
    val isLeaf = enabled && theme.fill != null && colors.containerColor == theme.primaryColor
    Button(
        onClick = onClick,
        modifier = if (isLeaf) modifier.goldLeaf(theme, shape, glowStrength) else modifier,
        enabled = enabled,
        shape = shape,
        colors = if (isLeaf) colors.copy(containerColor = Color.Transparent, contentColor = theme.onKeyButton) else colors,
        elevation = if (isLeaf) null else elevation,
        border = border,
        contentPadding = contentPadding,
        interactionSource = interactionSource,
        content = content
    )
}

/**
 * Around one button whose height is a least one (`heightIn(min = …)`), so longer or larger words can make it higher: it
 * is then exactly as high as it says or its words need. Without this, Material counts the 48 dp a finger needs as the
 * button's own height, and a small pill grows into a circle. It still answers a touch in all of the 48 dp.
 */
@Composable
fun GrowingButton(button: @Composable () -> Unit) =
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified, content = button)
