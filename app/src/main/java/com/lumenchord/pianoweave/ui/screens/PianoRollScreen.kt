package com.lumenchord.pianoweave.ui.screens

import androidx.activity.compose.BackHandler
import com.lumenchord.pianoweave.ui.theme.Ink
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.lumenchord.pianoweave.midi.Beat
import com.lumenchord.pianoweave.midi.HandChoice
import com.lumenchord.pianoweave.midi.HandSplitter
import com.lumenchord.pianoweave.midi.MidiNoteEvent
import com.lumenchord.pianoweave.midi.SimpleMidiReader
import androidx.compose.ui.platform.LocalContext
import com.lumenchord.pianoweave.midi.withoutDrumsUnless
import com.lumenchord.pianoweave.midi.StoredMidi
import com.lumenchord.pianoweave.ui.screens.pianoroll.*
import com.lumenchord.pianoweave.ui.components.RibbonLoader
import com.lumenchord.pianoweave.ui.theme.DisplayFontFamily
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme
import com.lumenchord.pianoweave.ui.viewmodel.PianoWeaveViewModel
import kotlinx.coroutines.Dispatchers
import com.lumenchord.pianoweave.midi.MidiStorage
import com.lumenchord.pianoweave.midi.MidiVariants
import com.lumenchord.pianoweave.api.isEnsembleKey
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import android.util.Log
import androidx.compose.ui.res.stringResource
import com.lumenchord.pianoweave.R

@Composable
fun PianoRollScreen(
    song: StoredMidi,
    viewModel: PianoWeaveViewModel,
    onBack: () -> Unit
) {
    var allNotes by remember(song) { mutableStateOf<List<MidiNoteEvent>?>(null) }
    // The debug drum switch applies to the open song at once, without reading the file again
    val includeDrums = viewModel.includeDrumNotes
    val noteEvents = remember(allNotes, includeDrums) { allNotes?.let { withoutDrumsUnless(it, includeDrums) } }
    var beats by remember(song) { mutableStateOf<List<Beat>>(emptyList()) }
    var parseError by remember(song) { mutableStateOf<String?>(null) }

    // System back leaves the song like the toolbar's back arrow instead of closing the app. While the
    // UI bars are hidden, the player's own handler (registered later, so it wins) shows them first.
    BackHandler(onBack = onBack)

    // Hands are on the piano, not the screen: keep it awake for as long as the roll is open (also while
    // paused or waiting for a note in wait mode). Cleared on leaving, so other screens sleep normally.
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    // The song's results by name (an ensemble song's difficulty levels); empty for a plain MIDI file
    var variants by remember(song) { mutableStateOf<Map<String, ByteArray>?>(null) }
    val context = LocalContext.current

    LaunchedEffect(song.file.absolutePath) {
        viewModel.isWaitModeEnabled = false
        allNotes = null
        parseError = null
        viewModel.songVariants = emptyList()
        viewModel.selectedVariant = null
        // Every opening starts with both hands
        viewModel.handChoice = HandChoice.BOTH
        try {
            val (found, stored) = withContext(Dispatchers.IO) {
                MidiVariants.read(song.file) to MidiStorage.readSelectedVariant(context, song)
            }
            viewModel.songVariants = found.keys.toList()
            viewModel.selectedVariant = MidiVariants.choose(stored, found.keys.toList(), song.videoUrl.isEnsembleKey)
            variants = found
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.w(TAG, "Couldn't open ${song.file.name}", e)
            parseError = describe(e)
        }
    }

    // Opening the song, and each change of difficulty: the notes are swapped in place, so the playhead stays
    // where it is (within the new length) and the settings dialog stays open
    val variant = viewModel.selectedVariant
    LaunchedEffect(variants, variant) {
        val found = variants ?: return@LaunchedEffect
        suspend fun parse(from: Map<String, ByteArray>) = withContext(Dispatchers.IO) {
            val level = if (from.isEmpty()) null else MidiVariants.choose(variant, from.keys.toList(), song.videoUrl.isEnsembleKey)!!
            val read = if (level == null) SimpleMidiReader.parseSong(song.file) else SimpleMidiReader.parseSong(from.getValue(level).inputStream())
            // The full level's own two tracks are only cut by pitch
            read.copy(notes = HandSplitter.withHands(read, fileKnows = level != MidiVariants.FULL))
        }
        val parsedSong = try {
            parse(found)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            // A file caught while it's being rewritten (a cloud sync, an ensemble's late difficulty levels) reads as
            // damaged: read it again once, a moment later, before saying it can't be played
            Log.w(TAG, "Couldn't read ${song.file.name}, trying again", e)
            delay(600)
            try {
                val again = withContext(Dispatchers.IO) { MidiVariants.read(song.file) }
                if (again.keys != found.keys) {
                    // Its levels changed meanwhile: start over with them (this effect runs again)
                    viewModel.songVariants = again.keys.toList()
                    viewModel.selectedVariant = MidiVariants.choose(viewModel.selectedVariant, again.keys.toList(), song.videoUrl.isEnsembleKey)
                    variants = again
                    return@LaunchedEffect
                }
                parse(again)
            } catch (e2: Exception) {
                // Left for another difficulty meanwhile: that's not a failure
                if (e2 is CancellationException) throw e2
                Log.w(TAG, "Couldn't read ${song.file.name}", e2)
                parseError = describe(e2)
                return@LaunchedEffect
            }
        }
        try {
            val parsed = parsedSong.notes
            val duration = (parsed.maxOfOrNull { it.startMs + it.durationMs } ?: 10_000L) + 5000L
            val previous = allNotes?.let { (it.maxOfOrNull { n -> n.startMs + n.durationMs } ?: 10_000L) + 5000L }
            beats = parsedSong.beats
            allNotes = parsed
            // A loop end left at the old song's end moves to the new one's; a loop set by hand stays
            if (viewModel.loopEndMs == 0L || (previous != null && viewModel.loopEndMs == previous)) {
                viewModel.loopEndMs = duration
            }
            viewModel.loopStartMs = viewModel.loopStartMs.coerceAtMost(duration)
            viewModel.playheadMs = viewModel.playheadMs.coerceIn(0L, duration)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.w(TAG, "Couldn't use the notes of ${song.file.name}", e)
            parseError = describe(e)
        }
    }

    if (parseError != null) {
        MidiErrorScreen(song, parseError!!, onBack)
    } else if (noteEvents == null) {
        MidiLoadingScreen()
    } else {
        ModernPianoPlayerContent(song, noteEvents!!, beats, viewModel, onBack)
    }
}
@Composable
private fun MidiLoadingScreen() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ColorBg),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            RibbonLoader(size = 180.dp)
            Text(
                text = stringResource(R.string.roll_loading),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.Light,
                    letterSpacing = 0.08.em
                ),
                textAlign = TextAlign.Center
            )
        }
    }
}
@Composable
private fun MidiErrorScreen(song: StoredMidi, error: String, onBack: () -> Unit) {
    val appTheme = LocalAppTheme.current
    val ColorBaseline = appTheme.baselineColor
    val ColorTextDim = Color(0xFF8B949E)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ColorBg)
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                tint = ColorBaseline,
                modifier = Modifier.size(72.dp)
            )
            Text(
                text = stringResource(R.string.roll_midi_error_title),
                style = MaterialTheme.typography.headlineSmall,
                color = Ink,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = song.metadata.title,
                color = ColorTextDim,
                textAlign = TextAlign.Center
            )
            // Debug builds say what failed, as it can be hard to catch again
            if (isDebuggableBuild(LocalContext.current)) {
                Text(
                    text = error,
                    color = ColorTextDim,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center
                )
            }
            Button(
                onClick = onBack,
                colors = ButtonDefaults.buttonColors(containerColor = ColorSurface)
            ) {
                Text(stringResource(R.string.roll_return_to_library), textAlign = TextAlign.Center)
            }
        }
    }
}

private const val TAG = "PianoRollScreen"

/** What went wrong, for the error screen's debug line and the log: the kind of failure and its message. */
private fun describe(e: Exception): String =
    e.javaClass.simpleName + (e.message?.takeIf { it.isNotBlank() }?.let { ": $it" } ?: "")
