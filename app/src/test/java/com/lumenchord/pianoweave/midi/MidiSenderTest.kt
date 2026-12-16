package com.lumenchord.pianoweave.midi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit

class MidiSenderTest {

    private val written = Collections.synchronizedList(mutableListOf<Int>())

    private fun message(i: Int) = byteArrayOf(i.toByte())

    @Test
    fun `messages are written in order, and the port closed after the last`() {
        val closed = CountDownLatch(1)
        val sender = MidiSender({ written.add(it[0].toInt()) }, closed::countDown, {})
        for (i in 1..50) assertTrue(sender.send(message(i)))
        sender.close()
        assertTrue(closed.await(5, TimeUnit.SECONDS))
        assertEquals((1..50).toList(), written)
        assertFalse(sender.send(message(51)))
    }

    @Test
    fun `a device that reads nothing never holds the caller up, and starts over once it reads`() {
        val reads = Semaphore(0)
        val caughtUp = CountDownLatch(1)
        val sender = MidiSender({ reads.acquire(); written.add(it[0].toInt()) }, {}, caughtUp::countDown, capacity = 4)
        val taken = (1..100).count { sender.send(message(it)) }
        assertTrue("$taken taken", taken in 4..5)
        reads.release(1_000)
        assertTrue(caughtUp.await(5, TimeUnit.SECONDS))
        // Only what was being written, then its notes released
        assertEquals(listOf(1, 0xB0.toByte().toInt()), written.toList())
        assertTrue(sender.send(message(7)))
        sender.close()
    }

    @Test
    fun `closing while the device reads nothing doesn't wait for it`() {
        val reads = Semaphore(0)
        val closed = CountDownLatch(1)
        val sender = MidiSender({ reads.acquire() }, closed::countDown, {}, capacity = 2)
        for (i in 1..10) sender.send(message(i))
        sender.close()
        assertEquals(1, closed.count)
        reads.release(1_000)
        assertTrue(closed.await(5, TimeUnit.SECONDS))
    }
}
