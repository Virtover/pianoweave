package com.lumenchord.pianoweave.ios

import platform.Foundation.NSUserDefaults

/** The iOS app's settings, in the user defaults. */
object Settings {
    private val defaults = NSUserDefaults.standardUserDefaults

    private const val THEME = "theme"
    private const val NOTE_NAMES = "note_names"
    private const val SONG_KEYS = "song_keys"
    private const val SPEED = "speed"
    private const val LEVEL = "level:"

    var themeId: String?
        get() = defaults.stringForKey(THEME)
        set(value) = defaults.setObject(value, THEME)

    var noteNames: Boolean
        get() = defaults.objectForKey(NOTE_NAMES) == null || defaults.boolForKey(NOTE_NAMES)
        set(value) = defaults.setBool(value, NOTE_NAMES)

    /** Only the song's keys on the keyboard, instead of all 88. */
    var songKeys: Boolean
        get() = defaults.boolForKey(SONG_KEYS)
        set(value) = defaults.setBool(value, SONG_KEYS)

    var speed: Float
        get() = defaults.floatForKey(SPEED).takeIf { it > 0f } ?: 1f
        set(value) = defaults.setFloat(value, SPEED)

    /** The difficulty level chosen for a song (by its file), as Android keeps it per song. */
    fun level(song: StoredSong): String? = defaults.stringForKey(LEVEL + song.path.substringAfterLast('/'))

    fun setLevel(song: StoredSong, level: String) = defaults.setObject(level, LEVEL + song.path.substringAfterLast('/'))
}
