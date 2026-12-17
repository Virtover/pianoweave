package com.lumenchord.pianoweave.util

/** Wall-clock time in milliseconds since 1970 (System.currentTimeMillis on Android). */
expect fun currentTimeMillis(): Long

/**
 * A steady clock in nanoseconds for timing playback (System.nanoTime on Android, so the app's own code and the
 * shared code read the same clock). Only differences between two readings mean anything.
 */
expect fun nanoTime(): Long
