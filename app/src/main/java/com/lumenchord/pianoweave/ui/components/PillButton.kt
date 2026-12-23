package com.lumenchord.pianoweave.ui.components

import com.lumenchord.pianoweave.ui.theme.AppThemeManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * A small rounded button with a soft tint of [tint] behind an icon and a label: for secondary actions
 * that should be easy to find but not compete with the screen's main button.
 */
@Composable
fun PillButton(
    onClick: () -> Unit,
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.secondary,
    iconTint: Color = tint,
    height: Dp = 34.dp,
    trailing: (@Composable RowScope.() -> Unit)? = null
) {
    GrowingButton {
        Surface(
            onClick = onClick,
            // A minimum, so a longer word in another language wraps to a second line instead of being cut
            modifier = modifier.heightIn(min = height),
            shape = RoundedCornerShape(percent = 50),
            color = tint.copy(alpha = 0.10f),
            border = BorderStroke(1.dp, tint.copy(alpha = 0.22f))
        ) {
            Row(
                modifier = Modifier.padding(start = 12.dp, end = if (trailing != null) 10.dp else 14.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(16.dp))
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    // By day the label in the accent like its icon: ink there looked too black on the light pill
                    color = if (AppThemeManager.isLight) tint else MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                trailing?.invoke(this)
            }
        }
    }
}
