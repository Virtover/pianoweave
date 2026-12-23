package com.lumenchord.pianoweave.ui.screens.pianoroll.settings

import androidx.compose.foundation.layout.heightIn
import com.lumenchord.pianoweave.midi.MidiDeviceChoice
import com.lumenchord.pianoweave.ui.components.AccentButton
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Piano
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.SignalCellularAlt1Bar
import androidx.compose.material.icons.filled.SignalCellularAlt2Bar
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.lumenchord.pianoweave.midi.BleMidiPeripheral
import com.lumenchord.pianoweave.midi.BluetoothMidi
import com.lumenchord.pianoweave.midi.BluetoothMidiPermissions
import com.lumenchord.pianoweave.midi.MidiInputManager
import com.lumenchord.pianoweave.ui.components.GrowingButton
import com.lumenchord.pianoweave.ui.components.SettingToggleRow
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme
import com.lumenchord.pianoweave.ui.viewmodel.PianoWeaveViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.outlined.Info
import androidx.compose.ui.draw.clip
import com.lumenchord.pianoweave.ui.components.AppMenuItem
import com.lumenchord.pianoweave.ui.components.AppDropdownMenu
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.ui.res.stringResource
import com.lumenchord.pianoweave.R
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.style.TextAlign

/**
 * The "MIDI & Bluetooth" settings page: what's connected, one Bluetooth list (keyboards to connect to, and
 * a computer connected to the phone), and what happens to the notes.
 *
 * Opening the page searches for keyboards (which reveals nothing about the phone). The phone becomes findable
 * for computers only on "Make visible", for a short time (see [BleMidiPeripheral]). A connection stays
 * after the page is closed.
 */
@Composable
internal fun MidiSettingsSection(viewModel: PianoWeaveViewModel, context: Context) {
    val accent = LocalAppTheme.current.primaryColor
    val gate = rememberBluetoothGate(context)
    var ready by remember { mutableStateOf(isBluetoothReady(context)) }
    val hasBle = remember { BluetoothMidi.hasBluetoothLe(context) }

    fun goLive() {
        ready = true
        // Not while a keyboard is connecting: coming back from Android's pairing request lands here too
        if (!hasBluetoothConnection() && BluetoothMidi.connectingAddress == null) BluetoothMidi.startScan(context)
    }

    // Back from the system's Bluetooth or permission screens: pick up where things stand now
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val nowReady = isBluetoothReady(context)
        if (hasBle && nowReady) goLive() else ready = nowReady
    }
    // Bluetooth switched off and on while the page is open (from quick settings, or by the system)
    LaunchedEffect(BluetoothMidi.bluetoothRestarts) {
        if (BluetoothMidi.bluetoothRestarts > 0 && hasBle && isBluetoothReady(context)) goLive()
    }
    DisposableEffect(Unit) {
        onDispose {
            BluetoothMidi.stopScan()
            BleMidiPeripheral.setDiscoverable(context, false)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        ConnectionCard(accent)

        if (!hasBle) {
            Hint(stringResource(R.string.roll_ble_none))
        } else {
            SettingsGroup(stringResource(R.string.roll_ble_group)) {
                SettingToggleRow(
                    title = stringResource(R.string.roll_ble_title),
                    subtitle = stringResource(R.string.roll_ble_help),
                    checked = BluetoothMidi.isEnabled,
                    onCheckedChange = { enabled ->
                        BluetoothMidi.setEnabled(context, enabled)
                        // Turned on: ask for what's missing (permission, Bluetooth) and start looking right away
                        if (enabled) gate.run(BluetoothMidiPermissions.forAll(), ::goLive)
                    },
                    accent = accent
                )
                if (BluetoothMidi.isEnabled) {
                    if (!ready) {
                        TurnOnCard(accent) { gate.run(BluetoothMidiPermissions.forAll(), ::goLive) }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().heightIn(min = 28.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    stringResource(R.string.roll_ble_devices),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                SearchButton(accent) { BluetoothMidi.startScan(context) }
                            }
                            BluetoothList(context, accent)
                        }
                        if (BleMidiPeripheral.connectedCentralName == null) ConnectComputerRow(context, accent)
                    }
                    if (gate.permissionOff) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.roll_ble_permission_off), fontSize = 12.sp, color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
                            TextButton(onClick = {
                                context.startActivity(
                                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                                )
                            }) { Text(stringResource(R.string.roll_app_settings), fontWeight = FontWeight.Bold, fontSize = 12.sp, textAlign = TextAlign.Center) }
                        }
                    }
                }
            }
        }

        SettingsGroup(stringResource(R.string.roll_sound_group)) {
            SettingToggleRow(
                title = stringResource(R.string.roll_keyboard_sound),
                subtitle = stringResource(R.string.roll_keyboard_sound_help),
                checked = viewModel.isKeyboardSoundEnabled,
                onCheckedChange = { viewModel.setKeyboardSoundEnabled(context, it) },
                accent = accent
            )
            SettingToggleRow(
                title = stringResource(R.string.roll_send_song),
                subtitle = stringResource(R.string.roll_send_song_help),
                checked = viewModel.isMidiOutputEnabled,
                onCheckedChange = { viewModel.setMidiOutputEnabled(context, it) },
                accent = accent
            )
        }
        DeviceChoice(accent)
    }
}

private fun isBluetoothReady(context: Context): Boolean =
    BluetoothMidiPermissions.has(context, BluetoothMidiPermissions.forAll()) && BluetoothMidi.isBluetoothOn(context)

private fun hasBluetoothConnection(): Boolean =
    BluetoothMidi.isKeyboardConnected() || BleMidiPeripheral.connectedCentralName != null

@Composable
private fun Hint(text: String) {
    Text(text, fontSize = 12.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
}

/**
 * Which device plays, where there is more than one, or a virtual port (another app's). A keyboard plugged in or connected
 * plays by itself, so this is rarely needed: one quiet row, its choices in a menu.
 */
@Composable
private fun DeviceChoice(accent: Color) {
    val all = MidiInputManager.devices
    if (all.size < 2 && all.none { it.kind == MidiDeviceChoice.Kind.VIRTUAL }) return
    val playing = MidiInputManager.playingKey
    val current = all.firstOrNull { it.key == playing }?.name ?: stringResource(R.string.roll_none)
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp))
                .clickable(onClickLabel = stringResource(R.string.roll_input_choose)) { open = true }.padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(stringResource(R.string.roll_input_device), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f), modifier = Modifier.weight(1f))
            Text(current, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 220.dp))
            Icon(Icons.Default.ArrowDropDown, null, tint = accent)
        }
        AppDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (d in all) AppMenuItem(d.name, hint = when (d.kind) {
                MidiDeviceChoice.Kind.USB -> "USB"
                MidiDeviceChoice.Kind.BLUETOOTH -> "Bluetooth"
                MidiDeviceChoice.Kind.VIRTUAL -> stringResource(R.string.roll_input_other_app)
            }, selected = d.key == playing, onClick = { open = false; MidiInputManager.chooseDevice(d.key) })
            if (all.any { it.kind == MidiDeviceChoice.Kind.VIRTUAL }) AppMenuItem(stringResource(R.string.roll_none), hint = stringResource(R.string.roll_input_none_hint),
                selected = playing == null, onClick = { open = false; MidiInputManager.chooseDevice(MidiDeviceChoice.NONE) })
        }
    }
}

/** What's connected right now, at the top of the page: a keyboard, a computer, or nothing yet. */
@Composable
private fun ConnectionCard(accent: Color) {
    val name = MidiInputManager.connectedName
    val transport = MidiInputManager.connectedTransport
    val computer = BleMidiPeripheral.connectedCentralName
    val connected = name != null || computer != null
    val icon = when {
        name == null && computer != null -> Icons.Default.Computer
        transport == MidiInputManager.Transport.Usb -> Icons.Default.Usb
        transport == MidiInputManager.Transport.Bluetooth -> Icons.Default.Bluetooth
        else -> Icons.Default.Piano
    }
    val title = name ?: computer ?: stringResource(R.string.roll_conn_nothing)
    val subtitle = when {
        name != null && computer != null -> stringResource(R.string.roll_conn_both)
        name != null -> stringResource(
            if (transport == MidiInputManager.Transport.Usb) R.string.roll_conn_keyboard_usb
            else if (transport == MidiInputManager.Transport.Bluetooth) R.string.roll_conn_keyboard_bluetooth
            else R.string.roll_conn_keyboard
        )
        computer != null -> stringResource(R.string.roll_conn_computer)
        else -> stringResource(R.string.roll_conn_plug_in)
    }
    val border by animateColorAsState(if (connected) accent.copy(alpha = 0.5f) else MaterialTheme.colorScheme.tertiaryContainer, label = "cardBorder")

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (connected) accent.copy(alpha = 0.08f) else MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(accent.copy(alpha = if (connected) 0.18f else 0.08f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = if (connected) accent else accent.copy(alpha = 0.6f), modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface)
                Text(subtitle, fontSize = 12.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            }
            if (connected) LiveDot(accent)
        }
    }
}

/** A softly pulsing dot: this connection is live. */
@Composable
private fun LiveDot(color: Color, size: Int = 9) {
    val pulse by rememberInfiniteTransition(label = "live").animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "liveAlpha"
    )
    Box(modifier = Modifier.size(size.dp).alpha(pulse).background(color, CircleShape))
}

/** "Searching…" with a spinner while it runs; a small refresh button otherwise. */
@Composable
private fun SearchButton(accent: Color, onSearch: () -> Unit) {
    if (BluetoothMidi.isScanning) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 1.5.dp, color = accent)
            Text(stringResource(R.string.roll_ble_searching), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    } else {
        GrowingButton {
            TextButton(onClick = onSearch, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp), modifier = Modifier.heightIn(min = 28.dp)) {
                Icon(Icons.Default.Refresh, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.roll_ble_search), color = accent, fontWeight = FontWeight.Bold, fontSize = 12.sp, textAlign = TextAlign.Center)
            }
        }
    }
}

/** Bluetooth permission missing, or Bluetooth off: one button sorts out both. */
@Composable
private fun TurnOnCard(accent: Color, onTurnOn: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiaryContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Hint(stringResource(R.string.roll_ble_turn_on_help))
            GrowingButton {
                AccentButton(
                    onClick = onTurnOn,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 42.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accent,
                        contentColor = if (LocalAppTheme.current.isLightAccent) Color.Black else Color.White
                    ),
                    shape = RoundedCornerShape(percent = 50)
                ) {
                    Icon(Icons.Default.Bluetooth, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.roll_ble_turn_on), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
    }
}

/** Keyboards found nearby and a connected computer, in one list, plus how a computer connects. */
@Composable
private fun BluetoothList(context: Context, accent: Color) {
    val computer = BleMidiPeripheral.connectedCentralName
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (computer != null) {
            DeviceRow(
                icon = Icons.Default.Computer,
                name = computer,
                status = stringResource(R.string.roll_ble_connected_computer),
                accent = accent,
                isConnected = true,
                onDisconnect = BleMidiPeripheral::disconnectComputer
            )
        }
        BluetoothMidi.found.forEach { keyboard ->
            val isConnecting = BluetoothMidi.connectingAddress == keyboard.address
            val isConnected = BluetoothMidi.connectedAddress == keyboard.address && BluetoothMidi.isKeyboardConnected()
            DeviceRow(
                icon = Icons.Default.Piano,
                name = keyboard.name,
                status = when {
                    isConnected -> stringResource(R.string.roll_ble_connected_keyboard)
                    isConnecting && BluetoothMidi.isPairing -> stringResource(R.string.roll_ble_pairing)
                    isConnecting -> stringResource(R.string.roll_ble_connecting)
                    else -> stringResource(R.string.roll_ble_tap_to_connect)
                },
                accent = accent,
                isConnected = isConnected,
                isConnecting = isConnecting,
                rssi = keyboard.rssi,
                onClick = { BluetoothMidi.connect(context, keyboard.address) },
                onDisconnect = { BluetoothMidi.disconnect(context) }
            )
        }
        if (!hasBluetoothConnection() &&
            BluetoothMidi.found.isEmpty() &&
            !BluetoothMidi.isScanning &&
            BluetoothMidi.connectingAddress == null
        ) {
            Hint(BluetoothMidi.message ?: stringResource(R.string.roll_ble_no_keyboards))
        } else if (BluetoothMidi.connectingAddress == null && !hasBluetoothConnection()) {
            BluetoothMidi.message?.let { Hint(it) }
        }
    }
}

/**
 * "Connect from another device": makes the phone findable for [BleMidiPeripheral.VISIBLE_MS], so music apps on a
 * computer, tablet or phone can use it as a Bluetooth MIDI device. Deliberately quiet and not a card like the
 * keyboards above (a muted line below a divider): few people need it, and it's about this phone, not one to
 * connect to. What it's for is in a tooltip, general on purpose. While visible the row shows the time left and Stop.
 * Not shown while a computer is connected (it's in the list then).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConnectComputerRow(context: Context, accent: Color) {
    val until = BleMidiPeripheral.visibleUntil
    val problem = BleMidiPeripheral.problem
    val visible = until > 0L
    val secondsLeft by produceState(0L, until) {
        while (until > 0L) {
            value = ((until - SystemClock.elapsedRealtime()) / 1000).coerceAtLeast(0)
            delay(1000)
        }
    }
    val tooltipState = rememberTooltipState(isPersistent = true)
    val scope = rememberCoroutineScope()
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.tertiaryContainer)
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 32.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                TooltipBox(
                    positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Below),
                    tooltip = {
                        RichTooltip(title = { Text(stringResource(R.string.roll_ble_visible_title)) }) {
                            Text(
                                pluralStringResource(R.plurals.roll_ble_visible_help, (BleMidiPeripheral.VISIBLE_MS / 60_000).toInt()),
                                lineHeight = 18.sp
                            )
                        }
                    },
                    state = tooltipState
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp)) // not a pill: the title can wrap to two lines
                            .clickable(onClickLabel = stringResource(R.string.roll_explain)) { scope.launch { tooltipState.show() } }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            stringResource(R.string.roll_ble_visible_title),
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            color = muted,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Icon(Icons.Outlined.Info, contentDescription = null, tint = muted, modifier = Modifier.size(14.dp))
                    }
                }
                if (visible) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        LiveDot(accent, size = 6)
                        Text(
                            stringResource(R.string.roll_ble_visible_left, (secondsLeft / 60).toInt(), (secondsLeft % 60).toInt()),
                            fontSize = 11.sp,
                            color = accent
                        )
                    }
                } else if (problem != null) {
                    Text(problem, fontSize = 11.sp, lineHeight = 15.sp, color = MaterialTheme.colorScheme.error)
                }
            }
            Spacer(Modifier.width(8.dp))
            GrowingButton {
                TextButton(
                    onClick = { BleMidiPeripheral.setDiscoverable(context, !visible) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.heightIn(min = 28.dp)
                ) {
                    Text(stringResource(if (visible) R.string.roll_ble_stop else R.string.roll_ble_make_visible), color = accent, fontWeight = FontWeight.Bold, fontSize = 12.sp, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
private fun DeviceRow(
    icon: ImageVector,
    name: String,
    status: String,
    accent: Color,
    isConnected: Boolean,
    isConnecting: Boolean = false,
    rssi: Int = 0,
    onClick: () -> Unit = {},
    onDisconnect: () -> Unit
) {
    Surface(
        onClick = { if (!isConnected && !isConnecting) onClick() },
        shape = RoundedCornerShape(12.dp),
        color = if (isConnected) accent.copy(alpha = 0.08f) else MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, if (isConnected) accent.copy(alpha = 0.5f) else MaterialTheme.colorScheme.tertiaryContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(name, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface)
                Text(status, fontSize = 11.sp, maxLines = 2, color = if (isConnected) accent else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            when {
                isConnecting -> CircularProgressIndicator(modifier = Modifier.padding(end = 8.dp).size(18.dp), strokeWidth = 2.dp, color = accent)
                isConnected -> TextButton(onClick = onDisconnect, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Text(stringResource(R.string.roll_ble_disconnect), color = accent, fontWeight = FontWeight.Bold, fontSize = 12.sp, textAlign = TextAlign.Center)
                }
                rssi != 0 -> Icon(
                    signalIcon(rssi),
                    contentDescription = stringResource(R.string.roll_ble_signal),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 8.dp).size(16.dp)
                )
            }
        }
    }
}

private fun signalIcon(rssi: Int): ImageVector = when {
    rssi > -65 -> Icons.Default.SignalCellularAlt
    rssi > -80 -> Icons.Default.SignalCellularAlt2Bar
    else -> Icons.Default.SignalCellularAlt1Bar
}

/**
 * Runs an action that needs Bluetooth: asks for the permissions it needs, then to turn Bluetooth on, and
 * only then runs it. If permission is refused, [problem] says so (with a way to app settings).
 */
private class BluetoothGate(
    private val context: Context,
    private val askPermissions: (Array<String>) -> Unit,
    private val askBluetoothOn: () -> Unit
) {
    var pending: (() -> Unit)? = null
    /** Bluetooth permission was refused: the page says so, with a way to the app's settings. */
    var permissionOff by mutableStateOf(false)

    fun run(permissions: Array<String>, action: () -> Unit) {
        permissionOff = false
        if (!BluetoothMidiPermissions.has(context, permissions)) {
            pending = action
            askPermissions(permissions)
        } else if (!BluetoothMidi.isBluetoothOn(context)) {
            pending = action
            askBluetoothOn()
        } else {
            action()
        }
    }

    fun onPermissions(granted: Boolean) {
        if (!granted) {
            pending = null
            permissionOff = true
            return
        }
        val action = pending ?: return
        if (BluetoothMidi.isBluetoothOn(context)) { pending = null; action() } else askBluetoothOn()
    }

    fun onBluetoothResult() {
        val action = pending
        pending = null
        if (action != null && BluetoothMidi.isBluetoothOn(context)) action()
    }
}

@Composable
private fun rememberBluetoothGate(context: Context): BluetoothGate {
    lateinit var gate: BluetoothGate
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        gate.onPermissions(result.values.all { it })
    }
    val enableLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK || BluetoothMidi.isBluetoothOn(context)) gate.onBluetoothResult()
        else gate.pending = null
    }
    gate = remember {
        BluetoothGate(
            context = context,
            askPermissions = { permissionLauncher.launch(it) },
            askBluetoothOn = { runCatching { enableLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) } }
        )
    }
    return gate
}
