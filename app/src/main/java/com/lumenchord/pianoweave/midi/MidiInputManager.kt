package com.lumenchord.pianoweave.midi

import com.lumenchord.pianoweave.str
import com.lumenchord.pianoweave.R
import android.content.Context
import android.media.midi.MidiDevice
import android.media.midi.MidiDeviceInfo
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

object MidiInputManager {
    private const val TAG = "MidiInputManager"

    val pressedKeys = mutableStateListOf<Int>()
    val lastPressTimestamps = ConcurrentHashMap<Int, Long>()
    val consumedPressTimestamps = ConcurrentHashMap<Int, Long>()

    private val virtualPresses = ConcurrentHashMap.newKeySet<Int>()
    private val externalPresses = ConcurrentHashMap.newKeySet<Int>()

    private var activeDevice: MidiDevice? = null
    private var activePort: MidiOutputPort? = null
    /** Where the app sends notes to the device (e.g. a computer the phone is plugged into in USB MIDI mode). */
    @Volatile
    /** Writes to the device, never on the caller's thread ([MidiSender]). */
    private var activeSender: MidiSender? = null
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
        (activeSender != null || bleKeyboard?.isReady == true || BleMidiPeripheral.hasListeners)

    /** The largest SysEx message every listener can take whole (Bluetooth's packet size is the limit). */
    fun maxSysExSize(): Int = minOf(
        if (BleMidiPeripheral.hasListeners) BleMidiPeripheral.maxSysExSize() else 256,
        bleKeyboard?.maxSysExSize() ?: 256,
    )

    /** A whole SysEx message (F0 ... F7) to every listener; see [RollSync]. */
    fun sendSysEx(message: ByteArray) {
        if (!isOutputEnabled) return
        activeSender?.send(message)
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

    // Which device plays ([MidiDeviceChoice]): every device there is, by a key that is the same when it comes back
    private val choice = MidiDeviceChoice()
    private val infos = HashMap<String, MidiDeviceInfo>()
    /** The key of the device that plays now (also while it is being opened), or null. */
    private var activeKey: String? = null
    private var choicePrefs: android.content.SharedPreferences? = null

    /** The devices there are, in the order they came, and the one that plays; for the settings. Observable from Compose. */
    var devices by mutableStateOf<List<MidiDeviceChoice.Device>>(emptyList())
        private set
    var playingKey by mutableStateOf<String?>(null)
        private set
    /** The user's own choice in the settings, or null (then the rules choose). */
    var chosenKey by mutableStateOf<String?>(null)
        private set

    @Suppress("DEPRECATION")
    fun initialize(context: Context) {
        // Called on every Activity creation; register the device callback only once
        if (midiManager != null) return
        val manager = context.applicationContext.getSystemService(Context.MIDI_SERVICE) as? MidiManager ?: return
        midiManager = manager
        choicePrefs = com.lumenchord.pianoweave.util.AppPrefs.get(context)
        choice.restore(choicePrefs?.getString(com.lumenchord.pianoweave.util.AppPrefs.MIDI_DEVICE, null))
        chosenKey = choice.chosen

        manager.registerDeviceCallback(object : MidiManager.DeviceCallback() {
            override fun onDeviceAdded(device: MidiDeviceInfo) {
                add(device)
                choose()
            }

            override fun onDeviceRemoved(device: MidiDeviceInfo) {
                val key = keyOf(device)
                if (infos[key]?.id != device.id) return
                infos.remove(key)
                choice.removed(key)
                choose()
            }
        }, Handler(Looper.getMainLooper()))

        manager.devices.forEach(::add)
        choose()
    }

    /** The same for a device each time it comes back, whatever id Android gives it then. */
    private fun keyOf(info: MidiDeviceInfo): String {
        val p = info.properties
        return listOf(info.type, p.getString(MidiDeviceInfo.PROPERTY_MANUFACTURER), p.getString(MidiDeviceInfo.PROPERTY_PRODUCT),
            p.getString(MidiDeviceInfo.PROPERTY_NAME), p.getString(MidiDeviceInfo.PROPERTY_SERIAL_NUMBER)).joinToString("|")
    }

    private fun nameOf(info: MidiDeviceInfo) = info.properties.getString(MidiDeviceInfo.PROPERTY_NAME)
        ?: info.properties.getString(MidiDeviceInfo.PROPERTY_PRODUCT) ?: str(R.string.midi_default_keyboard_name)

    private fun add(info: MidiDeviceInfo) {
        // Only devices that send notes to us (not a synth app that only takes them); a Bluetooth keyboard exists
        // only once BluetoothMidi opened it, and comes through [attachBluetooth]
        if (info.outputPortCount == 0 || info.type == MidiDeviceInfo.TYPE_BLUETOOTH) return
        val key = keyOf(info)
        infos[key] = info
        choice.added(key, nameOf(info), if (info.type == MidiDeviceInfo.TYPE_USB) MidiDeviceChoice.Kind.USB else MidiDeviceChoice.Kind.VIRTUAL)
    }

    /** The user's pick in the settings: a device's key, or [MidiDeviceChoice.NONE]; kept for next time. */
    fun chooseDevice(key: String) {
        choice.choose(key)
        chosenKey = key
        choicePrefs?.edit()?.putString(com.lumenchord.pianoweave.util.AppPrefs.MIDI_DEVICE, key)?.apply()
        choose()
    }

    /** Makes the device the rules choose the one that plays: the other let go first, its notes released. */
    private fun choose() {
        devices = choice.all
        val target = choice.active()
        playingKey = target?.key
        if (target?.key == activeKey) return
        release()
        if (target == null) return
        activeKey = target.key
        if (target.kind == MidiDeviceChoice.Kind.BLUETOOTH) {
            val keyboard = bleKeyboard ?: return
            connectedName = keyboard.name
            connectedTransport = Transport.Bluetooth
            isDeviceConnected = true
            onNewListener()
            return
        }
        val info = infos[target.key] ?: return
        val manager = midiManager ?: return
        pendingDeviceId = info.id
        // Android refuses a device that has just gone (unplugged while it is opened): that is no error to show
        runCatching { manager.openDevice(info, { device ->
            if (pendingDeviceId != info.id || activeKey != target.key) {
                // Removed, or another chosen, while opening
                device?.close()
                return@openDevice
            }
            pendingDeviceId = null
            if (device == null || !attach(device)) {
                device?.close()
                activeKey = null
            }
        }, Handler(Looper.getMainLooper())) }.onFailure {
            Log.w(TAG, "${target.name} went before it was opened", it)
            pendingDeviceId = null
            activeKey = null
        }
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
        if (activeDevice != null && activeDevice !== device) release()
        val parser = MidiNoteParser(::receiveNoteOn, ::receiveNoteOff, ::receiveControlChange, RemoteControl::receive)
        outputPort.connect(object : MidiReceiver() {
            override fun onSend(msg: ByteArray, offset: Int, count: Int, timestamp: Long) {
                parser.feed(msg, offset, count)
            }
        })
        activeDevice = device
        activePort = outputPort
        activeSender?.close()
        val inputPort = if (info.inputPortCount > 0) runCatching { device.openInputPort(0) }.getOrNull() else null
        activeSender = inputPort?.let { port -> MidiSender(write = { port.send(it, 0, it.size) }, close = port::close, onCaughtUp = ::onNewListener) }
        if (activeSender != null) onNewListener()
        connectedName = info.properties.getString(MidiDeviceInfo.PROPERTY_NAME)
            ?: info.properties.getString(MidiDeviceInfo.PROPERTY_PRODUCT)
            ?: str(R.string.midi_default_keyboard_name)
        connectedTransport = when (info.type) {
            MidiDeviceInfo.TYPE_USB -> Transport.Usb
            MidiDeviceInfo.TYPE_BLUETOOTH -> Transport.Bluetooth
            else -> Transport.Other
        }
        isDeviceConnected = true
        return true
    }

    private const val BLUETOOTH_KEY = "bluetooth"

    /** A Bluetooth keyboard [BluetoothMidi] connected (it plays into the app by itself): it plays from now on. */
    internal fun attachBluetooth(keyboard: BleMidiKeyboard) {
        if (bleKeyboard === keyboard) return
        if (activeKey == BLUETOOTH_KEY) release()
        bleKeyboard = keyboard
        choice.added(BLUETOOTH_KEY, keyboard.name, MidiDeviceChoice.Kind.BLUETOOTH)
        choose()
    }

    /** That keyboard went away or was disconnected: the one before it plays again (a wired keyboard, else the port chosen). */
    internal fun detachBluetooth(keyboard: BleMidiKeyboard) {
        if (bleKeyboard !== keyboard) return
        if (activeKey == BLUETOOTH_KEY) release()
        bleKeyboard = null
        choice.removed(BLUETOOTH_KEY)
        choose()
    }

    /** Whether the Bluetooth keyboard is the one that plays: its notes count only then (it stays connected meanwhile). */
    private val isBluetoothPlaying: Boolean get() = activeKey == BLUETOOTH_KEY

    /** Notes heard from keyboards this run, said in the log every hundred: what a test (or a bug report) counts. */
    private val notesHeard = java.util.concurrent.atomic.AtomicLong()

    /** A note from a keyboard or a connected computer: sounded (if on) and shown as pressed. */
    internal fun receiveNoteOn(pitch: Int, velocity: Int) {
        notesHeard.incrementAndGet().let { if (it % 100 == 0L) Log.d(TAG, "notes heard: $it, held now: ${soundingPitches.size}") }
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
        if (!isBluetoothPlaying) return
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
        if (!isBluetoothPlaying) return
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

    /**
     * Lets go of the device that plays: every note it held released, here and on the other side, its ports closed. A
     * Bluetooth keyboard stays connected (BluetoothMidi's), only no longer heard, till it plays again.
     */
    private fun release() {
        sendAllNotesOff()
        releaseForwarded()
        activeSender?.close()
        activeSender = null
        runCatching { activePort?.close() }
        runCatching { activeDevice?.close() }
        activeKey = null
        pendingDeviceId = null
        activePort = null
        activeDevice = null
        isDeviceConnected = false
        connectedName = null
        connectedTransport = null
        releaseSoundingNotes()
        externalPresses.clear()
        syncPressedKeys()
    }

    fun simulateNoteOn(pitch: Int) {
        lastPressTimestamps[pitch] = System.currentTimeMillis()
        virtualPresses.add(pitch)
        syncPressedKeys()
    }

    fun simulateNoteOff(pitch: Int) {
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
        val sentToDevice = (activeSender?.send(message) == true) or (bleKeyboard?.send(message) == true)
        val sentToComputer = BleMidiPeripheral.send(message)
        if (sentToDevice || sentToComputer) sentPitches.add(pitch)
    }

    fun sendNoteOff(pitch: Int) {
        if (!sentPitches.remove(pitch)) return
        val message = byteArrayOf(0x80.toByte(), pitch.toByte(), 0)
        activeSender?.send(message)
        bleKeyboard?.send(message)
        BleMidiPeripheral.send(message)
    }

    /** Releases every note this app sent; not a MIDI "all notes off", which would also cut notes played on the other side. */
    fun sendAllNotesOff() {
        sentPitches.toList().forEach(::sendNoteOff)
    }

    private fun releaseSoundingNotes() {
        sustain.reset()
        soundingPitches.toList().forEach { pitch ->
            if (soundingPitches.remove(pitch)) PianoPlayer.noteOff(pitch)
        }
    }

    /** The keys held now, read whole (they change on MIDI threads). */
    fun pressedNow(): Set<Int> = pressedKeysMutex.withLock { pressedKeys.toSet() }

    private fun syncPressedKeys() {
        pressedKeysMutex.withLock {
            val combined = virtualPresses + externalPresses
            val toRemove = pressedKeys.filter { it !in combined }
            pressedKeys.removeAll(toRemove)
            combined.forEach { if (it !in pressedKeys) pressedKeys.add(it) }
        }
    }
}
