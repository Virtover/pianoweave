package com.lumenchord.pianoweave.playback

/** A reentrant lock for state shared between a player's thread and the screen's. */
expect class Lock() {
    fun <T> with(block: () -> T): T
}
