package com.lumenchord.pianoweave.ui.components.settings

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material.icons.filled.Favorite
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Feedback
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.ToggleOff
import androidx.compose.material.icons.filled.ToggleOn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.str
import com.lumenchord.pianoweave.billing.APP_LOCALE
import androidx.compose.ui.unit.sp
import com.lumenchord.pianoweave.ui.components.GrowingButton
import com.lumenchord.pianoweave.ui.components.TermsChangeDialog
import com.lumenchord.pianoweave.ui.components.wholeWords
import com.lumenchord.pianoweave.ui.theme.AppTheme
import com.lumenchord.pianoweave.util.LegalChanges
import com.lumenchord.pianoweave.util.AppLinks
import com.lumenchord.pianoweave.util.isDebuggable
import com.lumenchord.pianoweave.util.openUrl
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun AboutSettingsSection(
    context: Context,
    previewTheme: AppTheme,
    discordLink: String?,
    isSignedIn: Boolean,
    onOpenWalkthrough: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = str(R.string.comp_about_heading).uppercase(APP_LOCALE),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // In-app, so it leads with an arrow rather than the open-in-browser mark
        LinkRow(
            icon = Icons.Default.AutoStories,
            title = str(R.string.comp_about_how_title),
            subtitle = str(R.string.comp_about_how_subtitle),
            previewTheme = previewTheme,
            onClick = onOpenWalkthrough,
            trailingIcon = Icons.AutoMirrored.Filled.KeyboardArrowRight
        )

        if (!discordLink.isNullOrBlank()) {
            LinkRow(
                icon = Icons.Default.Forum,
                title = str(R.string.comp_about_discord_title),
                subtitle = str(R.string.comp_about_discord_subtitle),
                previewTheme = previewTheme,
                onClick = { context.openUrl(discordLink) }
            )
        }

        LinkRow(
            icon = Icons.Default.Feedback,
            title = str(R.string.comp_about_feedback_title),
            subtitle = str(R.string.comp_about_feedback_subtitle),
            previewTheme = previewTheme,
            onClick = { context.openUrl(AppLinks.SUGGESTIONS_AND_BUG_REPORTS) }
        )

        LinkRow(
            icon = Icons.Default.PrivacyTip,
            title = str(R.string.comp_about_privacy_title),
            subtitle = str(R.string.comp_about_privacy_subtitle),
            previewTheme = previewTheme,
            onClick = { context.openUrl(AppLinks.PRIVACY_POLICY) }
        )

        LinkRow(
            icon = Icons.Default.Gavel,
            title = str(R.string.comp_about_terms_title),
            subtitle = str(R.string.comp_about_terms_subtitle),
            previewTheme = previewTheme,
            onClick = { context.openUrl(AppLinks.TERMS_OF_SERVICE) }
        )

        if (isSignedIn) {
            // Kept deliberately low-key; the actual deletion happens on the web page.
            GrowingButton {
                TextButton(
                    onClick = { context.openUrl(AppLinks.ACCOUNT_DELETION) },
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    modifier = Modifier
                        .align(Alignment.End)
                        .heightIn(min = 28.dp)
                ) {
                    Text(
                        text = str(R.string.comp_about_delete_account),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

/**
 * A tappable row with an icon, a title and a one-line subtitle (none if empty), leading somewhere else (in or out of the
 * app). [iconDescription] is for a title that does not say by itself what the row is.
 */
@Composable
internal fun LinkRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    previewTheme: AppTheme,
    onClick: () -> Unit,
    trailingIcon: ImageVector = Icons.AutoMirrored.Filled.OpenInNew,
    iconDescription: String? = null
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiaryContainer)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = iconDescription,
                tint = previewTheme.primaryColor,
                modifier = Modifier.size(24.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    autoSize = wholeWords(13.sp)
                )
                if (subtitle.isNotEmpty()) Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = trailingIcon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
