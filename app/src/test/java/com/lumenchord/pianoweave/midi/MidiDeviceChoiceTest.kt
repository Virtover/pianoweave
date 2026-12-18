package com.lumenchord.pianoweave.midi

import com.lumenchord.pianoweave.midi.MidiDeviceChoice.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MidiDeviceChoiceTest {
    private fun MidiDeviceChoice.key() = active()?.key

    @Test
    fun `a keyboard plugged in plays at once, also after a virtual port the user chose`() {
        val c = MidiDeviceChoice()
        c.added("test", "Test Keyboard", Kind.VIRTUAL)
        assertEquals("a virtual port by itself plays", "test", c.key())
        c.choose("test")
        c.added("usb", "Piano", Kind.USB)
        assertEquals("usb", c.key())
        c.removed("usb")
        assertEquals("back to the port chosen", "test", c.key())
    }

    @Test
    fun `the user may still pick a virtual port over the keyboard, till the next one comes`() {
        val c = MidiDeviceChoice()
        c.added("usb", "Piano", Kind.USB)
        c.added("app", "Synth app", Kind.VIRTUAL)
        assertEquals("usb", c.key())
        c.choose("app")
        assertEquals("app", c.key())
        c.added("usb2", "Other piano", Kind.USB)
        assertEquals("usb2", c.key())
    }

    @Test
    fun `bluetooth takes over, and going back is to the wired keyboard, then to the port chosen`() {
        val c = MidiDeviceChoice()
        c.added("test", "Test Keyboard", Kind.VIRTUAL)
        c.added("other", "Other port", Kind.VIRTUAL)
        c.choose("other")
        c.added("usb", "Piano", Kind.USB)
        c.added("ble", "SimKeys", Kind.BLUETOOTH)
        assertEquals("ble", c.key())
        c.removed("ble")
        assertEquals("usb", c.key())
        c.added("ble", "SimKeys", Kind.BLUETOOTH)
        assertEquals("ble", c.key())
        c.removed("usb")
        assertEquals("unplugging the wired one leaves bluetooth", "ble", c.key())
        c.removed("ble")
        assertEquals("other", c.key())
    }

    @Test
    fun `the choice kept from before is taken again when its device comes back, but no real keyboard waits for it`() {
        val c = MidiDeviceChoice()
        c.restore("other")
        c.added("test", "Test Keyboard", Kind.VIRTUAL)
        assertEquals("not the one chosen: the first virtual one meanwhile", "test", c.key())
        c.added("other", "Other port", Kind.VIRTUAL)
        assertEquals("other", c.key())
        c.added("usb", "Piano", Kind.USB)
        assertEquals("usb", c.key())
    }

    @Test
    fun `none, no virtual port plays, a keyboard still does`() {
        val c = MidiDeviceChoice()
        c.added("test", "Test Keyboard", Kind.VIRTUAL)
        c.choose(MidiDeviceChoice.NONE)
        assertNull(c.key())
        c.added("usb", "Piano", Kind.USB)
        assertEquals("usb", c.key())
        c.removed("usb")
        assertNull(c.key())
        val kept = MidiDeviceChoice().apply { restore(MidiDeviceChoice.NONE); added("test", "Test Keyboard", Kind.VIRTUAL) }
        assertNull("kept from before too", kept.key())
    }
}
