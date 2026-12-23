package com.lumenchord.pianoweave.ui.screens.learn

import com.lumenchord.pianoweave.plural
import com.lumenchord.pianoweave.str
import com.lumenchord.pianoweave.R
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.lumenchord.pianoweave.billing.AccountTitle
import com.lumenchord.pianoweave.ui.components.DialogHeader
import com.lumenchord.pianoweave.ui.components.DialogSurface
import com.lumenchord.pianoweave.ui.components.wholeWords
import com.lumenchord.pianoweave.ui.theme.Ink
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme
import com.lumenchord.pianoweave.ui.theme.PillShape
import com.lumenchord.pianoweave.ui.theme.SupportRose

/** "45 minutes", "1.5 minutes": a limit as the dialog says it. */
internal fun videoMinutesText(minutes: Float): String {
    val whole = minutes.toInt()
    if (minutes == whole.toFloat()) return plural(R.plurals.title_minutes, whole)
    return str(R.string.title_minutes_fraction, "%.1f".format(java.util.Locale.US, minutes))
}

/**
 * The account's title, opened from [TitleBalancePill]: the title large and warm, the administrator's reason, what it
 * gives, and the Support button while the official server charges for nothing (no text with it); [onOpenShop]
 * (a billed server and a title without unlimited transcription) adds a way to the shop.
 */
@Composable
internal fun TitleDialog(
    title: AccountTitle,
    maxVideoMinutes: Float?,
    supportUrl: String?,
    /** The Support button, only while the official server charges for nothing; never a text with it. */
    showSupport: Boolean,
    onOpenShop: (() -> Unit)?,
    context: Context,
    onDismiss: () -> Unit
) {
    val appTheme = LocalAppTheme.current
    val colorGold = appTheme.primaryColor
    val accent = MaterialTheme.colorScheme.secondary
    val colorSlate = MaterialTheme.colorScheme.tertiaryContainer
    val shownTitle = title.title ?: str(R.string.shop_unlimited)

    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            DialogSurface(
                light = colorGold,
                modifier = Modifier
                    .fillMaxWidth(0.98f)
                    .wrapContentHeight(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                contentColor = Ink,
                border = BorderStroke(1.dp, colorSlate)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    DialogHeader(
                        title = str(R.string.title_dialog_title),
                        icon = Icons.Rounded.Diamond,
                        onClose = onDismiss
                    )

                    Text(
                        text = shownTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Black,
                        color = colorGold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { heading() }
                    )

                    title.reason?.let { reason ->
                        Text(
                            text = str(R.string.title_reason_quote, reason),
                            style = MaterialTheme.typography.bodyLarge,
                            fontStyle = FontStyle.Italic,
                            color = Ink.copy(alpha = 0.85f),
                            textAlign = TextAlign.Center,
                            lineHeight = 24.sp,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Text(
                        text = str(R.string.title_thanks),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Ink.copy(alpha = 0.9f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (title.unlimited || maxVideoMinutes != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (title.unlimited) TitlePerk(Icons.Rounded.AllInclusive, str(R.string.plan_unlimited_transcriptions), accent)
                            maxVideoMinutes?.let { TitlePerk(Icons.Rounded.Timer, str(R.string.title_perk_videos, videoMinutesText(it)), accent) }
                        }
                    }

                    HorizontalDivider(color = colorSlate.copy(alpha = 0.6f))

                    val canSupport = showSupport && !supportUrl.isNullOrBlank()

                    if (onOpenShop != null) {
                        OutlinedButton(
                            onClick = onOpenShop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 46.dp),
                            shape = PillShape,
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = accent)
                        ) {
                            Icon(Icons.Rounded.ShoppingBag, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(str(R.string.title_open_shop), fontWeight = FontWeight.Bold, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f, fill = false))
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .heightIn(min = 46.dp),
                            shape = PillShape,
                            border = BorderStroke(1.dp, colorSlate),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Ink)
                        ) {
                            Text(str(R.string.common_close), fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 2, textAlign = TextAlign.Center)
                        }

                        if (canSupport) {
                            Button(
                                onClick = {
                                    try {
                                        var url = supportUrl!!.trim()
                                        if (!url.startsWith("http://") && !url.startsWith("https://")) url = "https://$url"
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    } catch (_: Exception) {}
                                    onDismiss()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .heightIn(min = 46.dp),
                                shape = PillShape,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = SupportRose.button, contentColor = Color.White)
                            ) {
                                Icon(Icons.Default.Favorite, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = str(R.string.support_button),
                                    fontWeight = FontWeight.Black,
                                    fontSize = 13.sp,
                                    maxLines = 2,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.weight(1f, fill = false),
                                    autoSize = wholeWords(13.sp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** One thing the title gives, with its icon; read as one line by screen readers. */
@Composable
private fun TitlePerk(icon: ImageVector, text: String, tint: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = Ink)
    }
}
