package com.lumenchord.pianoweave.ui.screens.pianoroll

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme
import androidx.compose.ui.res.stringResource
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.str
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.unit.sp

/** The walkthrough's invite: [onOpen] opens it, [onHide] retires the invite. */
internal class ToolbarInvite(val onOpen: () -> Unit, val onHide: () -> Unit)

/**
 * The piano roll's walkthrough offered in one quiet line, "New here? See how it works ›", with a faint close mark
 * after it, while the song is paused. In portrait it sits on the stage under the toolbar ([onStage]: a soft shadow of
 * the stage keeps it readable over the notes); in landscape it takes the title's place in the toolbar. Only the
 * words open the walkthrough; any other tap plays the song as always.
 */
@Composable
internal fun PianoRollInvite(invite: ToolbarInvite, onStage: Boolean, modifier: Modifier = Modifier) {
    val appTheme = LocalAppTheme.current
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    // A little quieter than the accent: the muted text colour warmed well toward gold (by night too, where it was
    // too faint against the dark stage)
    val tone = lerp(muted, appTheme.primaryColor, if (appTheme.isLight) 0.62f else 0.6f)
        .copy(alpha = if (appTheme.isLight) 0.95f else 0.9f)
    val shade = ColorBg.copy(alpha = 0.95f)

    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Row(
            modifier = Modifier
                .weight(1f, fill = false)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = invite.onOpen)
                .semantics(mergeDescendants = true) {
                    contentDescription = str(R.string.roll_invite_description)
                    role = Role.Button
                }
                .padding(horizontal = if (onStage) 10.dp else 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.AutoStories, contentDescription = null, tint = tone, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.roll_invite),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Medium,
                    shadow = if (onStage) Shadow(color = shade, blurRadius = 10f) else null
                ),
                color = tone,
                maxLines = 1,
                softWrap = false,
                // A longer line in another language gets smaller instead of being cut
                autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = MaterialTheme.typography.labelLarge.fontSize)
            )
        }
        // Its own small target, apart from the words, so hiding never opens the walkthrough by mistake
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .clickable(onClick = invite.onHide, onClickLabel = stringResource(R.string.roll_invite_hide))
                .semantics { contentDescription = str(R.string.roll_invite_hide_description) },
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Close, contentDescription = null, tint = muted.copy(alpha = 0.45f), modifier = Modifier.size(14.dp))
        }
    }
}
