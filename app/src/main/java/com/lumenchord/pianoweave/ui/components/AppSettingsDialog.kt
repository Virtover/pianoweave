package com.lumenchord.pianoweave.ui.components

import com.lumenchord.pianoweave.util.isDebuggable
import com.lumenchord.pianoweave.ui.components.settings.LanguageSettings
import com.lumenchord.pianoweave.ui.components.settings.DebugSettingsSection
import com.lumenchord.pianoweave.ui.theme.onKeyButton
import com.lumenchord.pianoweave.ui.theme.keyButtonContainer
import com.lumenchord.pianoweave.ui.theme.goldLeaf
import android.content.Context
import com.lumenchord.pianoweave.ui.theme.PillShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.str
import com.lumenchord.pianoweave.billing.APP_LOCALE
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.lumenchord.pianoweave.ui.components.settings.AboutSettingsSection
import com.lumenchord.pianoweave.ui.components.settings.AccountSettingsSection
import com.lumenchord.pianoweave.ui.components.settings.DeveloperSettingsSection
import com.lumenchord.pianoweave.ui.theme.AppThemeManager
import com.lumenchord.pianoweave.ui.viewmodel.PianoWeaveViewModel

@Composable
fun AppSettingsDialog(
    viewModel: PianoWeaveViewModel,
    context: Context,
    onDismiss: () -> Unit,
    onSimulateUpdate: () -> Unit,
    onOpenWalkthrough: () -> Unit
) {
    // Read straight from the ViewModel: switching Night / Day changes the theme too
    val selectedThemeId = viewModel.selectedThemeId
    var showSignOutConfirm by remember { mutableStateOf(false) }
    val previewTheme = AppThemeManager.getTheme(selectedThemeId)

    // On a phone its own width, the same on every phone (see settingsDialogWidth); tablets as they were
    val isPhone = isPhoneForSettings()
    val phoneWidth = settingsDialogWidth()
    Dialog(onDismissRequest = onDismiss, properties = settingsDialogProperties()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (isPhone) 0.dp else 8.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            DialogSurface(
                light = previewTheme.primaryColor,
                modifier = Modifier
                    .then(if (isPhone) Modifier.width(phoneWidth) else Modifier.fillMaxWidth(0.98f))
                    .heightIn(max = 580.dp),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiaryContainer)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    DialogHeader(
                        title = str(R.string.comp_settings_title),
                        icon = Icons.Default.Settings,
                        onClose = onDismiss,
                        titleColor = previewTheme.primaryColor
                    )
                    Spacer(Modifier.height(14.dp))

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // --- Google Account Section ---
                        AccountSettingsSection(
                            viewModel = viewModel,
                            context = context,
                            previewTheme = previewTheme,
                            onShowSignOutConfirm = { showSignOutConfirm = true }
                        )

                        if (viewModel.isDeveloper) {
                            DeveloperSettingsSection(
                                viewModel = viewModel,
                                context = context,
                                previewTheme = previewTheme,
                                onOpenPanel = {
                                    onDismiss()
                                    viewModel.openDeveloperPanel()
                                }
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f))

                        // --- App Theme Section ---
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Default.Palette,
                                contentDescription = null,
                                tint = previewTheme.primaryColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = str(R.string.comp_settings_app_theme).uppercase(APP_LOCALE),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                            Text(
                                text = str(R.string.comp_settings_app_theme_name, previewTheme.name),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = FontWeight.Bold,
                                color = previewTheme.primaryColor,
                                autoSize = wholeWords(MaterialTheme.typography.labelSmall.fontSize)
                            )
                        }

                        AppThemeGrid(
                            selectedThemeId = selectedThemeId,
                            onSelectTheme = { themeId ->
                                viewModel.setSelectedTheme(context, themeId)
                            },
                            light = rememberLightThemeControl(viewModel, context)
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f))

                        // --- Language ---
                        androidx.activity.compose.LocalActivity.current?.let { LanguageSettings(it, previewTheme) }

                        HorizontalDivider(color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f))

                        // --- About Section (Discord, privacy policy) ---
                        AboutSettingsSection(
                            context = context,
                            previewTheme = previewTheme,
                            discordLink = viewModel.discordLink,
                            isSignedIn = viewModel.isGoogleSignedIn,
                            onOpenWalkthrough = onOpenWalkthrough
                        )

                        // Critical server messages moved off the Learn screen, so they can still be read
                        AnnouncementSettingsSection(previewTheme = previewTheme)

                        // Debug builds only, heading and divider included: release builds show nothing of it
                        if (context.isDebuggable) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f))
                            DebugSettingsSection(
                                context = context,
                                previewTheme = previewTheme,
                                onSimulateUpdate = onSimulateUpdate,
                                isIgnoringAccountProgress = viewModel.isIgnoringAccountProgress,
                                onSetIgnoringAccountProgress = { viewModel.setIgnoringAccountProgress(context, it) },
                                headerPillLabel = viewModel.headerPillOverride.label,
                                onCycleHeaderPill = { viewModel.cycleHeaderPill(context) },
                                isLightThemeUnlocked = viewModel.isLightThemeUnlocked,
                                onResetLightTheme = { viewModel.resetLightThemeUnlock(context) },
                                onResetVerseOfLight = { viewModel.resetVerseOfLight(context) },
                                onResetPianoRollTips = { viewModel.resetPianoRollTips(context) },
                                debugServerEnabled = viewModel.debugServerEnabled,
                                debugServerUrl = viewModel.debugServerUrl,
                                debugServerName = viewModel.debugServerName,
                                debugServerPassword = viewModel.debugServerPassword,
                                onSetDebugServer = { enabled, url, name, password -> viewModel.setDebugServer(context, enabled, url, name, password) }
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    AccentButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .goldLeaf(previewTheme),
                        shape = PillShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = previewTheme.keyButtonContainer,
                            contentColor = if (previewTheme.fill != null) previewTheme.onKeyButton
                            else if (previewTheme.isLightAccent) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Text(str(R.string.common_done), fontWeight = FontWeight.Black, fontSize = 14.sp)
                    }
                }
            }
        }
    }

    // Cloud Sync Dialogs (confirmation, progress, error)
    CloudSyncDialogs(viewModel = viewModel, context = context)

    if (showSignOutConfirm) {
        Dialog(onDismissRequest = { showSignOutConfirm = false }) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth(0.98f)
                        .wrapContentHeight(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiaryContainer)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = str(R.string.comp_signout_title),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = previewTheme.primaryColor
                            )
                            IconButton(
                                onClick = { showSignOutConfirm = false },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = str(R.string.common_close),
                                    tint = MaterialTheme.colorScheme.tertiary
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f))

                        Text(
                            text = str(R.string.comp_signout_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            lineHeight = 20.sp
                        )

                        Spacer(Modifier.height(4.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            GrowingButton {
                                AccentButton(
                                    onClick = { showSignOutConfirm = false },
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .heightIn(min = 46.dp),
                                    shape = PillShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = previewTheme.primaryColor,
                                        contentColor = if (previewTheme.isLightAccent) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onPrimary
                                    )
                                ) {
                                    Text(
                                        text = str(R.string.common_cancel),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        maxLines = 2,
                                        textAlign = TextAlign.Center,
                                        autoSize = wholeWords(13.sp)
                                    )
                                }
                            }

                            GrowingButton {
                                DangerButton(
                                    onClick = {
                                        showSignOutConfirm = false
                                        viewModel.signOutGoogle(context)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .heightIn(min = 46.dp),
                                    shape = PillShape
                                ) {
                                    Text(
                                        text = str(R.string.comp_signout_button),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        maxLines = 2,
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
}

/** The picker's light-theme part, backed by the ViewModel. */
@Composable
fun rememberLightThemeControl(viewModel: PianoWeaveViewModel, context: Context): LightThemeControl =
    LightThemeControl(
        isUnlocked = viewModel.isLightThemeUnlocked,
        // Found: straight into the day ("and there was light")
        onUnlock = { viewModel.unlockLightTheme(context).also { if (it) viewModel.setLightTheme(context, true) } },
        onSetLight = { viewModel.setLightTheme(context, it) }
    )
