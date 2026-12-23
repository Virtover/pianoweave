package com.lumenchord.pianoweave.ui.screens.learn

import com.lumenchord.pianoweave.plural
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.heightIn
import com.lumenchord.pianoweave.str
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.ui.components.AccentButton
import com.lumenchord.pianoweave.billing.MIN_BALANCE_TO_TRANSCRIBE
import com.lumenchord.pianoweave.ui.components.GrowingButton
import com.lumenchord.pianoweave.ui.components.wholeWords
import com.lumenchord.pianoweave.ui.theme.Ink
import com.lumenchord.pianoweave.billing.owedMinutes
import com.lumenchord.pianoweave.ui.components.DialogHeader
import com.lumenchord.pianoweave.ui.components.DialogSurface
import androidx.compose.foundation.BorderStroke
import com.lumenchord.pianoweave.ui.theme.PillShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme

@Composable
internal fun NotEnoughCreditsDialog(
    /** Null when the cost isn't known yet (the server measures an upload after receiving it). */
    requiredCredits: Int?,
    availableCredits: Int?,
    /** The server sells plans the user doesn't have: one quiet line says the shop has them too. */
    plansAvailable: Boolean = false,
    onBuyCredits: () -> Unit,
    onDismiss: () -> Unit
) {
    val appTheme = LocalAppTheme.current
    val ColorSurface = MaterialTheme.colorScheme.surface
    val ColorGold = appTheme.primaryColor
    val ColorSlate = MaterialTheme.colorScheme.tertiaryContainer

    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            DialogSurface(
                light = ColorGold,
                modifier = Modifier
                    .fillMaxWidth(0.98f)
                    .wrapContentHeight(),
                shape = RoundedCornerShape(20.dp),
                color = ColorSurface,
                contentColor = Ink,
                border = BorderStroke(1.dp, ColorSlate)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    DialogHeader(
                        title = str(R.string.credits_needed_title),
                        icon = Icons.Default.MonetizationOn,
                        onClose = onDismiss,
                        titleColor = ColorGold
                    )

                    Text(
                        text = notEnoughCreditsText(requiredCredits, availableCredits, plansAvailable),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Ink.copy(alpha = 0.9f),
                        lineHeight = 22.sp
                    )

                    Spacer(Modifier.height(4.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        GrowingButton {
                            OutlinedButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 46.dp),
                                shape = PillShape,
                                border = BorderStroke(1.dp, ColorSlate),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = Ink
                                )
                            ) {
                                Text(
                                    text = str(R.string.common_cancel),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center,
                                    autoSize = wholeWords(13.sp)
                                )
                            }
                        }

                        GrowingButton {
                            AccentButton(
                                onClick = {
                                    onDismiss()
                                    onBuyCredits()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 46.dp),
                                shape = PillShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ColorGold,
                                    contentColor = if (appTheme.isLightAccent) Color.Black else Color.White
                                )
                            ) {
                                Text(
                                    text = str(if (plansAvailable) R.string.credits_needed_open_shop else R.string.credits_needed_buy),
                                    fontWeight = FontWeight.Black,
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center,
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

/** What the transcription needs against what the user has, which can be minutes owed after a refund. */
internal fun notEnoughCreditsText(required: Int?, available: Int?, plansAvailable: Boolean = false): String {
    // The amount the transcription needs, as words for the sentence: "3 credits"
    val needs = required?.let { plural(R.plurals.shop_credits_lower, it) }
    val owed = owedMinutes(available)
    val has = when {
        owed > 0 -> plural(if (needs != null) R.plurals.credits_needed_owed else R.plurals.credits_needed_min_owed, owed, needs ?: "")
        available == null -> str(if (needs != null) R.string.credits_needed_unavailable else R.string.credits_needed_min_unavailable, needs ?: "")
        else -> plural(if (needs != null) R.plurals.credits_needed_have else R.plurals.credits_needed_min_have, available, needs ?: "")
    }
    val offer = str(if (plansAvailable) R.string.credits_needed_offer_plans else R.string.credits_needed_offer_buy)
    return "$has\n\n$offer"
}
