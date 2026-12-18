package com.lumenchord.pianoweave.midi

/**
 * Which of the MIDI devices there are plays into the app. A phone has one plug, so a real keyboard is never a question:
 * the one that came last of those plugged in (USB) or connected in the app (Bluetooth) plays, at once, also over a
 * virtual port (another app's, a test device) the user chose before it came. Among virtual ports, the user's choice
 * plays, else the first; "none" lets none of them play. The user's choice in the settings overrides all of that until
 * the next real keyboard comes. Plain code, checked by `MidiDeviceChoiceTest`.
 */
class MidiDeviceChoice {
    enum class Kind { USB, BLUETOOTH, VIRTUAL }

    /** A device there is: [key] the same each time it comes back; [came] when, in the order of arrivals. */
    data class Device(val key: String, val name: String, val kind: Kind, val came: Long)

    private val devices = LinkedHashMap<String, Device>()
    private var clock = 0L

    /** The user's choice ([NONE]: no virtual port), and when it was made, in the order of arrivals. */
    var chosen: String? = null
        private set
    private var chosenAt = -1L

    /** What there is, in the order they came. */
    val all: List<Device> get() = devices.values.toList()

    /** A device came (or was there at the start, in [came] order); its key decides whether it is the one chosen. */
    fun added(key: String, name: String, kind: Kind) { devices[key] = Device(key, name, kind, ++clock) }

    fun removed(key: String) { devices.remove(key) }

    /** The choice kept from before: it counts as older than anything there is now. */
    fun restore(key: String?) { chosen = key; chosenAt = -1 }

    /** The user chose [key] (a device's, or [NONE]). */
    fun choose(key: String?) { chosen = key; chosenAt = ++clock }

    /** The one to play now, or null. */
    fun active(): Device? {
        val picked = chosen?.let { devices[it] }
        val real = devices.values.filter { it.kind != Kind.VIRTUAL }.maxByOrNull { it.came }
        if (picked != null && (real == null || chosenAt > real.came)) return picked
        if (real != null) return real
        if (chosen == NONE && chosenAt >= 0 || chosen == NONE && picked == null) return null
        return devices.values.firstOrNull { it.kind == Kind.VIRTUAL }
    }

    companion object {
        /** Chosen: no virtual port plays (a real keyboard still does). */
        const val NONE = "none"
    }
}
