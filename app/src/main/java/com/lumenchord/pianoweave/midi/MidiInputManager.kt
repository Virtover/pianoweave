package com.lumenchord.pianoweave.midi

import android.content.Context
import android.media.midi.MidiDevice
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiInputPort
import android.media.midi.MidiManager
import android.media.midi.MidiOutputPort
import android.media.midi.MidiReceiver
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.lumenchord.pianoweave.audio.PianoPlayer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

object MidiInputManager : PlayedKeys {
    private const val TAG = "MidiInputManager"

    // The keys the shared piano roll drawing lights, read through PlayedKeys
    init { PlayedKeys.current = this }

    override val pressedKeys = mutableStateListOf<Int>()
    val lastPressTimestamps = ConcurrentHashMap<Int, Long>()
    val consumedPressTimestamps = ConcurrentHashMap<Int, Long>()

    override fun lastPressAt(pitch: Int): Long = lastPressTimestamps[pitch] ?: 0L

    override fun consumedPressAt(pitch: Int): Long = consumedPressTimestamps[pitch] ?: 0L

    private val virtualPresses = ConcurrentHashMap.newKeySet<Int>()
    private val externalPresses = ConcurrentHashMap.newKeySet<Int>()

    private var activeDevice: MidiDevice? = null
    private var activePort: MidiOutputPort? = null
    /** Where the app sends notes to the device (e.g. a computer the phone is plugged into in USB MIDI mode). */
    @Volatile
    private var activeInputPort: MidiInputPort? = null
    /** A Bluetooth keyboard the app connected itself ([BluetoothMidi]); instead of [activeDevice]. */
    @Volatile
    private var bleKeyboard: BleMidiKeyboard? = null
    private var pendingDeviceId: Int? = null
    private var midiManager: MidiManager? = null
    private val pressedKeysMutex = ReentrantLock()

    /** How the connected device is attached, for the settings' status card. */
    enum class Transport { Usb, Bluetooth, Other }

    /** A keyboard is attached: a device opened through Android's MIDI service (USB, a computer over USB) or a Bluetooth one. */
    private var isDeviceConnected by mutableStateOf(false)

    /** The connected device's name and transport, or null; observable from Compose. */
    var connectedName by mutableStateOf<String?>(null)
        private set
    var connectedTransport by mutableStateOf<Transport?>(null)
        private set

    /**
     * True while something plays notes into the app: a MIDI keyboard (USB or Bluetooth), or a computer
     * connected to the phone's own Bluetooth MIDI ([BleMidiPeripheral]).
     * Observable from Compose.
     */
    val isConnected: Boolean
        get() = isDeviceConnected || BleMidiPeripheral.connectedCentralName != null

    fun isMidiDeviceConnected(): Boolean = isConnected

    /**
     * Whether keyboard notes are played through the app's piano. On by default: many MIDI keyboards have no
     * speakers and would be silent; one with its own sound would be heard twice, so it can be turned off.
     */
    @Volatile
    var isSoundEnabled = true
        set(value) {
            field = value
            if (!value) releaseSoundingNotes()
        }

    /**
     * Whether the song being played is also sent to the connected MIDI device or computer (e.g. a computer the
     * phone is plugged into in USB "MIDI" mode), which can then show and play it. A device's notes never go back
     * to it, so nothing echoes; a Bluetooth keyboard's notes do go on to a computer on the phone's own Bluetooth
     * MIDI (see [receiveKeyboardNoteOn]).
     */
    @Volatile
    var isOutputEnabled = true
        set(value) {
            field = value
            if (!value) {
                sendAllNotesOff()
                releaseForwarded()
            }
        }

    /**
     * Goes up each time something new starts listening to what the app sends (a device attached, a computer
     * subscribing over Bluetooth), so [RollSync] sends it the song from the start.
     */
    @Volatile
    var listenerGeneration = 0
        private set

    internal fun onNewListener() { listenerGeneration++ }

    /** Whether anyone hears what the app sends, and sending is on. */
    fun canSendSync(): Boolean = isOutputEnabled &&
        (activeInputPort != null || bleKeyboard?.isReady == true || BleMidiPeripheral.hasListeners)

    /** The largest SysEx message every listener can take whole (Bluetooth's packet size is the limit). */
    fun maxSysExSize(): Int = minOf(
        if (BleMidiPeripheral.hasListeners) BleMidiPeripheral.maxSysExSize() else 256,
        bleKeyboard?.maxSysExSize() ?: 256,
    )

    /** A whole SysEx message (F0 ... F7) to every listener; see [RollSync]. */
    fun sendSysEx(message: ByteArray) {
        if (!isOutputEnabled) return
        activeInputPort?.let { send(it, message) }
        bleKeyboard?.send(message)
        BleMidiPeripheral.send(message)
    }

    /** Pitches sent as note on and not yet as note off, so stopping releases exactly those on the other side. */
    private val sentPitches = ConcurrentHashMap.newKeySet<Int>()

    /** Keyboard notes this app is sounding, so a note off (or turning the sound off) stops only those. */
    private val soundingPitches = ConcurrentHashMap.newKeySet<Int>()

    /** The keyboard's sustain pedal, for the sound only; keys on screen follow the fingers. */
    private val sustain = SustainPedal { pitch -> if (soundingPitches.remove(pitch)) PianoPlayer.noteOff(pitch) }

    /** Whether a keyboard note is still ringing on the pedal (the song mustn't cut it when it shares the pitch). */
    fun isSustaining(pitch: Int): Boolean = sustain.isRinging(pitch)

    @Suppress("DEPRECATION")
    fun initialize(context: Context) {
        // Called on every Activity creation; register the device callback only once
        if (midiManager != null) return
        val manager = context.applicationContext.getSystemService(Context.MIDI_SERVICE) as? MidiManager ?: return
        midiManager = manager

        manager.registerDeviceCallback(object : MidiManager.DeviceCallback() {
            override fun onDeviceAdded(device: MidiDeviceInfo) {
                autoConnectToDevice(manager, device)
            }

            override fun onDeviceRemoved(device: MidiDeviceInfo) {
                if (pendingDeviceId == device.id) pendingDeviceId = null
                if (activeDevice?.info?.id == device.id) {
                    disconnect()
                    // Fall back to another keyboard that is still plugged in, if any
                    connectFirstAvailable(manager)
                }
            }
        }, Handler(Looper.getMainLooper()))

        connectFirstAvailable(manager)
    }

    @Suppress("DEPRECATION")
    private fun connectFirstAvailable(manager: MidiManager) {
        for (device in manager.devices) {
            autoConnectToDevice(manager, device)
        }
    }

    private fun autoConnectToDevice(manager: MidiManager, deviceInfo: MidiDeviceInfo) {
        if (activeDevice != null || bleKeyboard != null || pendingDeviceId != null) return
        // Only devices that send notes to us (e.g. not a synth app that only accepts input)
        if (deviceInfo.outputPortCount == 0) return
        // A Bluetooth keyboard only exists once BluetoothMidi has opened it, and it attaches that one itself
        if (deviceInfo.type == MidiDeviceInfo.TYPE_BLUETOOTH) return

        pendingDeviceId = deviceInfo.id
        manager.openDevice(deviceInfo, { device ->
            if (pendingDeviceId != deviceInfo.id) {
                // Removed while opening
                device?.close()
                return@openDevice
            }
            pendingDeviceId = null
            if (device == null || !attach(device)) device?.close()
        }, Handler(Looper.getMainLooper()))
    }

    /**
     * Starts listening to an opened device (and sending to it, if it takes input), e.g. a USB keyboard; a
     * newly attached device replaces the current one. Returns false if the device sends nothing, so it
     * isn't kept open.
     */
    internal fun attach(device: MidiDevice): Boolean {
        val info = device.info
        if (info.outputPortCount == 0) return false
        val outputPort = device.openOutputPort(0) ?: return false
        if ((activeDevice != null && activeDevice !== device) || bleKeyboard != null) disconnect()
        val parser = MidiNoteParser(::receiveNoteOn, ::receiveNoteOff, ::receiveControlChange, RemoteControl::receive)
        outputPort.connect(object : MidiReceiver() {
            override fun onSend(msg: ByteArray, offset: Int, count: Int, timestamp: Long) {
                parser.feed(msg, offset, count)
            }
        })
        activeDevice = device
        activePort = outputPort
        activeInputPort = if (info.inputPortCount > 0) runCatching { device.openInputPort(0) }.getOrNull() else null
        if (activeInputPort != null) onNewListener()
        connectedName = info.properties.getString(MidiDeviceInfo.PROPERTY_NAME)
            ?: info.properties.getString(MidiDeviceInfo.PROPERTY_PRODUCT)
            ?: "MIDI keyboard"
        connectedTransport = when (info.type) {
            MidiDeviceInfo.TYPE_USB -> Transport.Usb
            MidiDeviceInfo.TYPE_BLUETOOTH -> Transport.Bluetooth
            else -> Transport.Other
        }
        isDeviceConnected = true
        return true
    }

    /** A Bluetooth keyboard [BluetoothMidi] connected (it plays into the app by itself); replaces the current device. */
    internal fun attachBluetooth(keyboard: BleMidiKeyboard) {
        if (activeDevice != null || (bleKeyboard != null && bleKeyboard !== keyboard)) disconnect()
        bleKeyboard = keyboard
        connectedName = keyboard.name
        connectedTransport = Transport.Bluetooth
        isDeviceConnected = true
        onNewListener()
    }

    /** That keyboard went away or was disconnected: fall back to another device, if one is plugged in. */
    internal fun detachBluetooth(keyboard: BleMidiKeyboard) {
        if (bleKeyboard !== keyboard) return
        disconnectActive()
    }

    /** Closes the attached device (e.g. "Disconnect" on a Bluetooth keyboard) and falls back to another one. */
    fun disconnectActive() {
        disconnect()
        midiManager?.let(::connectFirstAvailable)
    }

    /** A note from a keyboard or a connected computer: sounded (if on) and shown as pressed. */
    internal fun receiveNoteOn(pitch: Int, velocity: Int) {
        sustain.noteOn(pitch)
        if (isSoundEnabled) {
            PianoPlayer.noteOn(pitch, velocity)
            soundingPitches.add(pitch)
        }
        simulateExternalNoteOn(pitch)
    }

    internal fun receiveNoteOff(pitch: Int) {
        // With the pedal down the sound rings on; the key on screen lets go either way
        if (pitch in soundingPitches && sustain.noteOff(pitch) && soundingPitches.remove(pitch)) PianoPlayer.noteOff(pitch)
        simulateExternalNoteOff(pitch)
    }

    // A Bluetooth keyboard connected to the phone plays into the app, and is passed on to a computer
    // connected to the phone's own Bluetooth MIDI ([BleMidiPeripheral]), so the website's piano shows and
    // plays it too. Only to that computer: never back to the keyboard, and a computer's own notes (which
    // come in through [receiveNoteOn]) never go back to it. Follows [isOutputEnabled], like the song.

    /** Keyboard notes passed on and not yet released, so a disconnect lets go of exactly those over there. */
    private val forwardedPitches = ConcurrentHashMap.newKeySet<Int>()
    @Volatile
    private var forwardedPedal = false

    internal fun receiveKeyboardNoteOn(pitch: Int, velocity: Int) {
        receiveNoteOn(pitch, velocity)
        if (!isOutputEnabled || pitch !in 0..127) return
        val message = byteArrayOf(0x90.toByte(), pitch.toByte(), velocity.coerceIn(1, 127).toByte())
        if (BleMidiPeripheral.send(message)) forwardedPitches.add(pitch)
    }

    internal fun receiveKeyboardNoteOff(pitch: Int) {
        receiveNoteOff(pitch)
        if (forwardedPitches.remove(pitch)) BleMidiPeripheral.send(byteArrayOf(0x80.toByte(), pitch.toByte(), 0))
    }

    internal fun receiveKeyboardControlChange(controller: Int, value: Int) {
        receiveControlChange(controller, value)
        when (controller) {
            64 -> {
                val down = value >= 64
                if (down == forwardedPedal || (down && !isOutputEnabled)) return
                forwardedPedal = down
                BleMidiPeripheral.send(byteArrayOf(0xB0.toByte(), 64, if (down) 127 else 0))
            }
            120, 123 -> releaseForwarded()
        }
    }

    /** Lets go of every keyboard note (and the pedal) passed on to the computer. */
    private fun releaseForwarded() {
        forwardedPitches.toList().forEach { pitch ->
            if (forwardedPitches.remove(pitch)) BleMidiPeripheral.send(byteArrayOf(0x80.toByte(), pitch.toByte(), 0))
        }
        if (forwardedPedal) {
            forwardedPedal = false
            BleMidiPeripheral.send(byteArrayOf(0xB0.toByte(), 64, 0))
        }
    }

    /**
     * Control change from a keyboard or computer: the sustain pedal (64), and "all notes off" (123) / "all
     * sound off" (120), which silence everything the keyboard plays, pedal-held notes too. (MIDI lets the
     * pedal hold notes through 123, but here it's the keyboard's panic button: nothing may keep ringing.)
     */
    internal fun receiveControlChange(controller: Int, value: Int) {
        Log.d(TAG, "control change $controller = $value")
        when (controller) {
            64 -> sustain.onPedal(value)
            120, 123 -> releaseExternalNotes()
        }
    }

    /** A computer disconnected from the phone's Bluetooth MIDI: let go of whatever it was holding. */
    internal fun releaseExternalNotes() {
        releaseSoundingNotes()
        externalPresses.clear()
        syncPressedKeys()
    }

    private fun disconnect() {
        sendAllNotesOff()
        releaseForwarded()
        runCatching { activeInputPort?.close() }
        activeInputPort = null
        runCatching { activePort?.close() }
        runCatching { activeDevice?.close() }
        bleKeyboard?.let { bleKeyboard = null; it.close() } // its close sends the note offs above first
        activePort = null
        activeDevice = null
        isDeviceConnected = false
        connectedName = null
        connectedTransport = null
        releaseSoundingNotes()
        externalPresses.clear()
        syncPressedKeys()
    }

    override fun simulateNoteOn(pitch: Int) {
        lastPressTimestamps[pitch] = System.currentTimeMillis()
        virtualPresses.add(pitch)
        syncPressedKeys()
    }

    override fun simulateNoteOff(pitch: Int) {
        virtualPresses.remove(pitch)
        syncPressedKeys()
    }

    fun simulateExternalNoteOn(pitch: Int) {
        lastPressTimestamps[pitch] = System.currentTimeMillis()
        externalPresses.add(pitch)
        syncPressedKeys()
    }

    fun simulateExternalNoteOff(pitch: Int) {
        externalPresses.remove(pitch)
        syncPressedKeys()
    }

    /** Sends a song note to the connected device (see [isOutputEnabled]). */
    fun sendNoteOn(pitch: Int, velocity: Int) {
        if (!isOutputEnabled || pitch !in 0..127) return
        val message = byteArrayOf(0x90.toByte(), pitch.toByte(), velocity.coerceIn(1, 127).toByte())
        val port = activeInputPort
        val sentToDevice = (port != null && send(port, message)) or (bleKeyboard?.send(message) == true)
        val sentToComputer = BleMidiPeripheral.send(message)
        if (sentToDevice || sentToComputer) sentPitches.add(pitch)
    }

    fun sendNoteOff(pitch: Int) {
        if (!sentPitches.remove(pitch)) return
        val message = byteArrayOf(0x80.toByte(), pitch.toByte(), 0)
        activeInputPort?.let { send(it, message) }
        bleKeyboard?.send(message)
        BleMidiPeripheral.send(message)
    }

    /** Releases every note this app sent; not a MIDI "all notes off", which would also cut notes played on the other side. */
    fun sendAllNotesOff() {
        sentPitches.toList().forEach(::sendNoteOff)
    }

    private fun send(port: MidiInputPort, bytes: ByteArray): Boolean =
        runCatching { port.send(bytes, 0, bytes.size) }.isSuccess

    private fun releaseSoundingNotes() {
        sustain.reset()
        soundingPitches.toList().forEach { pitch ->
            if (soundingPitches.remove(pitch)) PianoPlayer.noteOff(pitch)
        }
    }

    private fun syncPressedKeys() {
        pressedKeysMutex.withLock {
            val combined = virtualPresses + externalPresses
            val toRemove = pressedKeys.filter { it !in combined }
            pressedKeys.removeAll(toRemove)
            combined.forEach { if (it !in pressedKeys) pressedKeys.add(it) }
        }
    }
}
