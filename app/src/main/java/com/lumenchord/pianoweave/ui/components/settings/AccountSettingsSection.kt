package com.lumenchord.pianoweave.ui.components.settings

import com.lumenchord.pianoweave.ui.components.AccentButton
import com.lumenchord.pianoweave.ui.components.GrowingButton
import com.lumenchord.pianoweave.ui.components.RowOrColumn
import com.lumenchord.pianoweave.ui.components.SettingToggleRow
import android.content.Context
import com.lumenchord.pianoweave.ui.components.wholeWords
import com.lumenchord.pianoweave.ui.theme.PillShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.str
import com.lumenchord.pianoweave.billing.APP_LOCALE
import androidx.compose.ui.unit.sp
import com.lumenchord.pianoweave.ui.theme.AppTheme
import com.lumenchord.pianoweave.ui.viewmodel.PianoWeaveViewModel

@Composable
fun AccountSettingsSection(
    viewModel: PianoWeaveViewModel,
    context: Context,
    previewTheme: AppTheme,
    onShowSignOutConfirm: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = str(R.string.comp_account_heading).uppercase(APP_LOCALE),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiaryContainer)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp)
            ) {
                val showSignOut = viewModel.isGoogleSignedIn
                val isTranscribing = viewModel.isLoading

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RowOrColumn(6.dp) { part ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = part(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccountCircle,
                                contentDescription = null,
                                tint = previewTheme.primaryColor,
                                modifier = Modifier.size(26.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (viewModel.isGoogleSignedIn) viewModel.googleUserEmail else str(R.string.comp_account_not_signed_in),
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    // Never a long address, which ends in "…"
                                    autoSize = if (viewModel.isGoogleSignedIn) null else wholeWords(13.sp)
                                )
                                Text(
                                    text = if (viewModel.isGoogleSignedIn) str(R.string.comp_account_signed_in) else str(R.string.comp_account_select),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    autoSize = wholeWords(10.sp)
                                )
                            }
                        }

                        if (viewModel.isGoogleSignedIn) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                GrowingButton {
                                    OutlinedButton(
                                        onClick = { viewModel.signInWithGoogle(context) },
                                        enabled = !viewModel.isGoogleAuthLoading && !isTranscribing,
                                        shape = PillShape,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.heightIn(min = 30.dp),
                                        border = BorderStroke(
                                            1.dp,
                                            if (isTranscribing) MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.4f) else MaterialTheme.colorScheme.tertiaryContainer
                                        )
                                    ) {
                                        Text(
                                            text = str(R.string.comp_account_switch),
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            softWrap = false,
                                            fontWeight = FontWeight.Medium,
                                            color = if (isTranscribing) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f) else MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }

                                if (showSignOut) {
                                    GrowingButton {
                                        OutlinedButton(
                                            onClick = onShowSignOutConfirm,
                                            enabled = !isTranscribing,
                                            shape = PillShape,
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                            modifier = Modifier.heightIn(min = 30.dp),
                                            border = BorderStroke(
                                                1.dp,
                                                if (isTranscribing) MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.4f) else MaterialTheme.colorScheme.error
                                            )
                                        ) {
                                            Text(
                                                text = str(R.string.comp_signout_button),
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                softWrap = false,
                                                fontWeight = FontWeight.Medium,
                                                color = if (isTranscribing) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f) else MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            GrowingButton {
                                AccentButton(
                                    onClick = { viewModel.signInWithGoogle(context) },
                                    enabled = !viewModel.isGoogleAuthLoading,
                                    shape = PillShape,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                    modifier = Modifier.heightIn(min = 30.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = previewTheme.primaryColor,
                                        contentColor = if (previewTheme.isLightAccent) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onPrimary
                                    )
                                ) {
                                    if (viewModel.isGoogleAuthLoading) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(12.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                    } else {
                                        Text(str(R.string.comp_account_sign_in), fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1, softWrap = false)
                                    }
                                }
                            }
                        }
                    }

                    if (viewModel.isLoading) {
                        Text(
                            text = str(R.string.comp_account_switch_disabled),
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (viewModel.googleAuthError != null) {
                        Text(
                            text = viewModel.googleAuthError!!,
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = str(R.string.comp_cloud_heading).uppercase(APP_LOCALE),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiaryContainer)
        ) {
            SettingToggleRow(
                title = str(R.string.comp_cloud_title),
                subtitle = if (viewModel.isCloudSyncEnabled) str(R.string.comp_cloud_on) else str(R.string.comp_cloud_off),
                checked = viewModel.isCloudSyncEnabled,
                onCheckedChange = { checked ->
                    if (checked) {
                        viewModel.requestTurnOnCloudSync(context)
                    } else {
                        viewModel.requestTurnOffCloudSync(context)
                    }
                },
                icon = Icons.Default.Cloud,
                accent = previewTheme.primaryColor,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}
