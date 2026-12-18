package com.lumenchord.pianoweave.midi

import android.content.Context
import android.media.midi.MidiDevice
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiInputPort
import android.media.midi.MidiManager
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Two virtual keyboards through Android's MIDI stack ([LoopbackMidiService], [LoopbackMidiService2]): which one plays,
 * the user's choice of it, the fall back when one goes, and what a keyboard may send, all the way to the keys on screen.
 * A plugged-in USB keyboard is a real person's to test (it is chosen by the same rules, [MidiDeviceChoiceTest]).
 */
@RunWith(AndroidJUnit4::class)
class MidiDeviceChoiceInstrumentedTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private val manager = context.getSystemService(Context.MIDI_SERVICE) as MidiManager
    private val toggle = "${instrumentation.context.packageName}/${LoopbackToggleReceiver::class.java.name}"
    private val opened = HashMap<String, Pair<MidiDevice, MidiInputPort>>()

    @Before
    fun setUp() {
        plug(1, true)
        plug(2, true)
        instrumentation.runOnMainSync { MidiInputManager.initialize(context) }
        assertTrue("both seen", waitFor(15_000) { MidiInputManager.devices.count { it.name.startsWith("Test Keyboard") } == 2 })
    }

    @After
    fun tearDown() {
        for ((device, port) in opened.values) { runCatching { port.close() }; runCatching { device.close() } }
        plug(2, false)
        plug(1, true)
        // Its going is in the next test's past
        waitFor(15_000) { MidiInputManager.devices.none { it.name == "Test Keyboard 2" } }
        // Back to the rules' own choice, as a user who never chose
        waitFor(15_000) { MidiInputManager.devices.any { it.name == "Test Keyboard" } }
        MidiInputManager.devices.firstOrNull { it.name == "Test Keyboard" }?.let { first -> instrumentation.runOnMainSync { MidiInputManager.chooseDevice(first.key) } }
        context.getSharedPreferences("piano_weave_prefs", Context.MODE_PRIVATE).edit().remove("midi_device").commit()
    }

    private fun key(name: String) = MidiInputManager.devices.firstOrNull { it.name == name }?.key ?: "(not there: $name)"
    private fun choose(name: String) { instrumentation.runOnMainSync { MidiInputManager.chooseDevice(key(name)) } ; assertTrue("$name plays", waitFor { MidiInputManager.playingKey == key(name) && MidiInputManager.isConnected }) }

    @Test
    fun theChosenOnePlaysTheOtherIsNotHeardAndTheChoiceIsKept() {
        choose("Test Keyboard 2")
        send("Test Keyboard", 0x90, 60, 100)
        send("Test Keyboard 2", 0x90, 62, 100)
        assertTrue(waitFor { 62 in MidiInputManager.pressedNow() })
        Thread.sleep(200)
        assertFalse("the other one is not heard", 60 in MidiInputManager.pressedNow())
        send("Test Keyboard 2", 0x80, 62, 0)
        assertTrue(waitFor { MidiInputManager.pressedNow().isEmpty() })
        assertEquals(key("Test Keyboard 2"), context.getSharedPreferences("piano_weave_prefs", Context.MODE_PRIVATE).getString("midi_device", null))
        choose("Test Keyboard")
        send("Test Keyboard", 0x90, 64, 100)
        assertTrue("and back", waitFor { 64 in MidiInputManager.pressedNow() })
        send("Test Keyboard", 0x80, 64, 0)
    }

    @Test
    fun theOneChosenGoesMidNoteAndComesBack() {
        choose("Test Keyboard 2")
        send("Test Keyboard 2", 0xB0, 64, 127, 0x90, 65, 100)
        assertTrue(waitFor { 65 in MidiInputManager.pressedNow() })
        plug(2, false)
        assertTrue("the other plays", waitFor { MidiInputManager.playingKey == key("Test Keyboard") })
        assertTrue("nothing stuck", waitFor { MidiInputManager.pressedNow().isEmpty() && !MidiInputManager.isSustaining(65) })
        plug(2, true)
        assertTrue("taken again when it is back", waitFor(15_000) { MidiInputManager.devices.any { it.name == "Test Keyboard 2" } && MidiInputManager.playingKey == key("Test Keyboard 2") })
    }

    @Test
    fun noneOfThemHeard() {
        instrumentation.runOnMainSync { MidiInputManager.chooseDevice(MidiDeviceChoice.NONE) }
        assertTrue(waitFor { MidiInputManager.playingKey == null && !MidiInputManager.isConnected })
        send("Test Keyboard", 0x90, 60, 100)
        send("Test Keyboard 2", 0x90, 61, 100)
        Thread.sleep(400)
        assertTrue(MidiInputManager.pressedNow().isEmpty())
    }

    @Test
    fun whatAKeyboardSendsAllTheWayToTheKeys() {
        choose("Test Keyboard")
        val k = "Test Keyboard"
        // Every channel, velocity 0 as an off, running status
        for (ch in 0..15) send(k, 0x90 + ch, 40 + ch, 90)
        assertTrue(waitFor { MidiInputManager.pressedNow() == (40..55).toSet() })
        send(k, 0x90, 40, 0, 41, 0, 42, 0)
        for (ch in 3..15) send(k, 0x80 + ch, 40 + ch, 0)
        assertTrue(waitFor { MidiInputManager.pressedNow().isEmpty() })
        // Ten fingers at once, and what isn't a note in between: ignored
        send(k, 0xF8, 0xFE, 0xE0, 0, 64, 0xC0, 5, 0xF0, 0x7E, 1, 2, 0xF7, 0xD0, 30, 0xA0, 60, 10)
        send(k, *(0 until 10).flatMap { listOf(0x90, 60 + it, 80) }.toIntArray())
        assertTrue(waitFor { MidiInputManager.pressedNow() == (60..69).toSet() })
        // The pedal: half down holds as down, the notes ring after their keys are up, then stop with it
        send(k, 0xB0, 64, 70, *(0 until 10).flatMap { listOf(0x80, 60 + it, 0) }.toIntArray())
        assertTrue(waitFor { MidiInputManager.pressedNow().isEmpty() && MidiInputManager.isSustaining(60) })
        send(k, 0xB0, 64, 20)
        assertTrue(waitFor { !MidiInputManager.isSustaining(60) })
        // A burst: several hundred, none lost, none stuck
        repeat(20) { r -> send(k, *(0 until 12).flatMap { listOf(0x90, 30 + it, 60 + r, 0x80, 30 + it, 0) }.toIntArray()) }
        send(k, *(0 until 60).map { 0x90 + 0 }.zip((30 until 90).toList()).flatMap { (s, n) -> listOf(s, n, 70) }.toIntArray())
        assertTrue("sixty held after a burst", waitFor { MidiInputManager.pressedNow().size == 60 })
        send(k, 0xB0, 123, 0)
        assertTrue("all off lets go of everything", waitFor { MidiInputManager.pressedNow().isEmpty() })
    }

    @Test
    fun theRemoteControlMessages() {
        choose("Test Keyboard")
        val got = Collections.synchronizedList(ArrayList<RemoteControl.Command>())
        val scope = CoroutineScope(Dispatchers.Default)
        val started = CountDownLatch(1)
        scope.launch { started.countDown(); RemoteControl.commands.collect { got += it } }
        started.await(2, TimeUnit.SECONDS)
        Thread.sleep(100)
        send("Test Keyboard", 0xF0, 0x7D, 0x50, 0x57, 0x11, 1, 0xF7, 0xF0, 0x7D, 0x50, 0x57, 0x12, 0, 0xF7, 0xF0, 0x7D, 0x50, 0x57, 0x13, 0, 75, 0xF7)
        assertTrue("$got", waitFor { got.size >= 3 })
        scope.cancel()
        assertEquals(RemoteControl.Command.Play(true), got[0])
        assertEquals(RemoteControl.Command.WaitMode(false), got[1])
        assertTrue(got[2] is RemoteControl.Command.Speed)
    }

    private fun send(product: String, vararg bytes: Int) {
        val port = opened.getOrPut(product) {
            var info: MidiDeviceInfo? = null
            waitFor { @Suppress("DEPRECATION") run { info = manager.devices.firstOrNull { it.properties.getString(MidiDeviceInfo.PROPERTY_PRODUCT) == product } }; info != null }
            assertNotNull("$product not found", info)
            val latch = CountDownLatch(1)
            var device: MidiDevice? = null
            manager.openDevice(info, { device = it; latch.countDown() }, Handler(Looper.getMainLooper()))
            assertTrue(latch.await(5, TimeUnit.SECONDS))
            device!! to device!!.openInputPort(1)
        }.second
        val data = ByteArray(bytes.size) { bytes[it].toByte() }
        port.send(data, 0, data.size)
    }

    private fun plug(which: Int, on: Boolean) {
        if (!on) opened.remove(if (which == 2) "Test Keyboard 2" else "Test Keyboard")?.let { (d, p) -> runCatching { p.close() }; runCatching { d.close() } }
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand("am broadcast -n $toggle --ez enabled $on --ei which $which")).use { it.readBytes() }
    }

    private fun waitFor(timeoutMs: Long = 5000, condition: () -> Boolean): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return true
            Thread.sleep(20)
        }
        return condition()
    }
}
