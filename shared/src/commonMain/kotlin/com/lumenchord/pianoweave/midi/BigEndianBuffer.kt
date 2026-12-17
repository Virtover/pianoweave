package com.lumenchord.pianoweave.midi

/**
 * The part of java.nio.ByteBuffer that reading MIDI needs, big-endian, for code shared with iOS. Same rules: reading
 * past the limit and moving the position outside 0..limit throw, as they did.
 */
internal class BigEndianBuffer private constructor(private val bytes: ByteArray) {
    private var position = 0

    fun position(): Int = position

    fun position(newPosition: Int): BigEndianBuffer {
        if (newPosition < 0 || newPosition > bytes.size) throw IllegalArgumentException("Bad position $newPosition/${bytes.size}")
        position = newPosition
        return this
    }

    fun limit(): Int = bytes.size

    fun remaining(): Int = bytes.size - position

    fun hasRemaining(): Boolean = position < bytes.size

    fun get(): Byte {
        if (position >= bytes.size) throw IndexOutOfBoundsException("Buffer underflow")
        return bytes[position++]
    }

    val short: Short
        get() {
            if (remaining() < 2) throw IndexOutOfBoundsException("Buffer underflow")
            val value = ((bytes[position].toInt() and 0xFF) shl 8) or (bytes[position + 1].toInt() and 0xFF)
            position += 2
            return value.toShort()
        }

    fun getInt(): Int {
        if (remaining() < 4) throw IndexOutOfBoundsException("Buffer underflow")
        return getInt(position).also { position += 4 }
    }

    /** The int at [index], without moving. */
    fun getInt(index: Int): Int {
        if (index < 0 || index + 4 > bytes.size) throw IndexOutOfBoundsException("Index $index/${bytes.size}")
        return ((bytes[index].toInt() and 0xFF) shl 24) or ((bytes[index + 1].toInt() and 0xFF) shl 16) or
            ((bytes[index + 2].toInt() and 0xFF) shl 8) or (bytes[index + 3].toInt() and 0xFF)
    }

    companion object {
        fun wrap(bytes: ByteArray) = BigEndianBuffer(bytes)
    }
}
