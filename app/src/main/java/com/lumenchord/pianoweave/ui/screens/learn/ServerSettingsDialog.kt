package com.lumenchord.pianoweave.ui.screens.learn

import androidx.compose.material3.LocalTextStyle
import com.lumenchord.pianoweave.str
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.ui.components.DialogHeader
import com.lumenchord.pianoweave.ui.components.OneLineTitle
import com.lumenchord.pianoweave.ui.components.wholeWords
import com.lumenchord.pianoweave.ui.theme.Ink
import com.lumenchord.pianoweave.ui.components.DialogSurface
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.launch
import com.lumenchord.pianoweave.api.config.AppConfig
import com.lumenchord.pianoweave.util.AppLinks
import com.lumenchord.pianoweave.util.openUrl
import com.lumenchord.pianoweave.ui.viewmodel.PianoWeaveViewModel
import com.lumenchord.pianoweave.ui.viewmodel.ServerStatus
import com.lumenchord.pianoweave.ui.viewmodel.displayText
import com.lumenchord.pianoweave.ui.viewmodel.statusColor

@Composable
internal fun ServerSettingsDialog(
    viewModel: PianoWeaveViewModel,
    context: Context,
    onDismiss: () -> Unit
) {
    var selectedUseCustom by remember { mutableStateOf(viewModel.isCustomServer) }
    var customUrlText by remember { mutableStateOf(viewModel.customServerUrl) }
    var customClientIdText by remember { mutableStateOf(viewModel.customGoogleClientId) }
    var passwordText by remember { mutableStateOf(viewModel.customServerPassword) }
    var isPasswordVisible by remember { mutableStateOf(false) }
    var urlError by remember { mutableStateOf<Int?>(null) }
    var dialogTestStatus by remember { mutableStateOf(ServerStatus.CHECKING) }

    val ColorSurface = MaterialTheme.colorScheme.surface
    val ColorGold = MaterialTheme.colorScheme.secondary
    val ColorSlate = MaterialTheme.colorScheme.tertiaryContainer
    val ColorTextDim = MaterialTheme.colorScheme.tertiary

    LaunchedEffect(viewModel.isLoading) {
        if (viewModel.isLoading) {
            onDismiss()
        }
    }

    val candidateUrl = if (selectedUseCustom && customUrlText.isNotBlank()) {
        var u = customUrlText.trim()
        if (!u.startsWith("http://") && !u.startsWith("https://")) u = "http://$u"
        if (!u.endsWith("/")) u = "$u/"
        u
    } else {
        viewModel.defaultServerUrl
    }

    // The saved password goes along with the test, so a new one is tried as it's typed
    LaunchedEffect(selectedUseCustom, customUrlText, passwordText) {
        if (candidateUrl.isNotBlank()) {
            dialogTestStatus = ServerStatus.CHECKING
            dialogTestStatus = viewModel.testServerConnection(candidateUrl)
        }
    }

    fun validateUrl(useCustom: Boolean, url: String): Boolean {
        if (!useCustom) {
            urlError = null
            return true
        }
        val trimmed = url.trim()
        if (trimmed.isBlank()) {
            urlError = R.string.server_url_empty
            return false
        }
        val lowercase = trimmed.lowercase()
        if (lowercase.contains("://") && !lowercase.startsWith("http://") && !lowercase.startsWith("https://")) {
            urlError = R.string.server_url_scheme
            return false
        }
        urlError = null
        return true
    }

    fun updateSettings(useCustom: Boolean, url: String, clientId: String) {
        selectedUseCustom = useCustom
        customUrlText = url
        customClientIdText = clientId
        validateUrl(useCustom, url)
        viewModel.updateServerSettings(context, useCustom, url, clientId)
    }

    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            DialogSurface(
                light = ColorGold,
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .heightIn(max = 620.dp),
                shape = RoundedCornerShape(20.dp),
                color = ColorSurface,
                contentColor = Ink,
                border = BorderStroke(1.dp, ColorSlate)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        DialogHeader(
                            title = str(R.string.server_title),
                            icon = Icons.Default.Dns,
                            onClose = onDismiss,
                            titleColor = ColorGold
                        )

                        Text(
                            text = str(R.string.server_intro),
                            style = MaterialTheme.typography.bodySmall,
                            color = Ink.copy(alpha = 0.7f),
                            lineHeight = 18.sp
                        )

                        // --- Default Server Card ---
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp)
                        ) {
                            Surface(
                                onClick = {
                                    updateSettings(false, customUrlText, customClientIdText)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp),
                                shape = RoundedCornerShape(12.dp),
                                color = if (!selectedUseCustom) ColorSlate.copy(alpha = 0.4f) else ColorSurface,
                                border = BorderStroke(
                                    1.dp,
                                    if (!selectedUseCustom) ColorGold else ColorSlate
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = !selectedUseCustom,
                                        onClick = {
                                            updateSettings(false, customUrlText, customClientIdText)
                                        },
                                        colors = RadioButtonDefaults.colors(
                                            selectedColor = ColorGold,
                                            unselectedColor = ColorTextDim
                                        )
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = AppConfig.getConfig().name,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            color = Ink
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            // https:// and the trailing slash say nothing here; http:// stays visible as a warning
                                            text = viewModel.defaultServerUrl.removePrefix("https://").removeSuffix("/")
                                                .ifBlank { "Configured in assets/config/config.txt" },
                                            fontSize = 12.sp,
                                            color = ColorTextDim,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        // --- Custom Server Card ---
                        Surface(
                            onClick = {
                                updateSettings(true, customUrlText, customClientIdText)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = if (selectedUseCustom) ColorSlate.copy(alpha = 0.4f) else ColorSurface,
                            border = BorderStroke(
                                1.dp,
                                if (selectedUseCustom) ColorGold else ColorSlate
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = selectedUseCustom,
                                        onClick = {
                                            updateSettings(true, customUrlText, customClientIdText)
                                        },
                                        colors = RadioButtonDefaults.colors(
                                            selectedColor = ColorGold,
                                            unselectedColor = ColorTextDim
                                        )
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = str(R.string.server_custom),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            color = Ink,
                                            maxLines = 2,
                                            autoSize = wholeWords(14.sp)
                                        )
                                        Text(
                                            text = str(R.string.server_custom_subtitle),
                                            fontSize = 12.sp,
                                            color = ColorTextDim,
                                            maxLines = 4,
                                            lineHeight = 16.sp,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    CustomServerHelpButton(
                                        context = context,
                                        accentColor = ColorGold,
                                        iconTint = ColorTextDim
                                    )
                                }

                                if (selectedUseCustom) {
                                    OutlinedTextField(
                                        value = customUrlText,
                                        onValueChange = {
                                            customUrlText = it
                                            validateUrl(true, it)
                                            viewModel.updateServerSettings(context, true, it, customClientIdText)
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        label = { Text(str(R.string.server_url_label), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        placeholder = { Text("http://192.168.1.100:8000/") },
                                        singleLine = true,
                                        isError = urlError != null,
                                        supportingText = {
                                            if (urlError != null) {
                                                Text(str(urlError!!), color = MaterialTheme.colorScheme.error)
                                            } else {
                                                Text(str(R.string.server_url_example))
                                            }
                                        },
                                        trailingIcon = {
                                            if (customUrlText.isNotEmpty()) {
                                                IconButton(onClick = {
                                                    updateSettings(true, "", customClientIdText)
                                                }) {
                                                    Icon(Icons.Default.Clear, str(R.string.server_clear), tint = ColorTextDim)
                                                }
                                            }
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = ColorGold,
                                            unfocusedBorderColor = ColorSlate,
                                            focusedLabelColor = ColorGold,
                                            unfocusedLabelColor = Ink.copy(alpha = 0.6f),
                                            cursorColor = ColorGold,
                                            focusedTextColor = Ink,
                                            unfocusedTextColor = Ink
                                        )
                                    )

                                    val passwordRejected = dialogTestStatus == ServerStatus.PASSWORD_REQUIRED
                                    OutlinedTextField(
                                        value = passwordText,
                                        onValueChange = {
                                            passwordText = it
                                            viewModel.updateServerPassword(context, it)
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        label = { OneLineTitle(str(R.string.server_password_label), LocalTextStyle.current, minFontSize = 10.sp) },
                                        singleLine = true,
                                        isError = passwordRejected,
                                        visualTransformation = if (isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                                        trailingIcon = {
                                            IconButton(onClick = { isPasswordVisible = !isPasswordVisible }) {
                                                Icon(
                                                    if (isPasswordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                    contentDescription = str(if (isPasswordVisible) R.string.server_hide_password else R.string.server_show_password),
                                                    tint = ColorTextDim
                                                )
                                            }
                                        },
                                        supportingText = {
                                            when {
                                                passwordRejected && passwordText.isEmpty() ->
                                                    Text(str(R.string.server_password_needed), color = MaterialTheme.colorScheme.error)
                                                passwordRejected -> Text(str(R.string.server_password_wrong), color = MaterialTheme.colorScheme.error)
                                                // Short enough for one line on a narrow phone
                                                else -> Text(str(R.string.server_password_hint))
                                            }
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = ColorGold,
                                            unfocusedBorderColor = ColorSlate,
                                            focusedLabelColor = ColorGold,
                                            unfocusedLabelColor = Ink.copy(alpha = 0.6f),
                                            cursorColor = ColorGold,
                                            focusedTextColor = Ink,
                                            unfocusedTextColor = Ink
                                        )
                                    )

//                                    OutlinedTextField(
//                                        value = customClientIdText,
//                                        onValueChange = {
//                                            customClientIdText = it
//                                            viewModel.updateServerSettings(context, true, customUrlText, it)
//                                        },
//                                        modifier = Modifier.fillMaxWidth(),
//                                        label = { Text("Google OAuth Client ID (Optional)") },
//                                        placeholder = { Text("xxxx.apps.googleusercontent.com") },
//                                        singleLine = true,
//                                        supportingText = {
//                                            Text("Required if Google Play billing and OAuth auth are enabled")
//                                        },
//                                        trailingIcon = {
//                                            if (customClientIdText.isNotEmpty()) {
//                                                IconButton(onClick = {
//                                                    updateSettings(true, customUrlText, "")
//                                                }) {
//                                                    Icon(Icons.Default.Clear, "Clear", tint = ColorTextDim)
//                                                }
//                                            }
//                                        },
//                                        shape = RoundedCornerShape(8.dp),
//                                        colors = OutlinedTextFieldDefaults.colors(
//                                            focusedBorderColor = ColorGold,
//                                            unfocusedBorderColor = ColorSlate,
//                                            focusedLabelColor = ColorGold,
//                                            unfocusedLabelColor = Ink.copy(alpha = 0.6f),
//                                            cursorColor = ColorGold,
//                                            focusedTextColor = Ink,
//                                            unfocusedTextColor = Ink
//                                        )
//                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = ColorSlate.copy(alpha = 0.6f))

                        // Active summary & Health indicator
                        val dotColor = dialogTestStatus.statusColor
                        val statusText = dialogTestStatus.displayText

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = ColorSlate.copy(alpha = 0.3f),
                            border = BorderStroke(1.dp, ColorSlate),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = str(R.string.server_target),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ColorTextDim
                                    )
                                    Text(
                                        text = candidateUrl,
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                        color = ColorGold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = dotColor.copy(alpha = 0.15f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .background(color = dotColor, shape = CircleShape)
                                        )
                                        Text(
                                            text = statusText,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = dotColor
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
}

/** "?" button that opens a persistent tooltip explaining how to self-host a transcription server. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomServerHelpButton(
    context: Context,
    accentColor: Color,
    iconTint: Color
) {
    val tooltipState = rememberTooltipState(isPersistent = true)
    val scope = rememberCoroutineScope()

    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Below),
        tooltip = {
            RichTooltip(
                title = { Text(str(R.string.server_help_title)) },
                action = {
                    TextButton(
                        onClick = {
                            tooltipState.dismiss()
                            context.openUrl(AppLinks.CUSTOM_SERVER_SETUP)
                        }
                    ) {
                        Text(str(R.string.server_help_open), color = accentColor, fontWeight = FontWeight.Bold)
                    }
                }
            ) {
                Text(
                    text = str(R.string.server_help_text),
                    lineHeight = 18.sp
                )
            }
        },
        state = tooltipState,
        hasAction = true
    ) {
        IconButton(
            onClick = { scope.launch { tooltipState.show() } },
            modifier = Modifier.size(36.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                contentDescription = str(R.string.server_help_description),
                tint = iconTint
            )
        }
    }
}
