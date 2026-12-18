package com.lumenchord.pianoweave.midi

import org.junit.Assert.assertEquals
import org.junit.Test

class MidiNoteParserTest {

    private val events = mutableListOf<String>()
    private val sysEx = mutableListOf<List<Int>>()
    private val parser = MidiNoteParser(
        onNoteOn = { pitch, velocity -> events += "on $pitch $velocity" },
        onNoteOff = { pitch -> events += "off $pitch" },
        onSysEx = { m -> sysEx += m.map { it.toInt() and 0xFF } }
    )

    @Test
    fun shortSysExIsHandedOnWhole() {
        feed(0xF0, 0x7D, 0x50)
        feed(0x57, 0x11, 1, 0xF7, 0x90, 60, 100)
        assertEquals(listOf(listOf(0xF0, 0x7D, 0x50, 0x57, 0x11, 1, 0xF7)), sysEx)
        assertEquals(listOf("on 60 100"), events)
    }

    @Test
    fun longSysExIsSkipped() {
        feed(0xF0, *IntArray(100) { 1 }, 0xF7, 0xF0, 0x7D, 0xF7)
        assertEquals(listOf(listOf(0xF0, 0x7D, 0xF7)), sysEx)
    }

    @Test
    fun sysExCutShortByAStatusIsDropped() {
        feed(0xF0, 0x7D, 0x50, 0x90, 60, 100, 0xF7)
        assertEquals(emptyList<List<Int>>(), sysEx)
        assertEquals(listOf("on 60 100"), events)
    }

    private fun feed(vararg bytes: Int, offset: Int = 0, count: Int = bytes.size) =
        parser.feed(ByteArray(bytes.size) { bytes[it].toByte() }, offset, count)

    @Test
    fun noteOnAndOff() {
        feed(0x90, 60, 100, 0x80, 60, 0)
        assertEquals(listOf("on 60 100", "off 60"), events)
    }

    @Test
    fun noteOnWithZeroVelocityIsNoteOff() {
        feed(0x90, 60, 100, 0x90, 60, 0)
        assertEquals(listOf("on 60 100", "off 60"), events)
    }

    @Test
    fun anyChannelIsAccepted() {
        feed(0x93, 62, 80, 0x8F, 62, 0)
        assertEquals(listOf("on 62 80", "off 62"), events)
    }

    @Test
    fun runningStatusChord() {
        feed(0x90, 60, 100, 64, 90, 67, 80)
        assertEquals(listOf("on 60 100", "on 64 90", "on 67 80"), events)
    }

    @Test
    fun runningStatusReleaseWithZeroVelocity() {
        feed(0x90, 60, 100, 60, 0)
        assertEquals(listOf("on 60 100", "off 60"), events)
    }

    @Test
    fun messageSplitAcrossPackets() {
        feed(0x90, 60)
        feed(100)
        feed(64, 90)
        assertEquals(listOf("on 60 100", "on 64 90"), events)
    }

    @Test
    fun realTimeBytesInsideMessageAreIgnored() {
        feed(0x90, 0xF8, 60, 0xFE, 100, 0xF8, 64, 90)
        assertEquals(listOf("on 60 100", "on 64 90"), events)
    }

    @Test
    fun sysExIsSkipped() {
        // Data bytes inside SysEx must not continue the earlier note running status
        feed(0x90, 59, 1, 0xF0, 0x7E, 60, 100, 0xF7, 0x90, 62, 70)
        assertEquals(listOf("on 59 1", "on 62 70"), events)
    }

    @Test
    fun otherMessagesAreNotMistakenForNotes() {
        // Sustain pedal, program change (1 data byte), aftertouch, pitch bend, then a note
        feed(0xB0, 64, 127, 0xC0, 5, 0xD0, 40, 0xE0, 0, 64, 0x90, 60, 100)
        assertEquals(listOf("on 60 100"), events)
    }

    @Test
    fun runningStatusAfterControlChangeIsNotANote() {
        feed(0xB0, 64, 127, 64, 0)
        assertEquals(emptyList<String>(), events)
    }

    @Test
    fun systemCommonClearsRunningStatus() {
        feed(0x90, 60, 100, 0xF2, 0, 0, 62, 70)
        assertEquals(listOf("on 60 100"), events)
    }

    @Test
    fun strayDataBeforeAnyStatusIsIgnored() {
        feed(60, 100, 0x90, 62, 70)
        assertEquals(listOf("on 62 70"), events)
    }

    @Test
    fun respectsOffsetAndCount() {
        feed(0x90, 1, 1, 0x90, 60, 100, 0x90, 2, 2, offset = 3, count = 3)
        assertEquals(listOf("on 60 100"), events)
    }

    @Test
    fun otherChannelMessagesAreSkippedWholeAndRunningStatusGoesOn() {
        // Pitch bend, program change, channel and key pressure, each with running status of its own
        feed(0xE0, 0, 64, 1, 2, 0xC0, 5, 6, 0xD0, 30, 31, 0xA0, 60, 10, 61, 11, 0x90, 62, 90, 63, 91)
        assertEquals(listOf("on 62 90", "on 63 91"), events)
    }

    @Test
    fun realTimeBytesInsideAMessageChangeNothing() {
        feed(0x90, 0xF8, 60, 0xFE, 100, 0xFA, 61, 0xFC, 101)
        assertEquals(listOf("on 60 100", "on 61 101"), events)
    }

    @Test
    fun systemCommonEndsRunningStatus() {
        // Song position and song select end it: their data bytes are no notes, nor is what follows them
        feed(0x90, 60, 100, 0xF2, 1, 2, 61, 100, 0xF3, 4, 62, 100)
        assertEquals(listOf("on 60 100"), events)
    }

    @Test
    fun aBurstLosesNothing() {
        val bytes = (0 until 500).flatMap { listOf(0x90 + it % 16, 20 + it % 80, 1 + it % 127, 0x80 + it % 16, 20 + it % 80, 0) }
        bytes.chunked(7).forEach { c -> feed(*c.toIntArray()) }
        assertEquals(1000, events.size)
        assertEquals(500, events.count { it.startsWith("off") })
    }
}
