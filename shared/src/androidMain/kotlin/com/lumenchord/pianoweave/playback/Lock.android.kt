package com.lumenchord.pianoweave.playback

import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

actual class Lock actual constructor() {
    private val lock = ReentrantLock()

    actual fun <T> with(block: () -> T): T = lock.withLock(block)
}
