package com.lumenchord.pianoweave.ios

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.outlined.Piano
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lumenchord.pianoweave.midi.MidiNoteEvent
import com.lumenchord.pianoweave.midi.MidiVariants
import com.lumenchord.pianoweave.midi.SimpleMidiReader
import com.lumenchord.pianoweave.midi.withoutDrumsUnless
import com.lumenchord.pianoweave.playback.SongPlayer
import com.lumenchord.pianoweave.ui.screens.pianoroll.FallingNotesVisualizer
import com.lumenchord.pianoweave.ui.screens.pianoroll.KeyWindow
import com.lumenchord.pianoweave.ui.screens.pianoroll.PianoKeyboardRow
import com.lumenchord.pianoweave.ui.screens.pianoroll.forEachSounding
import com.lumenchord.pianoweave.ui.screens.pianoroll.formatTime
import com.lumenchord.pianoweave.ui.screens.pianoroll.longestNoteMs
import com.lumenchord.pianoweave.ui.screens.pianoroll.songWindow
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme
import com.lumenchord.pianoweave.ui.viewmodel.PIANO_HIGHEST
import com.lumenchord.pianoweave.ui.viewmodel.PIANO_LOWEST
import com.lumenchord.pianoweave.util.nanoTime
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.newSingleThreadContext
import kotlinx.coroutines.withContext

/** The player's own thread: the sound keeps time whatever the main thread is drawing. */
@OptIn(DelicateCoroutinesApi::class, ExperimentalCoroutinesApi::class)
private val playerThread = newSingleThreadContext("Piano Weave player")

/** How often the player's thread sounds what is due. */
private const val STEP_MS = 2L

private val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f)

/** A song read for playing: its notes at the level chosen, and the levels it has. */
private class LoadedSong(val notes: List<MidiNoteEvent>, val levels: List<String>, val level: String?, val isEnsemble: Boolean)

private fun load(song: StoredSong, wanted: String?): LoadedSong {
    val bytes = SongLibrary.read(song) ?: ByteArray(0)
    val variants = MidiVariants.read(bytes)
    val levels = MidiVariants.ordered(variants.keys)
    // A song with its own levels is an ensemble one, or a piano one whose raw is the transcription as played
    val all = SimpleMidiReader.parseSong(bytes).notes
    val isEnsemble = all.any { it.channel != 0 }
    val level = MidiVariants.choose(wanted, levels, isEnsemble)
    val midi = if (level != null) variants[level] ?: bytes else bytes
    // Drums are never shown or heard, as in Android's release builds
    val notes = withoutDrumsUnless(SimpleMidiReader.parseSong(midi).notes, includeDrums = false)
    return LoadedSong(notes, levels, level, isEnsemble)
}

/** The falling notes of [song] over a keyboard, with its sound, speed, levels and a timeline. */
@Composable
fun PlayerScreen(song: StoredSong, onBack: () -> Unit) {
    val theme = LocalAppTheme.current
    var wantedLevel by remember(song.path) { mutableStateOf(Settings.level(song)) }
    val loaded = remember(song.path, wantedLevel) { load(song, wantedLevel) }
    val notes = loaded.notes
    val player = remember { SongPlayer(clock = ::nanoTime) }
    var isPlaying by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(Settings.speed) }
    var noteNames by remember { mutableStateOf(Settings.noteNames) }
    var songKeys by remember { mutableStateOf(Settings.songKeys) }
    // Bumped every frame while playing: what the stage, keys and timeline redraw by
    var frame by remember { mutableLongStateOf(0L) }

    LaunchedEffect(notes) {
        // A new level keeps the place in the song
        val at = player.headAt()
        player.load(notes)
        player.setSpeed(speed)
        if (at > 0) player.seek(at)
        isPlaying = false
        frame++
    }
    DisposableEffect(player) { onDispose { player.pause() } }

    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        withContext(playerThread) {
            while (isActive && player.run.isPlaying) {
                player.step()
                delay(STEP_MS)
            }
        }
        // The song reached its end
        isPlaying = false
        frame++
    }
    LaunchedEffect(isPlaying) {
        while (isPlaying) withFrameNanos { frame = it }
    }

    fun togglePlay() {
        if (isPlaying) {
            player.pause()
            isPlaying = false
        } else {
            IosSynth.ensureRunning()
            player.play()
            isPlaying = true
        }
        frame++
    }

    val duration = player.songDurationMs.takeIf { it > 0 } ?: notes.maxOfOrNull { it.startMs + it.durationMs } ?: 0L
    val keyWindow = remember(notes, songKeys) {
        if (songKeys && notes.isNotEmpty()) songWindow(notes) else KeyWindow(PIANO_LOWEST, PIANO_HIGHEST)
    }
    val longest = remember(notes) { notes.longestNoteMs() }
    // The song's keys held down now, lit on the keyboard
    val sounding by remember(notes) {
        derivedStateOf {
            frame
            val head = player.headAt()
            buildSet { notes.forEachSounding(head, head, longest) { if (it.startMs <= head) add(it.pitch) } }
        }
    }

    BoxWithConstraints(
        Modifier.fillMaxSize().background(theme.palette.background).windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        val landscape = maxWidth > maxHeight
        val isLarge = minOf(maxWidth, maxHeight) > 600.dp
        val keyboardHeight = if (landscape) 72.dp else 92.dp
        Column(Modifier.fillMaxSize()) {
            // The bar: back, title, level, note names, keys shown
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = theme.palette.text)
                }
                Text(
                    song.title,
                    modifier = Modifier.weight(1f),
                    color = theme.palette.text,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (loaded.levels.size > 1) {
                    LevelMenu(loaded) { level ->
                        Settings.setLevel(song, level)
                        wantedLevel = level
                    }
                }
                IconToggleButton(checked = noteNames, onCheckedChange = { noteNames = it; Settings.noteNames = it }) {
                    Icon(Icons.Outlined.Tag, contentDescription = "Note names", tint = if (noteNames) theme.primaryColor else theme.palette.muted)
                }
                IconToggleButton(checked = songKeys, onCheckedChange = { songKeys = it; Settings.songKeys = it }) {
                    Icon(Icons.Outlined.Piano, contentDescription = "Only the song's keys", tint = if (songKeys) theme.primaryColor else theme.palette.muted)
                }
            }

            // The stage: a tap plays or pauses
            Box(
                Modifier.weight(1f).fillMaxWidth().clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { togglePlay() }
                )
            ) {
                FallingNotesVisualizer(
                    events = notes,
                    head = { frame; player.headAt() },
                    start = keyWindow.low,
                    end = keyWindow.high,
                    numWhiteKeys = keyWindow.whiteKeys,
                    showNoteNames = noteNames,
                    isLargeScreen = isLarge
                )
            }
            Box(Modifier.fillMaxWidth().height(keyboardHeight)) {
                PianoKeyboardRow(
                    start = keyWindow.low,
                    end = keyWindow.high,
                    numWhiteKeys = keyWindow.whiteKeys,
                    sustainedPitches = sounding,
                    isInteractive = true,
                    keyboardHeight = keyboardHeight,
                    showNoteNames = noteNames
                )
            }

            // The timeline: play, where the song is, and speed
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledIconButton(
                    onClick = { togglePlay() },
                    modifier = Modifier.size(44.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = theme.primaryColor)
                ) {
                    Icon(
                        if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = theme.palette.background
                    )
                }
                Spacer(Modifier.width(4.dp))
                IconButton(onClick = { player.seek(0); frame++ }) {
                    Icon(Icons.Filled.Replay, contentDescription = "Back to the start", tint = theme.palette.text)
                }
                val head = run { frame; player.headAt() }
                var dragging by remember { mutableStateOf<Float?>(null) }
                Text(formatTime(head), color = theme.palette.muted, style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = dragging ?: if (duration > 0) head.toFloat() / duration else 0f,
                    onValueChange = { dragging = it },
                    onValueChangeFinished = {
                        dragging?.let { player.seek((it * duration).toLong()) }
                        dragging = null
                        frame++
                    },
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    colors = SliderDefaults.colors(
                        thumbColor = theme.primaryColor,
                        activeTrackColor = theme.primaryColor,
                        inactiveTrackColor = theme.palette.muted.copy(alpha = 0.3f)
                    )
                )
                Text(formatTime(duration), color = theme.palette.muted, style = MaterialTheme.typography.labelMedium)
                TextButton(onClick = {
                    speed = SPEEDS[(SPEEDS.indexOf(speed).coerceAtLeast(0) + 1) % SPEEDS.size]
                    player.setSpeed(speed)
                    Settings.speed = speed
                }) {
                    Text(speedLabel(speed), color = theme.primaryColor)
                }
            }
        }
    }
}

/** "0.75×", "1×". */
private fun speedLabel(speed: Float): String {
    val text = if (speed == speed.toInt().toFloat()) speed.toInt().toString() else speed.toString().trimEnd('0')
    return "$text×"
}

@Composable
private fun LevelMenu(loaded: LoadedSong, onChoose: (String) -> Unit) {
    val theme = LocalAppTheme.current
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) {
            Text(
                loaded.level?.let { MidiVariants.label(it, loaded.isEnsemble) } ?: "Level",
                color = theme.primaryColor
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (level in loaded.levels) {
                DropdownMenuItem(
                    text = { Text(MidiVariants.label(level, loaded.isEnsemble)) },
                    onClick = { open = false; onChoose(level) },
                    leadingIcon = if (level == loaded.level) {
                        { Box(Modifier.size(8.dp).clip(CircleShape).background(theme.primaryColor)) }
                    } else null
                )
            }
        }
    }
}
