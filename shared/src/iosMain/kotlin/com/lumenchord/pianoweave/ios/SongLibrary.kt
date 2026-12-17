package com.lumenchord.pianoweave.ios

import com.lumenchord.pianoweave.midi.SimpleMidiReader
import com.lumenchord.pianoweave.util.toByteArray
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileModificationDate
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.dataWithContentsOfURL
import platform.Foundation.timeIntervalSince1970
import platform.Foundation.writeToFile

/** A song in the library: a MIDI file in the app's Songs folder, named by its file. */
data class StoredSong(val title: String, val path: String, val addedAt: Long)

/**
 * The songs on this iPhone: MIDI files in Documents/Songs, which the Files app also shows (the Info.plist shares
 * the Documents folder), so songs can be added and taken out there too.
 */
@OptIn(ExperimentalForeignApi::class)
object SongLibrary {
    /** Bigger than any song; a file past it is not read into memory. */
    private const val MAX_FILE_BYTES = 32L * 1024 * 1024

    private val files = NSFileManager.defaultManager

    val folder: String by lazy {
        val documents = NSSearchPathForDirectoriesInDomains(NSDocumentDirectory, NSUserDomainMask, true).first() as String
        "$documents/Songs".also { files.createDirectoryAtPath(it, withIntermediateDirectories = true, attributes = null, error = null) }
    }

    /** The songs, newest first. */
    fun list(): List<StoredSong> {
        val names = files.contentsOfDirectoryAtPath(folder, error = null)?.filterIsInstance<String>().orEmpty()
        return names.filter { it.isMidiName() }.map { name ->
            val path = "$folder/$name"
            val modified = files.attributesOfItemAtPath(path, error = null)?.get(NSFileModificationDate) as? NSDate
            StoredSong(name.substringBeforeLast('.'), path, ((modified?.timeIntervalSince1970 ?: 0.0) * 1000).toLong())
        }.sortedByDescending { it.addedAt }
    }

    fun read(song: StoredSong): ByteArray? = NSData.dataWithContentsOfFile(song.path)?.toByteArray()

    fun delete(song: StoredSong) {
        files.removeItemAtPath(song.path, error = null)
    }

    /**
     * Copies the MIDI file at [url] (the document picker's copy, or a file another app opened us with) into the
     * library. The song, or why not: a file that isn't MIDI, or has no notes, is refused.
     */
    fun import(url: NSURL): Result<StoredSong> {
        val scoped = url.startAccessingSecurityScopedResource()
        try {
            val name = url.lastPathComponent ?: "Song.mid"
            val size = (files.attributesOfItemAtPath(url.path ?: "", error = null)?.get("NSFileSize") as? Number)?.toLong() ?: 0L
            if (size > MAX_FILE_BYTES) return Result.failure(ImportProblem("$name is too big for a song"))
            val bytes = NSData.dataWithContentsOfURL(url)?.toByteArray()
                ?: return Result.failure(ImportProblem("$name couldn't be read"))
            if (SimpleMidiReader.parseSong(bytes).notes.isEmpty()) {
                return Result.failure(ImportProblem("$name isn't a MIDI file with notes"))
            }
            val title = name.substringBeforeLast('.').ifBlank { "Song" }.sanitized()
            val path = freePath(title)
            if (!bytes.toNSData().writeToFile(path, atomically = true)) {
                return Result.failure(ImportProblem("$name couldn't be saved"))
            }
            return Result.success(StoredSong(path.substringAfterLast('/').substringBeforeLast('.'), path, NSDate().timeIntervalSince1970.toLong() * 1000))
        } finally {
            if (scoped) url.stopAccessingSecurityScopedResource()
        }
    }

    /** "Title.mid", or "Title 2.mid" and so on if a song already has the name. */
    private fun freePath(title: String): String {
        var path = "$folder/$title.mid"
        var n = 2
        while (files.fileExistsAtPath(path)) path = "$folder/$title ${n++}.mid"
        return path
    }

    private fun String.isMidiName() = endsWith(".mid", ignoreCase = true) || endsWith(".midi", ignoreCase = true)

    /** A name that is safe as a file name. */
    private fun String.sanitized() = map { if (it == '/' || it == ':' || it.isISOControl()) '_' else it }.joinToString("").take(120)
}

class ImportProblem(message: String) : Exception(message)

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
fun ByteArray.toNSData(): NSData = usePinned { NSData.create(bytes = it.addressOf(0), length = size.toULong()) }
