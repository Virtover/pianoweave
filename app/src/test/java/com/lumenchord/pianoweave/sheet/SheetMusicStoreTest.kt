package com.lumenchord.pianoweave.sheet

import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/**
 * The sheet music cache across crashes and power cuts. Whatever state a write was cut off in, a read gives the
 * last whole entry or none at all: never part of one, never a damaged one, and never an exception.
 *
 * [aProcessKilledMidWriteNeverLeavesADamagedEntry] kills a real process (as the system or a dead battery stops the
 * app) at random moments while it writes; the other tests make the states a power cut can leave on the disk.
 */
class SheetMusicStoreTest {
    private lateinit var dir: File
    private val key = SheetMusicStore.keyFor("song".toByteArray())

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("sheet-store").toFile()
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun keepsWhatWasWritten() {
        val store = SheetMusicStore(dir)
        val data = Random(1).nextBytes(10_000)
        store.write(key, SheetMusicStore.Kind.SCORE, data)
        assertArrayEquals(data, store.read(key, SheetMusicStore.Kind.SCORE))
        // Another kind of the same song is separate, and nothing yet
        assertNull(store.read(key, SheetMusicStore.Kind.MUSICXML))
        // A new instance (the app started again) reads it from the disk
        assertArrayEquals(data, SheetMusicStore(dir).read(key, SheetMusicStore.Kind.SCORE))
    }

    @Test
    fun anEntryCutShortAtAnyLengthIsDroppedNotRead() {
        // A power cut can leave the renamed file with only part of its data: every possible length
        val store = SheetMusicStore(dir)
        val data = """{"version":1,"title":"Nocturne"}""".toByteArray()
        store.write(key, SheetMusicStore.Kind.SCORE, data)
        val file = File(dir, "$key.score")
        val whole = file.readBytes()
        for (length in 0 until whole.size) {
            file.writeBytes(whole.copyOf(length))
            assertNull("cut to $length bytes", store.read(key, SheetMusicStore.Kind.SCORE))
            assertFalse("a damaged entry is deleted", file.exists())
        }
        // Zeros where the data was (blocks allocated, never written)
        file.writeBytes(ByteArray(whole.size))
        assertNull(store.read(key, SheetMusicStore.Kind.SCORE))
    }

    @Test
    fun anyChangedByteIsCaught() {
        val store = SheetMusicStore(dir)
        val data = Random(2).nextBytes(300)
        store.write(key, SheetMusicStore.Kind.SCORE, data)
        val file = File(dir, "$key.score")
        val whole = file.readBytes()
        for (index in whole.indices) {
            val damaged = whole.copyOf()
            damaged[index] = (damaged[index].toInt() xor 0x20).toByte()
            file.writeBytes(damaged)
            assertNull("byte $index changed", store.read(key, SheetMusicStore.Kind.SCORE))
        }
        // Extra bytes after a whole entry
        file.writeBytes(whole + byteArrayOf(0))
        assertNull(store.read(key, SheetMusicStore.Kind.SCORE))
    }

    @Test
    fun aCrashBeforeTheRenameKeepsTheOldEntry() {
        val store = SheetMusicStore(dir)
        val old = "old".toByteArray()
        store.write(key, SheetMusicStore.Kind.SCORE, old)
        store.beforeCommit = { throw IllegalStateException("power cut") }
        runCatching { store.write(key, SheetMusicStore.Kind.SCORE, "new".toByteArray()) }
        store.beforeCommit = null
        assertArrayEquals(old, store.read(key, SheetMusicStore.Kind.SCORE))
        assertEquals("no temporary file is left by a failed write", listOf("$key.score"), dir.list()!!.toList())
    }

    @Test
    fun temporaryFilesACrashLeftAreIgnoredAndCleanedUp() {
        val store = SheetMusicStore(dir)
        // Left by a process killed mid-write, an hour ago: half an entry under a temporary name
        val leftover = File(dir, "$key.score.tmp-123")
        leftover.writeBytes("PWSHEET1 score 99 ab".toByteArray())
        leftover.setLastModified(System.currentTimeMillis() - 60 * 60 * 1000)
        assertNull(store.read(key, SheetMusicStore.Kind.SCORE))
        store.write(SheetMusicStore.keyFor("other".toByteArray()), SheetMusicStore.Kind.SCORE, "x".toByteArray())
        assertFalse(leftover.exists())
    }

    @Test
    fun keysAreOnlyHashesSoNoNameReachesOtherFiles() {
        val store = SheetMusicStore(dir)
        assertNull(store.read("../../secrets", SheetMusicStore.Kind.SCORE))
        assertTrue(runCatching { store.write("../x", SheetMusicStore.Kind.SCORE, byteArrayOf(1)) }.isFailure)
    }

    @Test
    fun theOldestEntriesMakeRoom() {
        val store = SheetMusicStore(dir, maxEntries = 3)
        val keys = (1..5).map { SheetMusicStore.keyFor(byteArrayOf(it.toByte())) }
        keys.forEachIndexed { i, k ->
            store.write(k, SheetMusicStore.Kind.SCORE, byteArrayOf(i.toByte()))
            File(dir, "$k.score").setLastModified(1_000_000L * (i + 1))
        }
        assertEquals(3, dir.list()!!.size)
        assertNull(store.read(keys[0], SheetMusicStore.Kind.SCORE))
        assertArrayEquals(byteArrayOf(4), store.read(keys[4], SheetMusicStore.Kind.SCORE))
    }

    @Test
    fun entriesAreCompressedAndOlderUncompressedOnesStillRead() {
        val store = SheetMusicStore(dir)
        val score = """{"version":1,"events":[${(1..2000).joinToString(",") { """{"staff":1,"start":$it}""" }}]}""".toByteArray()
        store.write(key, SheetMusicStore.Kind.SCORE, score)
        assertTrue("stored compressed", File(dir, "$key.score").length() < score.size / 4)
        assertArrayEquals(score, store.read(key, SheetMusicStore.Kind.SCORE))

        // As an older version wrote it: the contents as they are
        val old = SheetMusicStore.keyFor("old song".toByteArray())
        val plain = """{"version":1}""".toByteArray()
        File(dir, "$old.score").writeBytes(SheetMusicStore.header(SheetMusicStore.Kind.SCORE, plain, "PWSHEET1") + plain)
        assertArrayEquals(plain, store.read(old, SheetMusicStore.Kind.SCORE))
    }

    @Test
    fun theOldestEntriesMakeRoomForTheBytesToo() {
        val store = SheetMusicStore(dir, maxEntries = 100, maxTotalBytes = 3_000)
        // Random bytes don't compress: each entry takes about 1,000 bytes
        val keys = (1..5).map { SheetMusicStore.keyFor(byteArrayOf(it.toByte())) }
        keys.forEachIndexed { i, k ->
            store.write(k, SheetMusicStore.Kind.SCORE, Random(i).nextBytes(900))
            File(dir, "$k.score").setLastModified(1_000_000L * (i + 1))
        }
        assertTrue(dir.listFiles()!!.sumOf { it.length() } <= 3_000)
        assertNull(store.read(keys[0], SheetMusicStore.Kind.SCORE))
        assertTrue(store.contains(keys[4], SheetMusicStore.Kind.SCORE))
    }

    @Test
    fun prefetchingStopsBeforeItWouldEvict() {
        val store = SheetMusicStore(dir, maxEntries = 4)
        assertTrue(store.hasRoomToPrefetch())
        (1..3).forEach { store.write(SheetMusicStore.keyFor(byteArrayOf(it.toByte())), SheetMusicStore.Kind.SCORE, byteArrayOf(1)) }
        // Three of four: what is made ahead stops at three quarters
        assertFalse(store.hasRoomToPrefetch())
    }

    @Test
    fun aProcessKilledMidWriteNeverLeavesADamagedEntry() {
        val javaBin = File(System.getProperty("java.home"), "bin/java").path
        // Only what the writer needs (Gradle's whole classpath is too long for a Windows command line)
        val classpath = listOf(CrashWriter::class.java, SheetMusicStore::class.java, Random::class.java)
            .map { File(it.protectionDomain.codeSource.location.toURI()).path }
            .distinct()
            .joinToString(File.pathSeparator)
        val random = Random(42)
        repeat(KILLS) { round ->
            val process = ProcessBuilder(javaBin, "-cp", classpath, CrashWriter::class.java.name, dir.path, key)
                .redirectErrorStream(true)
                .start()
            // Wait until it has finished one write, then kill it at a random moment of the ones after
            val ready = process.inputStream.bufferedReader().readLine()
            assertEquals("round $round", "ready", ready)
            Thread.sleep(random.nextLong(0, 120))
            process.destroyForcibly()
            assertTrue(process.waitFor(10, TimeUnit.SECONDS))

            val read = SheetMusicStore(dir).read(key, SheetMusicStore.Kind.SCORE)
            assertTrue(
                "round $round: the entry must be one of the whole versions written",
                read != null && (read.contentEquals(CrashWriter.payload(0)) || read.contentEquals(CrashWriter.payload(1)))
            )
        }
    }

    companion object {
        const val KILLS = 12
    }
}

/** Run in a process of its own by the test above: writes two versions of one entry, in turn, until killed. */
object CrashWriter {
    /** Two large versions, so a kill often lands in the middle of writing one. */
    fun payload(version: Int): ByteArray = Random(version).nextBytes(3 * 1024 * 1024)

    @JvmStatic
    fun main(args: Array<String>) {
        val store = SheetMusicStore(File(args[0]))
        val versions = listOf(payload(0), payload(1))
        store.write(args[1], SheetMusicStore.Kind.SCORE, versions[0])
        println("ready")
        System.out.flush()
        var i = 1
        while (true) {
            store.write(args[1], SheetMusicStore.Kind.SCORE, versions[i % 2])
            i++
        }
    }
}
