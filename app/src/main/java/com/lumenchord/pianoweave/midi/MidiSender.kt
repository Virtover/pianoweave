package com.lumenchord.pianoweave.midi

import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Writes messages to a MIDI device on a thread of its own, in order: a write blocks for as long as the other side reads
 * nothing (a computer asleep, an app the system froze), which must never stop the screen or the playback.
 *
 * At most [capacity] messages wait. When the other side has fallen that far behind, new ones are dropped; once it reads
 * again, what waited is late and dropped too, and [onCaughtUp] is called (on this thread): it then gets everything anew.
 */
internal class MidiSender(
    private val write: (ByteArray) -> Unit,
    private val close: () -> Unit,
    private val onCaughtUp: () -> Unit,
    private val capacity: Int = 512
) {
    private val queue = LinkedBlockingQueue<ByteArray>()
    private val isBehind = AtomicBoolean(false)
    @Volatile private var isClosed = false

    private val thread = Thread(::run, "midi-sender").apply { isDaemon = true; start() }

    /** Queues [message]; false when it was dropped. Never blocks. */
    fun send(message: ByteArray): Boolean {
        if (isClosed) return false
        if (isBehind.get() || queue.size >= capacity) {
            isBehind.set(true)
            return false
        }
        return queue.offer(message)
    }

    /**
     * Writes what still waits (a song's note offs), then closes the port; nothing more is taken. Waits for that a moment
     * at most, so the device can be closed after it.
     */
    fun close() {
        isClosed = true
        queue.offer(END)
        thread.join(CLOSE_WAIT_MS)
    }

    private fun run() {
        try {
            while (true) {
                val message = queue.take()
                if (message === END) return
                runCatching { write(message) }
                if (isBehind.get() && !isClosed) {
                    queue.clear()
                    // Closed meanwhile: the end may be among what was cleared
                    if (isClosed) return
                    // Notes left on when their ends were dropped
                    runCatching { write(ALL_NOTES_OFF) }
                    isBehind.set(false)
                    onCaughtUp()
                }
            }
        } finally {
            runCatching { close.invoke() }
        }
    }

    private companion object {
        const val CLOSE_WAIT_MS = 100L
        val END = ByteArray(0)
        val ALL_NOTES_OFF = byteArrayOf(0xB0.toByte(), 123, 0)
    }
}
