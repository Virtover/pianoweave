package com.lumenchord.pianoweave.ui.components
import androidx.compose.ui.text.style.TextAlign
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.str

import android.content.Context
import com.lumenchord.pianoweave.ui.theme.PillShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme
import com.lumenchord.pianoweave.ui.viewmodel.PianoWeaveViewModel

@Composable
fun CloudSyncDialogs(
    viewModel: PianoWeaveViewModel,
    context: Context
) {
    val appTheme = LocalAppTheme.current
    val colorSurface = MaterialTheme.colorScheme.surface
    val colorPrimary = appTheme.primaryColor
    val colorSlate = MaterialTheme.colorScheme.tertiaryContainer

    // Turn ON Cloud Sync Confirmation Dialog
    if (viewModel.showTurnOnCloudSyncConfirmDialog) {
        Dialog(onDismissRequest = { viewModel.showTurnOnCloudSyncConfirmDialog = false }) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                DialogSurface(
                    light = colorPrimary,
                    modifier = Modifier
                        .fillMaxWidth(0.98f)
                        .wrapContentHeight(),
                    shape = RoundedCornerShape(20.dp),
                    color = colorSurface,
                    border = BorderStroke(1.dp, colorSlate)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        DialogHeader(
                            title = str(R.string.comp_sync_on_title),
                            icon = Icons.Default.Cloud,
                            onClose = { viewModel.showTurnOnCloudSyncConfirmDialog = false },
                            titleColor = colorPrimary
                        )

                        Text(
                            text = str(R.string.comp_sync_on_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            lineHeight = 22.sp
                        )

                        Spacer(Modifier.height(4.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.showTurnOnCloudSyncConfirmDialog = false },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .heightIn(min = 46.dp),
                                shape = PillShape,
                                border = BorderStroke(1.dp, colorSlate)
                            ) {
                                Text(
                                    text = str(R.string.common_cancel),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    autoSize = wholeWords(13.sp),
                                    textAlign = TextAlign.Center
                                )
                            }

                            AccentButton(
                                onClick = { viewModel.enableCloudSync(context) },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .heightIn(min = 46.dp),
                                shape = PillShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colorPrimary,
                                    contentColor = if (appTheme.isLightAccent) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                Text(
                                    text = str(R.string.comp_sync_turn_on),
                                    fontWeight = FontWeight.Black,
                                    fontSize = 13.sp,
                                    autoSize = wholeWords(13.sp),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Turn OFF Cloud Sync Confirmation Dialog
    if (viewModel.showTurnOffCloudSyncConfirmDialog) {
        Dialog(onDismissRequest = { viewModel.showTurnOffCloudSyncConfirmDialog = false }) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                DialogSurface(
                    light = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .fillMaxWidth(0.98f)
                        .wrapContentHeight(),
                    shape = RoundedCornerShape(20.dp),
                    color = colorSurface,
                    border = BorderStroke(1.dp, colorSlate)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        DialogHeader(
                            title = str(R.string.comp_sync_off_title),
                            icon = Icons.Default.CloudOff,
                            onClose = { viewModel.showTurnOffCloudSyncConfirmDialog = false },
                            titleColor = MaterialTheme.colorScheme.error
                        )

                        Text(
                            text = str(R.string.comp_sync_off_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            lineHeight = 22.sp
                        )

                        Spacer(Modifier.height(4.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AccentButton(
                                onClick = { viewModel.showTurnOffCloudSyncConfirmDialog = false },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .heightIn(min = 46.dp),
                                shape = PillShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colorPrimary,
                                    contentColor = if (appTheme.isLightAccent) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                Text(
                                    text = str(R.string.comp_sync_keep_on),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    autoSize = wholeWords(13.sp),
                                    textAlign = TextAlign.Center
                                )
                            }

                            DangerButton(
                                onClick = { viewModel.disableCloudSync(context) },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .heightIn(min = 46.dp),
                                shape = PillShape
                            ) {
                                Text(
                                    text = str(R.string.comp_sync_turn_off),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    autoSize = wholeWords(13.sp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Cloud Syncing Progress Overlay
    if (viewModel.isCloudSyncing) {
        Dialog(
            onDismissRequest = { },
            properties = DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false
            )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                DialogSurface(
                    light = colorPrimary,
                    modifier = Modifier
                        .fillMaxWidth(0.98f)
                        .wrapContentHeight(),
                    shape = RoundedCornerShape(20.dp),
                    color = colorSurface,
                    border = BorderStroke(1.dp, colorSlate)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        DialogHeader(
                            title = str(R.string.comp_sync_progress_title),
                            icon = Icons.Default.Sync,
                            onClose = null,
                            titleColor = colorPrimary
                        )

                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = colorPrimary,
                            trackColor = colorSlate
                        )

                        Text(
                            text = viewModel.cloudSyncProgressText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            lineHeight = 22.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }

    // Cloud Sync Error Dialog
    if (viewModel.showCloudSyncErrorDialog) {
        Dialog(onDismissRequest = { viewModel.showCloudSyncErrorDialog = false }) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                DialogSurface(
                    light = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .fillMaxWidth(0.98f)
                        .wrapContentHeight(),
                    shape = RoundedCornerShape(20.dp),
                    color = colorSurface,
                    border = BorderStroke(1.dp, colorSlate)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        DialogHeader(
                            title = str(R.string.comp_sync_failed_title),
                            icon = Icons.Default.ErrorOutline,
                            onClose = { viewModel.showCloudSyncErrorDialog = false },
                            titleColor = MaterialTheme.colorScheme.error
                        )

                        Text(
                            text = viewModel.cloudSyncError ?: str(R.string.comp_sync_failed_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            lineHeight = 22.sp,
                            modifier = Modifier
                                .heightIn(max = 240.dp)
                                .verticalScroll(rememberScrollState())
                        )

                        Spacer(Modifier.height(4.dp))

                        GrowingButton {
                            Row(
                                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { viewModel.showCloudSyncErrorDialog = false },
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .heightIn(min = 46.dp),
                                    shape = PillShape,
                                    border = BorderStroke(1.dp, colorSlate)
                                ) {
                                    Text(
                                        text = str(R.string.common_close),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        autoSize = wholeWords(13.sp),
                                        textAlign = TextAlign.Center
                                    )
                                }

                                AccentButton(
                                    onClick = {
                                        viewModel.showCloudSyncErrorDialog = false
                                        viewModel.enableCloudSync(context)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .heightIn(min = 46.dp),
                                    shape = PillShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colorPrimary,
                                        contentColor = if (appTheme.isLightAccent) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onPrimary
                                    )
                                ) {
                                    Text(
                                        text = str(R.string.common_retry),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        autoSize = wholeWords(13.sp),
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
