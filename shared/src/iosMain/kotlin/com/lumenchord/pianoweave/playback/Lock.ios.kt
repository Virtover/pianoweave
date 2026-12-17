package com.lumenchord.pianoweave.playback

import platform.Foundation.NSRecursiveLock

actual class Lock actual constructor() {
    private val lock = NSRecursiveLock()

    actual fun <T> with(block: () -> T): T {
        lock.lock()
        try {
            return block()
        } finally {
            lock.unlock()
        }
    }
}
