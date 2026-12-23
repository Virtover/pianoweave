package com.lumenchord.pianoweave.ui.screens.learn

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.heightIn
import com.lumenchord.pianoweave.str
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.ui.components.AccentButton
import com.lumenchord.pianoweave.ui.components.DialogHeroHeader
import com.lumenchord.pianoweave.ui.components.GrowingButton
import com.lumenchord.pianoweave.ui.components.wholeWords
import com.lumenchord.pianoweave.ui.theme.Ink
import com.lumenchord.pianoweave.ui.components.DialogSurface
import androidx.compose.foundation.BorderStroke
import com.lumenchord.pianoweave.ui.theme.PillShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.lumenchord.pianoweave.ui.components.appendLink
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme
import com.lumenchord.pianoweave.util.AppLinks

/**
 * Shown before the first transcription, and again whenever the Terms change. [explainPianoOnly] adds what a
 * transcription leaves out, for servers without arrangements, where no choice dialog has said it already.
 */
@Composable
internal fun TranscriptionTermsDialog(
    explainPianoOnly: Boolean,
    onAgree: () -> Unit,
    onDismiss: () -> Unit
) {
    val appTheme = LocalAppTheme.current
    val colorSurface = MaterialTheme.colorScheme.surface
    val colorGold = appTheme.primaryColor
    val colorSlate = MaterialTheme.colorScheme.tertiaryContainer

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
                color = colorSurface,
                contentColor = Ink,
                border = BorderStroke(1.dp, colorSlate)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Stacked: beside the badge and close button the title wrapped onto two lines on phones
                    DialogHeroHeader(
                        title = str(R.string.terms_title),
                        icon = Icons.Default.Gavel,
                        onClose = onDismiss,
                        titleColor = colorGold
                    )

                    Text(
                        text = buildAnnotatedString {
                            if (explainPianoOnly) {
                                append(str(R.string.terms_piano_only))
                                append("\n\n")
                            }
                            // The sentence stays whole; the link is found by its words
                            val link = str(R.string.terms_link)
                            val sentence = str(R.string.terms_agree_sentence, link)
                            val at = sentence.indexOf(link)
                            if (at < 0) append(sentence) else {
                                append(sentence.substring(0, at))
                                appendLink(link, AppLinks.TERMS_OF_SERVICE, colorGold)
                                append(sentence.substring(at + link.length))
                            }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = Ink.copy(alpha = 0.85f),
                        lineHeight = 20.sp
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
                                border = BorderStroke(1.dp, colorSlate),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Ink)
                            ) {
                                Text(
                                    text = str(R.string.common_cancel),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    maxLines = 3,
                                    textAlign = TextAlign.Center,
                                    autoSize = wholeWords(13.sp)
                                )
                            }
                        }

                        GrowingButton {
                            AccentButton(
                                onClick = onAgree,
                                modifier = Modifier
                                    .weight(1.4f)
                                    .heightIn(min = 46.dp),
                                shape = PillShape,
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colorGold,
                                    contentColor = if (appTheme.isLightAccent) Color.Black else Color.White
                                )
                            ) {
                                Text(
                                    text = str(R.string.terms_agree),
                                    fontWeight = FontWeight.Black,
                                    fontSize = 13.sp,
                                    maxLines = 3,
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
