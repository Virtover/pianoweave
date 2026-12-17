package com.lumenchord.pianoweave.ios

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.ComposeUIViewController
import com.lumenchord.pianoweave.midi.PlayedKeys
import com.lumenchord.pianoweave.ui.theme.AppThemeManager
import com.lumenchord.pianoweave.ui.theme.PianoWeaveTheme
import platform.Foundation.NSURL
import platform.UIKit.UIViewController

/**
 * The iOS app's state on the main thread: the songs, the one open, messages, and the theme. Files opened from other
 * apps arrive through [openFile] (Swift's onOpenURL), possibly before the screen exists.
 */
object IosAppState {
    val songs = mutableStateListOf<StoredSong>()
    var openSong by mutableStateOf<StoredSong?>(null)
    var themeId by mutableStateOf(Settings.themeId)
    val messages = SnackbarHostState()
    internal val pendingMessages = mutableStateListOf<String>()

    /** The Compose screen's controller, which the Files picker is shown from. */
    internal var controller: UIViewController? = null
    private var picker: MidiPicker? = null

    fun refresh() {
        songs.clear()
        songs += SongLibrary.list()
    }

    /** Adds the MIDI files at [urls] to the library; one file alone opens at once. */
    fun importFiles(urls: List<NSURL>) {
        val added = urls.mapNotNull { url ->
            SongLibrary.import(url).onFailure { pendingMessages += it.message ?: "That file couldn't be added" }.getOrNull()
        }
        refresh()
        if (added.size == 1) openSong = songs.firstOrNull { it.path == added.single().path } ?: added.single()
        else if (added.size > 1) pendingMessages += "${added.size} songs added"
    }

    fun pickFiles() {
        val from = controller ?: return
        // The picker holds its delegate weakly: keep it until the next pick
        picker = MidiPicker { importFiles(it) }.also { it.present(from) }
    }

    fun delete(song: StoredSong) {
        if (openSong?.path == song.path) openSong = null
        SongLibrary.delete(song)
        refresh()
    }

    fun setTheme(id: String) {
        themeId = id
        Settings.themeId = id
    }
}

/** The app: the library, and the song open over it. */
@Composable
fun IosApp() {
    val state = IosAppState
    LaunchedEffect(Unit) {
        IosSynth.start()
        state.refresh()
    }
    // Messages from imports, shown one after another
    LaunchedEffect(state.pendingMessages.size) {
        while (state.pendingMessages.isNotEmpty()) {
            val message = state.pendingMessages.removeAt(0)
            state.messages.showSnackbar(message)
        }
    }
    val theme = remember(state.themeId) { AppThemeManager.getTheme(state.themeId, light = false) }
    PianoWeaveTheme(theme) {
        val song = state.openSong
        if (song == null) {
            LibraryScreen(
                songs = state.songs,
                messages = state.messages,
                onOpen = { state.openSong = it },
                onImport = { state.pickFiles() },
                onDelete = { state.delete(it) },
                themeId = theme.id,
                onTheme = { state.setTheme(it) }
            )
        } else {
            PlayerScreen(song = song, onBack = { state.openSong = null })
        }
    }
}

/** The view controller Swift shows: the whole app. */
@Suppress("FunctionName", "unused") // Called from Swift
fun MainViewController(): UIViewController {
    // The shared piano roll lights the on-screen keyboard's keys through PlayedKeys
    PlayedKeys.current = IosKeys
    return ComposeUIViewController { IosApp() }.also { IosAppState.controller = it }
}

/** A MIDI file another app opened Piano Weave with (Files, AirDrop, Mail): added to the library and opened. */
@Suppress("unused") // Called from Swift
fun openFile(url: NSURL) = IosAppState.importFiles(listOf(url))
