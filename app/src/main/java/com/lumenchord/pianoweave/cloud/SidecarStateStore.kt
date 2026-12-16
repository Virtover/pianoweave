package com.lumenchord.pianoweave.cloud

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * [SidecarState] of each song by its Drive file id, so a sync downloads a song's file only when its sidecars changed on
 * one side. Lost or damaged, it costs one download per song with sidecars, nothing more: written whole to a temporary
 * file and renamed over the old one, so a crash leaves the old state or the new one.
 *
 * [kinds] stands for the kinds of sidecar this version keeps: states an older version wrote, which passed over the kinds
 * it didn't know, count for nothing where the two sides differed, so an updated app takes what it left in Drive.
 */
class SidecarStateStore(private val file: File, private val kinds: String = "") {

    private val gson = Gson()
    private var states: MutableMap<String, List<String?>>? = null

    @Synchronized
    fun get(cloudFileId: String): SidecarState? =
        load()[cloudFileId]?.takeIf { it.size == 2 }?.let { SidecarState(it[0], it[1]) }

    @Synchronized
    fun put(cloudFileId: String, state: SidecarState) {
        val all = load()
        if (all[cloudFileId] == listOf(state.drive, state.local)) return
        all[cloudFileId] = listOf(state.drive, state.local)
        save(all)
    }

    /** Forgets songs no longer in Drive. */
    @Synchronized
    fun retainOnly(cloudFileIds: Set<String>) {
        val all = load()
        if (all.keys.retainAll(cloudFileIds + KINDS)) save(all)
    }

    private fun load(): MutableMap<String, List<String?>> = states ?: try {
        val type = object : TypeToken<Map<String, List<String?>>>() {}.type
        gson.fromJson<Map<String, List<String?>>>(file.readText(), type)?.toMutableMap()
    } catch (e: Exception) {
        null
    }.let { it ?: mutableMapOf() }.also { all ->
        if (kinds.isNotEmpty() && all[KINDS] != listOf(kinds)) {
            all.values.removeAll { it.size != 2 || it[0] != it[1] }
            all[KINDS] = listOf(kinds)
        }
        states = all
    }

    private fun save(all: Map<String, List<String?>>) {
        val temp = File(file.parentFile, file.name + ".tmp")
        try {
            file.parentFile?.mkdirs()
            FileOutputStream(temp).use { out ->
                out.write(gson.toJson(all).toByteArray(Charsets.UTF_8))
                out.fd.sync()
            }
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (e: Exception) {
            // Kept in memory for this run; the next one downloads what it can't tell
            temp.delete()
        }
    }

    private companion object {
        /** No Drive id: the [kinds] the states were written with. */
        const val KINDS = "#kinds"
    }
}
