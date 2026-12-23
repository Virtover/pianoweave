package com.lumenchord.pianoweave.update

import com.lumenchord.pianoweave.str
import com.lumenchord.pianoweave.R
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.lumenchord.pianoweave.ui.components.AccentButton
import com.lumenchord.pianoweave.ui.components.DialogHeader
import com.lumenchord.pianoweave.ui.components.DialogSurface
import com.lumenchord.pianoweave.ui.components.cardWash
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme
import com.lumenchord.pianoweave.ui.theme.PillShape

/**
 * The GitHub update's UI: the offer and install-permission dialogs, a progress card while downloading and checking,
 * messages in [snackbarHost], and Android's install prompt started from here (the activity is in front).
 */
@Composable
fun AppUpdateNotices(snackbarHost: SnackbarHostState) {
    val context = LocalContext.current
    val state = AppUpdates.state

    val confirmLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { }
    val confirmation = AppUpdates.pendingConfirmation
    LaunchedEffect(confirmation) {
        if (confirmation != null) {
            AppUpdates.confirmationStarted()
            runCatching { confirmLauncher.launch(confirmation) }
                .onFailure { AppUpdates.onInstallFinished(false, str(R.string.update_prompt_not_opened)) }
        }
    }

    LaunchedEffect(state) {
        when (state) {
            is AppUpdates.State.Installing -> {
                snackbarHost.showSnackbar(str(R.string.update_confirm_in_prompt), duration = SnackbarDuration.Short)
                AppUpdates.endPreview()
            }
            is AppUpdates.State.Failed -> {
                snackbarHost.showSnackbar(state.message, actionLabel = str(R.string.common_ok), duration = SnackbarDuration.Long)
                AppUpdates.dismiss()
            }
            is AppUpdates.State.NothingNewer -> {
                snackbarHost.showSnackbar(state.message, duration = SnackbarDuration.Short)
                AppUpdates.dismiss()
            }
            else -> Unit
        }
    }

    when (state) {
        is AppUpdates.State.Offer -> UpdateDialog(
            title = stringResource(R.string.update_available),
            icon = Icons.Default.SystemUpdate,
            onDismiss = { AppUpdates.later(context, state.update) },
            dismissLabel = stringResource(R.string.update_later),
            confirmLabel = stringResource(R.string.update_install),
            onConfirm = { AppUpdates.accept(context, state.update) }
        ) {
            DialogText(stringResource(R.string.update_offer_text, state.update.title))
            if (state.update.notes.isNotBlank()) {
                Text(
                    text = state.update.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .heightIn(max = 220.dp)
                        .verticalScroll(rememberScrollState())
                )
            }
        }
        is AppUpdates.State.NeedsPermission -> UpdateDialog(
            title = stringResource(R.string.update_allow_title),
            icon = Icons.Default.Security,
            onDismiss = AppUpdates::cancelPermission,
            dismissLabel = stringResource(R.string.common_not_now),
            confirmLabel = stringResource(R.string.update_open_settings),
            onConfirm = { AppUpdates.openInstallPermissionSettings(context) }
        ) {
            DialogText(stringResource(R.string.update_allow_text))
            Text(
                text = stringResource(R.string.update_allow_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        is AppUpdates.State.Downloading -> ProgressCard(
            stringResource(R.string.update_downloading, state.update.title, (state.progress * 100).toInt()), state.progress
        )
        is AppUpdates.State.Verifying -> ProgressCard(stringResource(R.string.update_checking), null)
        else -> Unit
    }
}

@Composable
private fun DialogText(text: String) = Text(
    text = text,
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurface,
    lineHeight = 22.sp
)

/** A non-blocking card at the bottom: touches around it reach the app. Only downloads can be cancelled. */
@Composable
private fun ProgressCard(message: String, progress: Float?) {
    val gold = LocalAppTheme.current.primaryColor
    Popup(alignment = Alignment.BottomCenter, properties = PopupProperties(focusable = false)) {
        Surface(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 88.dp)
                .widthIn(max = 480.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
            shadowElevation = 6.dp
        ) {
            Column(Modifier.cardWash(gold).padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f).padding(vertical = 10.dp)
                    )
                    if (progress != null) {
                        TextButton(onClick = AppUpdates::cancelDownload) {
                            Text(stringResource(R.string.common_cancel), fontWeight = FontWeight.Bold, color = gold)
                        }
                    }
                }
                val barModifier = Modifier.fillMaxWidth().padding(end = 10.dp)
                if (progress != null) {
                    LinearProgressIndicator(progress = { progress }, modifier = barModifier, color = gold)
                } else {
                    LinearProgressIndicator(modifier = barModifier, color = gold)
                }
            }
        }
    }
}

/** A dialog in the app's pattern (see MicPermissionDialog): header, text, and two pill buttons. */
@Composable
private fun UpdateDialog(
    title: String,
    icon: ImageVector,
    onDismiss: () -> Unit,
    dismissLabel: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val appTheme = LocalAppTheme.current
    val colorGold = appTheme.primaryColor
    val colorSlate = MaterialTheme.colorScheme.tertiaryContainer

    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            DialogSurface(
                light = colorGold,
                modifier = Modifier.fillMaxWidth(0.98f).wrapContentHeight(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, colorSlate)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    DialogHeader(title = title, icon = icon, onClose = onDismiss, titleColor = colorGold)
                    content()
                    Row(
                        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 46.dp),
                            shape = PillShape,
                            border = BorderStroke(1.dp, colorSlate),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = dismissLabel,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                        }
                        AccentButton(
                            onClick = onConfirm,
                            modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 46.dp),
                            shape = PillShape,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colorGold,
                                contentColor = if (appTheme.isLightAccent) MaterialTheme.colorScheme.surface
                                else MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Text(text = confirmLabel, fontWeight = FontWeight.Black, fontSize = 13.sp, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}
