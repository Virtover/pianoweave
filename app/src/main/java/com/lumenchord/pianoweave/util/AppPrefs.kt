package com.lumenchord.pianoweave.util

import android.content.Context
import android.content.SharedPreferences

/** The app's main SharedPreferences file and every key stored in it. */
object AppPrefs {
    private const val NAME = "piano_weave_prefs"

    /** The language chosen for the app ("pl"); missing follows the phone. */
    const val LANGUAGE = "language"

    // Identity & auth
    const val USER_ID = "user_id"
    const val GOOGLE_TOKEN = "google_token"
    const val GOOGLE_USER_EMAIL = "google_user_email"
    const val CUSTOM_GOOGLE_CLIENT_ID = "custom_google_client_id"
    const val LAST_BILLED_SERVER_UNAUTHENTICATED = "last_billed_server_unauthenticated"
    /** Google sign-in was offered on the first ever connection to a billed server; it is not offered unasked again. */
    const val HAS_PROMPTED_BILLED_SERVER_SIGN_IN = "has_prompted_billed_server_sign_in"

    // Server
    const val USE_CUSTOM_SERVER = "use_custom_server"
    const val CUSTOM_SERVER_URL = "custom_server_url"
    /** Optional password of the custom server, encrypted (read via [SecretStore]); only ever sent to [CUSTOM_SERVER_URL]. */
    const val CUSTOM_SERVER_PASSWORD = "custom_server_password"
    const val USER_CREDITS = "user_credits"
    /**
     * Subscriptions the server refused for good ("<account tag>:<purchase token>"): another account owns it, or the
     * server doesn't know it. Not sent again for that account on each start, and the user is told only once.
     */
    const val REFUSED_SUBSCRIPTIONS = "refused_subscriptions"
    /**
     * Credit-pack purchases the server refused with 400 (e.g. a product it doesn't sell), as
     * "<server>|<account tag>|<purchase token>": never sent again by recovery.
     */
    const val REFUSED_PURCHASES = "refused_purchases"
    /** Each followed server's last good announcement list, as JSON: {server base URL: [announcements]}. */
    const val ANNOUNCEMENTS_CACHE = "announcements_cache"
    /** Announcement keys ("server id") the user dismissed; dropped once the server stops listing them. */
    const val DISMISSED_ANNOUNCEMENTS = "dismissed_announcements"
    /** Keys of critical, undismissable announcements the user hid anyway: shown as a banner instead. */
    const val HIDDEN_CRITICAL_ANNOUNCEMENTS = "hidden_critical_announcements"
    /** Of those, the ones also moved off the Learn screen: listed at the bottom of Settings. */
    const val ARCHIVED_CRITICAL_ANNOUNCEMENTS = "archived_critical_announcements"

    // Transcription
    const val ACTIVE_JOB_ID = "active_job_id"
    const val ACTIVE_JOB_URL = "active_job_url"
    /** The mode last chosen in the Transcribe choice dialog (TranscriptionMode.apiValue), offered first next time. */
    const val LAST_TRANSCRIPTION_MODE = "last_transcription_mode"
    /** Idempotency-Key of a submission sent without a final answer yet, and what it submitted (PendingSubmissionStore). */
    const val PENDING_SUBMISSION_KEY = "pending_submission_key"
    const val PENDING_SUBMISSION_SOURCE = "pending_submission_source"

    /**
     * Server URLs whose server-info said `piano_levels: true`. Kept so the background worker, which has no view
     * model, knows too whether a piano job may still get its levels after completing (MidiVariants.awaitLateLevels).
     */
    const val PIANO_LEVELS_SERVERS = "piano_levels_servers"

    // Cloud sync
    const val IS_CLOUD_SYNC_ENABLED = "is_cloud_sync_enabled"
    const val HAS_CLOUD_SYNC_ERROR = "has_cloud_sync_error"
    const val CLOUD_SYNC_ERROR = "cloud_sync_error"
    const val HAS_SHOWN_CLOUD_BACKUP_DIALOG = "has_shown_cloud_backup_dialog"
    /** Email of the Google account the local library's cloud links (file ids, pending deletions) belong to. */
    const val CLOUD_LIBRARY_ACCOUNT = "cloud_library_account"
    /** Google client ID the library was last synced with; the Drive app folder belongs to its project. */
    const val CLOUD_LIBRARY_CLIENT_ID = "cloud_library_client_id"
    /** A song's sidecar (sheet music) was stored since the last sync: the next return to the app syncs (SongSidecarSync). */
    const val SONG_SIDECARS_CHANGED = "song_sidecars_changed"
    /** MIDI file names of songs whose edited details have not reached their cloud copy yet. */
    const val PENDING_DETAIL_EDITS = "pending_detail_edits"

    // Legal
    /** The Terms version ([LegalConsent.currentVersion]) the user last agreed to before transcribing. */
    const val ACCEPTED_TERMS_VERSION = "accepted_terms_version"
    /** The newest announced Terms version the user has been told about ("" if none; absent before first launch). */
    const val SEEN_TERMS_CHANGE_NOTICE = "seen_terms_change_notice"
    /** Last fetched Terms versions (effective dates, comma-separated), from docs/terms_versions.json. */
    const val TERMS_VERSIONS = "terms_versions"
    /** The newest announced Privacy Policy version the user has been told about (as [SEEN_TERMS_CHANGE_NOTICE]). */
    const val SEEN_PRIVACY_CHANGE_NOTICE = "seen_privacy_change_notice"
    /** Last fetched Privacy Policy versions (as [TERMS_VERSIONS]). */
    const val PRIVACY_VERSIONS = "privacy_versions"
    /** Set on a new user's first launch until the legal version lists are first fetched: no change notices then. */
    const val LEGAL_NEW_USER = "legal_new_user"

    // UI & playback
    /** The night theme chosen (the dark themes). */
    const val SELECTED_THEME_ID = "selected_theme_id"
    /** The day theme chosen (the light themes), remembered apart so switching back finds it again. */
    const val SELECTED_DAY_THEME_ID = "selected_day_theme_id"
    const val TOP_BAR_SPEED = "top_bar_speed"
    const val IS_STRIKE_OVERLAY_ENABLED = "is_strike_overlay_enabled"
    /** Piano roll: names on the falling notes and on played keys (on by default). */
    const val IS_NOTE_NAMES_ENABLED = "is_note_names_enabled"
    /** Piano roll: the song map instead of the progress bar (off by default; holding the loop button switches it). */
    const val IS_SONG_MAP_ENABLED = "is_song_map_enabled"
    /** Piano roll: sheet music instead of the falling notes (off by default; a sideways swipe on either switches it). */
    const val IS_SHEET_MUSIC_VIEW = "is_sheet_music_view"
    /** Piano roll: what is shown ([com.lumenchord.pianoweave.ui.viewmodel.RollView] name); before it, [IS_SHEET_MUSIC_VIEW] alone. */
    const val ROLL_VIEW = "roll_view"
    /** Chord chart: simple chords (the simple quality, no slash bass) instead of the full ones. */
    const val IS_CHORD_CHART_SIMPLE = "is_chord_chart_simple"
    /** The chord chart editor's unfinished edit: the song file's path, a newline, a ChartDraft line. */
    const val CHART_DRAFT = "chart_draft"
    /** Lyrics under the staff in sheet music, where a song has them (off by default; "show_lyrics_sheet" of test builds is not read). */
    const val SHOW_LYRICS_SHEET = "sheet_lyrics"
    /** Chord chart: a repeated section (or a section's repeats) by its name only, its bars a tap away (off by default). */
    const val CHORDS_FOLD_REPEATS = "chords_fold_repeats"
    /** Chord chart: the chords beside the lyrics in bars, or above them ([com.lumenchord.pianoweave.sheet.ChordPosition] name; beside by default). */
    const val CHORDS_POSITION = "chords_position"
    /** Chord chart: the lyrics, where a song has them (on by default). */
    const val SHOW_LYRICS_CHORDS = "show_lyrics_chords"
    /** Piano roll: which keys are shown ([com.lumenchord.pianoweave.ui.viewmodel.KeyboardRange] name; All by default). */
    const val KEYBOARD_RANGE = "keyboard_range"
    /** Piano roll: the custom range's lowest and highest key (MIDI pitch). */
    const val CUSTOM_RANGE_LOW = "custom_range_low"
    const val CUSTOM_RANGE_HIGH = "custom_range_high"
    /** Whether notes from a connected MIDI keyboard are played through the app's piano sound. */
    const val IS_KEYBOARD_SOUND_ENABLED = "is_keyboard_sound_enabled"
    /** Whether the song being played is also sent to the connected MIDI device (e.g. the website piano on a computer). */
    const val IS_MIDI_OUTPUT_ENABLED = "is_midi_output_enabled"
    /** The MIDI device the user chose to play into the app (MidiDeviceChoice), or "none" for no virtual port. */
    const val MIDI_DEVICE = "midi_device"
    /** Whether the phone exposes itself as a Bluetooth MIDI device for computers. */
    const val IS_BLE_MIDI_ENABLED = "is_ble_midi_enabled"
    /** Address of the Bluetooth MIDI keyboard connected last, reconnected on start; removed on "Disconnect". */
    const val BLUETOOTH_MIDI_LAST_KEYBOARD = "bluetooth_midi_last_keyboard"
    /** The remembered keyboard whose quiet reconnect failed at pairing: not tried by itself again until tapped. */
    const val BLUETOOTH_MIDI_NEEDS_TAP = "bluetooth_midi_needs_tap"
    /** A click on every beat of songs with a beat grid (not in wait mode). */
    const val IS_METRONOME_ENABLED = "is_metronome_enabled"
    /** Whether the metronome stays silent over the beats before the song's first note. */
    const val IS_METRONOME_LEAD_IN_SILENT = "is_metronome_lead_in_silent"
    /** One bar of clicks before playback starts and each time a loop starts over. */
    const val IS_COUNT_IN_ENABLED = "is_count_in_enabled"
    /** Hands-free piano roll control by short spoken words (needs the downloaded voice model). */
    const val IS_VOICE_COMMANDS_ENABLED = "is_voice_commands_enabled"
    /** Whether the "Voice commands on / What can I say?" pill shows after turning the feature on. */
    const val IS_VOICE_COMMANDS_PILL_ENABLED = "is_voice_commands_pill_enabled"
    /** [com.lumenchord.pianoweave.audio.VoiceListeningMode] name: commands alone, or after "Selah". */
    const val VOICE_LISTENING_MODE = "voice_listening_mode"
    /** [com.lumenchord.pianoweave.audio.VoiceMicMode] name: the mic processing for voice commands (debug builds). */
    const val VOICE_MIC_MODE = "voice_mic_mode"
    /** Legacy flag: the hidden verse screen was opened at least once (superseded by [VERSE_OF_LIGHT_OPEN_COUNT]). */
    const val HAS_OPENED_VERSE_OF_LIGHT = "has_opened_verse_of_light"
    /**
     * The official server's last known answer to "does it bill?" (absent: never known). Kept so the Support pill
     * shows while that server can't be reached, as long as it was free when it last answered.
     */
    const val OFFICIAL_SERVER_BILLED = "official_server_billed"
    /** The official server's own support text (server-info support_message); absent: the app's own. */
    const val SUPPORT_MESSAGE = "support_message"
    /**
     * The signed-in account's last known title on the official server, with the account's email (JSON, see
     * [com.lumenchord.pianoweave.billing.RememberedAccountTitle]); shown while that server can't be reached.
     */
    const val ACCOUNT_TITLE = "account_title"
    /** Whether the light themes are in use (only once [IS_LIGHT_THEME_UNLOCKED]). */
    const val IS_LIGHT_THEME = "is_light_theme"
    /**
     * Debug builds: progress ([progress]) kept apart from the Google account and from this device's own, starting
     * empty, so tutorials and hidden things can be tried as a newcomer. Turning it off brings the real progress back.
     */
    const val IGNORE_ACCOUNT_PROGRESS = "ignore_account_progress"
    /** Debug builds: the "official server" is the dev server below (see AppConfig.applyDebugServer); ignored in release builds. */
    /** Debug builds: whether channel-9 (drum) notes of a song are shown and played as piano notes (default false). */
    const val DEBUG_DRUM_NOTES = "debug_drum_notes"
    const val DEBUG_SERVER_ENABLED = "debug_server_enabled"
    const val DEBUG_SERVER_URL = "debug_server_url"
    const val DEBUG_SERVER_NAME = "debug_server_name"
    /** Optional password of the debug dev server, encrypted (read via [SecretStore]); sent to that server alone. */
    const val DEBUG_SERVER_PASSWORD = "debug_server_password"
    /** Debug builds: which pill the Learn header shows ([com.lumenchord.pianoweave.ui.viewmodel.HeaderPillOverride] name). */
    const val DEBUG_HEADER_PILL = "debug_header_pill"
    /** Play version code of the last flexible in-app update the user declined, and when (epoch ms). */
    const val DECLINED_UPDATE_VERSION_CODE = "declined_update_version_code"
    const val DECLINED_UPDATE_AT = "declined_update_at"
    /** Release updates: when the latest release was last asked for (epoch ms), and no request before NOT_BEFORE. */
    const val RELEASE_CHECKED_AT = "release_checked_at"
    const val RELEASE_CHECK_NOT_BEFORE = "release_check_not_before"
    /** Release updates: rate-limit answers in a row, for the growing pause. */
    const val RELEASE_RATE_LIMIT_STRIKES = "release_rate_limit_strikes"
    /** Release updates: the last good answer (JSON) and its ETag, so an unchanged release costs no rate limit. */
    const val RELEASE_JSON = "release_json"
    const val RELEASE_ETAG = "release_etag"
    /** Release updates: the versionCode the user answered "Later" to; it is not offered again, a newer one is. */
    const val RELEASE_LATER_VERSION_CODE = "release_later_version_code"
    /**
     * A developer's background choice: true (the default) the developer look, the cat background, logo and
     * launcher icon; false the regular background and icons.
     */
    const val IS_DEVELOPER_BACKGROUND_ENABLED = "is_developer_background_enabled"
    /** A developer's idle surprises (Maxwell after a minute, fake ads at random moments): true, the default, on. */
    const val IS_DEVELOPER_IDLE_FUN_ENABLED = "is_developer_idle_fun_enabled"
    /** The last developer ads read (JSON) and the server they came from; images are in filesDir/developer_ads. */
    const val DEVELOPER_ADS_JSON = "developer_ads_json"
    const val DEVELOPER_ADS_SERVER = "developer_ads_server"
    /** Whether the launcher should show the developer icon; applied when the app goes to the background. */
    const val WANTS_DEVELOPER_LAUNCHER_ICON = "wants_developer_launcher_icon"
    /** Whether the launcher should show the sunlit icon of the light themes; applied as [WANTS_DEVELOPER_LAUNCHER_ICON]. */
    const val WANTS_LIGHT_LAUNCHER_ICON = "wants_light_launcher_icon"

    fun get(context: Context): SharedPreferences =
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    // Progress: what someone has done or found, kept with their Google account (see AccountProgress), in its own
    // file so it can be merged with the account's copy. Each key also has "<key>@at", when it last changed.
    private const val PROGRESS_NAME = "account_progress"
    /** The debug stand-in for [PROGRESS_NAME] while [IGNORE_ACCOUNT_PROGRESS] is on. */
    private const val IGNORED_PROGRESS_NAME = "account_progress_ignored"
    /** The piano roll walkthrough was opened (or its invite on the stage hidden); the invite is retired. */
    const val HAS_SEEN_PIANO_ROLL_TUTORIAL = "has_seen_piano_roll_tutorial"
    // The piano roll's one-time hints (PianoRollHint): set once shown, or once the thing was found without it
    const val HINT_VOICE_COMMANDS = "hint_voice_commands"
    const val HINT_VOICE_HELP = "hint_voice_help"
    const val HINT_SONG_MAP = "hint_song_map"
    const val HINT_METRONOME = "hint_metronome"
    const val HINT_DIFFICULTY = "hint_difficulty"
    const val HINT_SHEET_SWIPE = "hint_sheet_swipe"
    /** How many times voice commands were turned on in the piano roll: the second time, the "every command" tip. */
    const val VOICE_COMMANDS_ON_COUNT = "voice_commands_on_count"
    /** The walkthrough (copy a link, transcribe, open the piano roll) was finished; the Learn tab's "How it works" path is retired. */
    const val HAS_SEEN_WELCOME_TUTORIAL = "has_seen_welcome_tutorial"
    /** How many times the hidden verse screen was opened; the logo hold gets shorter as it grows. */
    const val VERSE_OF_LIGHT_OPEN_COUNT = "verse_of_light_open_count"
    /** The light themes were found (hold Lamplight in the theme picker), so Settings offers Dark / Light. */
    const val IS_LIGHT_THEME_UNLOCKED = "is_light_theme_unlocked"
    /** When each song was last opened in the piano roll, as JSON {song key: epoch ms} (RecentSongs; merged by song, not "@at"). */
    const val RECENT_SONG_USES = "recent_song_uses"
    /** Suffix of the key holding when a progress value last changed (epoch ms). */
    const val PROGRESS_CHANGED_AT_SUFFIX = "@at"
    /** Beside a progress count: when it was last reset (debug builds), so the reset survives a merge. */
    const val PROGRESS_RESET_AT_SUFFIX = "@reset"
    /** The progress file read and written now: the debug stand-in while [IGNORE_ACCOUNT_PROGRESS] is on. */
    fun progress(context: Context): SharedPreferences = context.getSharedPreferences(
        if (get(context).getBoolean(IGNORE_ACCOUNT_PROGRESS, false)) IGNORED_PROGRESS_NAME else PROGRESS_NAME,
        Context.MODE_PRIVATE
    )

    /** The real progress file, whatever [IGNORE_ACCOUNT_PROGRESS] says (for moving older values into it). */
    fun realProgress(context: Context): SharedPreferences = context.getSharedPreferences(PROGRESS_NAME, Context.MODE_PRIVATE)

    /** Clears the debug stand-in, so the next time it's used it starts as a newcomer again. */
    fun clearIgnoredProgress(context: Context) {
        context.getSharedPreferences(IGNORED_PROGRESS_NAME, Context.MODE_PRIVATE).edit().clear().apply()
    }
}
