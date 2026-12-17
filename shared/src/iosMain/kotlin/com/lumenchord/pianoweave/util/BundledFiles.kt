package com.lumenchord.pianoweave.util

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSBundle
import platform.Foundation.NSData
import platform.Foundation.dataWithContentsOfFile
import platform.posix.memcpy

/** A file the Xcode project copies into the app bundle, as bytes. */
fun bundledFile(name: String, extension: String): ByteArray {
    val path = NSBundle.mainBundle.pathForResource(name, extension)
        ?: error("$name.$extension is missing from the app bundle")
    val data = NSData.dataWithContentsOfFile(path) ?: error("Can't read $path")
    return data.toByteArray()
}

@OptIn(ExperimentalForeignApi::class)
fun NSData.toByteArray(): ByteArray {
    val size = length.toInt()
    val bytes = ByteArray(size)
    if (size > 0) bytes.usePinned { memcpy(it.addressOf(0), this.bytes, length) }
    return bytes
}
