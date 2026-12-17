package com.lumenchord.pianoweave.midi

import java.io.File
import java.io.InputStream

// The Android app's files and streams for the shared readers, which read bytes

fun SimpleMidiReader.parse(file: File): List<MidiNoteEvent> = parseSong(file).notes

fun SimpleMidiReader.parse(inputStream: InputStream): List<MidiNoteEvent> = parseSong(inputStream).notes

/** An empty song for a missing or empty file. */
fun SimpleMidiReader.parseSong(file: File): MidiSong {
    if (!file.exists() || file.length() == 0L) return parseSong(ByteArray(0))
    return parseSong(file.readBytes())
}

fun SimpleMidiReader.parseSong(inputStream: InputStream): MidiSong = parseSong(inputStream.readBytes())

/** The variants in [file]; empty for a plain MIDI file or one that can't be read. */
fun MidiVariants.read(file: File): Map<String, ByteArray> = runCatching { read(file.readBytes()) }.getOrDefault(emptyMap())
