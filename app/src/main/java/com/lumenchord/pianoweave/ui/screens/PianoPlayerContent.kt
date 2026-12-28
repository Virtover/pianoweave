package com.lumenchord.pianoweave.ui.screens

import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import com.lumenchord.pianoweave.midi.HandChoice
import com.lumenchord.pianoweave.midi.haveHands
import com.lumenchord.pianoweave.sheet.ChordChartLayout
import com.lumenchord.pianoweave.sheet.Lyrics
import com.lumenchord.pianoweave.sheet.MusicPart
import com.lumenchord.pianoweave.sheet.MusicUpdates
import com.lumenchord.pianoweave.sheet.SheetLyrics
import com.lumenchord.pianoweave.sheet.SongLyricsFetch
import com.lumenchord.pianoweave.ui.screens.pianoroll.MusicNote
import com.lumenchord.pianoweave.ui.screens.pianoroll.MusicOffer
import com.lumenchord.pianoweave.ui.screens.pianoroll.MusicOfferBar
import com.lumenchord.pianoweave.ui.viewmodel.MusicAnswer
import com.lumenchord.pianoweave.ui.viewmodel.chooseMusicImpl
import com.lumenchord.pianoweave.ui.viewmodel.musicUpdatesImpl
import com.lumenchord.pianoweave.ui.viewmodel.seekNewerMusicImpl
import com.lumenchord.pianoweave.util.AppPrefs
import androidx.lifecycle.viewModelScope
import androidx.compose.runtime.mutableStateOf
import com.lumenchord.pianoweave.ui.screens.pianoroll.twoFingerKeys
import com.lumenchord.pianoweave.ui.screens.pianoroll.centredOn
import com.lumenchord.pianoweave.ui.screens.pianoroll.pinched
import com.lumenchord.pianoweave.ui.screens.pianoroll.toSpan
import com.lumenchord.pianoweave.ui.screens.pianoroll.WhiteSpan
import com.lumenchord.pianoweave.ui.screens.pianoroll.songMapBars
import com.lumenchord.pianoweave.ui.screens.pianoroll.noteName
import com.lumenchord.pianoweave.ui.screens.pianoroll.whiteBounded
import com.lumenchord.pianoweave.ui.screens.pianoroll.songWindow
import com.lumenchord.pianoweave.ui.screens.pianoroll.octaveFloor
import com.lumenchord.pianoweave.ui.screens.pianoroll.bestFollowLow
import com.lumenchord.pianoweave.ui.screens.pianoroll.FOLLOW_SPAN
import com.lumenchord.pianoweave.ui.screens.pianoroll.KeyRangeStrip
import com.lumenchord.pianoweave.ui.screens.pianoroll.KeyWindow
import com.lumenchord.pianoweave.ui.viewmodel.PIANO_HIGHEST
import com.lumenchord.pianoweave.ui.viewmodel.PIANO_LOWEST
import com.lumenchord.pianoweave.ui.viewmodel.KeyboardRange
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.platform.LocalConfiguration
import com.lumenchord.pianoweave.ui.components.rememberWindowRoom
import com.lumenchord.pianoweave.ui.theme.Ink
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.ui.geometry.Size
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material.icons.filled.Close
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Warning
import android.Manifest
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumenchord.pianoweave.ui.theme.DisplayFontFamily
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.lumenchord.pianoweave.audio.AcousticNoteDetector
import com.lumenchord.pianoweave.audio.MetronomeClick
import com.lumenchord.pianoweave.audio.PianoPlayer
import com.lumenchord.pianoweave.audio.VoiceCommand
import com.lumenchord.pianoweave.audio.VoiceCommandRecognizer
import com.lumenchord.pianoweave.audio.VoiceModelStore
import com.lumenchord.pianoweave.midi.Beat
import com.lumenchord.pianoweave.midi.MidiInputManager
import com.lumenchord.pianoweave.midi.MidiNoteEvent
import com.lumenchord.pianoweave.midi.RemoteControl
import com.lumenchord.pianoweave.midi.RollSync
import com.lumenchord.pianoweave.ui.viewmodel.PLAYBACK_SPEEDS
import com.lumenchord.pianoweave.midi.StoredMidi
import com.lumenchord.pianoweave.midi.SongVoices
import com.lumenchord.pianoweave.ui.screens.pianoroll.*
import com.lumenchord.pianoweave.ui.components.KeyboardNotices
import com.lumenchord.pianoweave.ui.components.MicPermissionDialog
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme
import com.lumenchord.pianoweave.ui.viewmodel.PianoWeaveViewModel
import com.lumenchord.pianoweave.ui.viewmodel.OpenSongMusic
import com.lumenchord.pianoweave.ui.viewmodel.SheetMusicState
import com.lumenchord.pianoweave.ui.viewmodel.ChartStatus
import com.lumenchord.pianoweave.ui.viewmodel.RollView
import com.lumenchord.pianoweave.ui.viewmodel.editChartImpl
import com.lumenchord.pianoweave.ui.viewmodel.ChartEditState
import com.lumenchord.pianoweave.ui.viewmodel.loadChartEditsImpl
import com.lumenchord.pianoweave.ui.viewmodel.renameSectionImpl
import com.lumenchord.pianoweave.ui.viewmodel.resetChartImpl
import com.lumenchord.pianoweave.ui.viewmodel.undoChartEditImpl
import com.lumenchord.pianoweave.ui.screens.pianoroll.ChartActions
import com.lumenchord.pianoweave.ui.screens.pianoroll.ChordChartPane
import com.lumenchord.pianoweave.ui.viewmodel.VoiceModelState
import com.lumenchord.pianoweave.ui.viewmodel.loadSheetMusicImpl
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import android.os.SystemClock
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.ui.res.stringResource
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.str

@Composable
internal fun ModernPianoPlayerContent(
    song: StoredMidi,
    rawEvents: List<MidiNoteEvent>,
    beats: List<Beat>,
    viewModel: PianoWeaveViewModel,
    onBack: () -> Unit
) {
    var showSettingsDialog by remember { mutableStateOf(false) }
    var settingsPage by rememberSaveable { mutableStateOf(SettingsPage.Main) }
    var scrollToVoiceCommandsReminder by remember { mutableStateOf(false) }
    var pulseVoiceCommandsReminder by remember { mutableStateOf(false) }
    var showVoiceCommandsStatus by remember { mutableStateOf(false) }
    var isUserSeeking by remember { mutableStateOf(false) }

    val startPitch = 21
    val endPitch = 108
    val totalWhiteKeys = remember { (startPitch..endPitch).count { !isPitchBlack(it) } }

    val wholeSong = remember(rawEvents, viewModel.transposeOffset) {
        rawEvents.map { it.copy(pitch = it.pitch + viewModel.transposeOffset) }
    }
    // One hand chosen: the other's notes are not there for anything below (shown, played, waited for, sent on). Only
    // the song's length and its metronome are the whole song's
    val hasHands = remember(rawEvents) { rawEvents.haveHands() }
    val hands = if (hasHands) viewModel.handChoice else HandChoice.BOTH
    val noteEvents = remember(wholeSong, hands) { if (hands == HandChoice.BOTH) wholeSong else wholeSong.filter(hands::shows) }
    // Sorted by start (as read), so what plays or shows near the playhead is found by binary search: the playback
    // loop and the values below run every 10 ms, and a whole-song filter there made long songs stutter
    val longestNoteMs = remember(noteEvents) { noteEvents.longestNoteMs() }

    val context = LocalContext.current
    // Which keys are shown (Settings → Display → Keyboard). Only the drawing changes: wait mode listens to all 88.
    val songKeys = remember(noteEvents) { songWindow(noteEvents) }
    val songPitches = remember(noteEvents) { noteEvents.map { it.pitch }.toSet() }
    val range = viewModel.keyboardRange
    val follows = range == KeyboardRange.Follow
    var followLow by remember { mutableIntStateOf(octaveFloor(songKeys.low).coerceAtLeast(24)) }
    var followHeldUntil by remember { mutableLongStateOf(0L) }
    // Derived: reading the playhead itself here recomposed the whole screen at every step of playback
    val followTick by remember { derivedStateOf { viewModel.playheadMs / 250L } }
    LaunchedEffect(follows, followTick, noteEvents) {
        if (!follows || System.currentTimeMillis() < followHeldUntil) return@LaunchedEffect
        val head = viewModel.playheadMs
        val upcoming = ArrayList<Int>()
        noteEvents.forEachSounding(head, head + 2500L, longestNoteMs) { upcoming += it.pitch }
        followLow = bestFollowLow(upcoming, followLow)
    }
    // While two fingers pinch or slide the keys: the window as it is right now (committed when they lift)
    var pinchSpan by remember { mutableStateOf<WhiteSpan?>(null) }
    var pinchStart by remember { mutableStateOf<WhiteSpan?>(null) }
    val keyWindow = when {
        pinchSpan != null -> pinchSpan!!.toWindow()
        follows -> KeyWindow(followLow, followLow + FOLLOW_SPAN)
        range == KeyboardRange.Song -> songKeys
        range == KeyboardRange.Custom -> whiteBounded(viewModel.customRangeLow, viewModel.customRangeHigh)
        else -> KeyWindow(PIANO_LOWEST, PIANO_HIGHEST)
    }
    val visibleWhiteKeys = keyWindow.whiteKeys
    // Two fingers on the notes or the keys: pinch to show more or fewer keys, slide to move them; kept as Custom
    // (or All 88) when they lift
    val keysPinch = Modifier.twoFingerKeys(
        onStart = { pinchStart = keyWindow.toSpan() },
        onChange = { ratio, pan, focus -> pinchSpan = pinchStart?.pinched(ratio, pan, focus) },
        onEnd = {
            pinchSpan?.toWindow()?.let { window ->
                if (window.isWhole) viewModel.setKeyboardRange(context, KeyboardRange.All)
                else {
                    viewModel.setCustomRange(context, window.low, window.high)
                    viewModel.setKeyboardRange(context, KeyboardRange.Custom)
                }
            }
            pinchSpan = null
            pinchStart = null
        }
    )
    val keyWindowRange = "${noteName(keyWindow.low)}–${noteName(keyWindow.high)}"
    val keyWindowLabel = if (follows) str(R.string.roll_keys_follow, keyWindowRange) else keyWindowRange

    val songDurationMs = remember(wholeSong) {
        (wholeSong.maxOfOrNull { it.startMs + it.durationMs } ?: 10_000L) + 5000L
    }

    LaunchedEffect(songDurationMs) {
        if (viewModel.loopEndMs == 0L) viewModel.loopEndMs = songDurationMs
    }

    var lastTriggeredHeadMs by remember { mutableLongStateOf(-1L) }
    // The beat a count-in is on (1, 2, ...), shown over the stage; 0 when not counting in
    var countInBeat by remember { mutableIntStateOf(0) }
    // Whether playback was already running when the playback loop restarts (speed or wait mode changed):
    // only a fresh press of play counts in
    val playRun = remember { PlayRun() }
    var currentWaitOnsetMs by remember { mutableLongStateOf(-1L) }
    var lastCompletedWaitOnsetMs by remember { mutableLongStateOf(-1L) }
    val waitGate = remember { WaitGate() }

    val chordHits = remember { mutableStateSetOf<Int>() }

    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(Unit) {
        PianoPlayer.initialize(context)
    }

    // The walkthrough opens only when asked for: from the invite on the stage or from Settings. The invite shows
    // whenever the song is paused, on every song, until it's opened or dismissed
    var showTutorial by remember { mutableStateOf(false) }
    val songPath = song.file.absolutePath
    var invites by remember { mutableStateOf(!viewModel.hasSeenPianoRollTutorial(context)) }

    // Keep the song paused while the tutorial is open
    LaunchedEffect(showTutorial) {
        if (showTutorial) viewModel.isPlaying = false
    }

    var showVoiceHelp by remember { mutableStateOf(false) }
    if (showVoiceHelp) {
        VoiceCommandsHelpDialog(viewModel = viewModel, onDismiss = { showVoiceHelp = false })
    }

    // Wait mode turned on with a MIDI keyboard never asked for the microphone, so unplugging the keyboard
    // (or the mic being revoked in settings) asks for it here instead of quietly turning wait mode off
    var showMicPermissionDialog by remember { mutableStateOf(false) }
    val micPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted && AcousticNoteDetector.start(context)) viewModel.isWaitModeEnabled = true
        else if (!granted) showMicPermissionDialog = true
    }
    if (showMicPermissionDialog) {
        MicPermissionDialog(
            reason = stringResource(R.string.roll_mic_reason),
            onDismiss = { showMicPermissionDialog = false },
            icon = Icons.Default.Timer
        )
    }
    val startMicWaitMode = {
        if (viewModel.isWaitModeEnabled && !MidiInputManager.isMidiDeviceConnected() && !AcousticNoteDetector.start(context)) {
            // Off until the request is answered; leaving it on would retry and ask again on every resume
            viewModel.isWaitModeEnabled = false
            if (!AcousticNoteDetector.hasMicrophonePermission(context)) {
                viewModel.isPlaying = false
                PianoPlayer.stopAllNotes()
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    // Re-runs when a MIDI keyboard is plugged in or out, switching wait mode between keyboard and microphone
    DisposableEffect(lifecycleOwner, viewModel.isWaitModeEnabled, MidiInputManager.isConnected) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                startMicWaitMode()
            } else if (event == Lifecycle.Event.ON_PAUSE) {
                AcousticNoteDetector.stop()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        startMicWaitMode()
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            AcousticNoteDetector.targetPitches = emptySet()
            AcousticNoteDetector.stop()
        }
    }

    /**
     * Wait mode's chord at [onsetMs]: notes starting within 30 ms of it, except those of the chord passed last
     * (at [completedOnsetMs], -1 if none). Both windows can hold the same note (one 15 ms after the last chord
     * and 25 ms before this one), and it was then wanted twice: a second press for one note.
     */
    fun waitChordNotes(onsetMs: Long, completedOnsetMs: Long): List<MidiNoteEvent> {
        val chord = ArrayList<MidiNoteEvent>()
        var i = noteEvents.firstStartingAtOrAfter(onsetMs - 30L)
        while (i < noteEvents.size && noteEvents[i].startMs <= onsetMs + 30L) {
            val e = noteEvents[i++]
            if (completedOnsetMs == -1L || e.startMs > completedOnsetMs + 30L) chord += e
        }
        return chord
    }

    // Derived, so the screen recomposes only when the set changes, not at every step of the playhead
    val sustainedPitches by remember(noteEvents) {
        derivedStateOf {
            val waitTargetPitches = if (viewModel.isWaitModeEnabled && currentWaitOnsetMs != -1L) {
                waitChordNotes(currentWaitOnsetMs, lastCompletedWaitOnsetMs).map { it.pitch }.toSet()
            } else {
                emptySet()
            }
            val head = viewModel.playheadMs
            val sounding = HashSet<Int>()
            noteEvents.forEachSounding(head, head, longestNoteMs) { sounding += it.pitch }
            sounding - waitTargetPitches
        }
    }

    LaunchedEffect(sustainedPitches) {
        AcousticNoteDetector.suppressedPitches = emptySet()
    }

    LaunchedEffect(viewModel.isPlaying, isUserSeeking) {
        if (!viewModel.isPlaying || isUserSeeking) PianoPlayer.stopAllNotes()
    }

    // Reset wait state if mode toggles
    LaunchedEffect(viewModel.isWaitModeEnabled) {
        if (!viewModel.isWaitModeEnabled) {
            currentWaitOnsetMs = -1L
            lastCompletedWaitOnsetMs = -1L
            chordHits.clear()
        }
    }

    val nextRequiredOnset by remember(noteEvents) {
        derivedStateOf { noteEvents.getOrNull(noteEvents.firstStartingAtOrAfter(viewModel.playheadMs))?.startMs }
    }

    val notesToStrike = remember(noteEvents, nextRequiredOnset, lastCompletedWaitOnsetMs) {
        val onset = nextRequiredOnset
        if (onset == null) emptySet()
        else waitChordNotes(onset, lastCompletedWaitOnsetMs).map { it.pitch }.toSet()
    }

    // The chord right after (close enough to be carried over, see WaitGate) may be played together with
    // this one, so the microphone listens for its keys as closely as for this chord's
    val notesToStrikeWithNext = remember(noteEvents, nextRequiredOnset, notesToStrike) {
        val nextRequiredOnset = nextRequiredOnset ?: return@remember emptySet()
        val closeNext = noteEvents.getOrNull(noteEvents.firstStartingAtOrAfter(nextRequiredOnset + 31L))?.startMs
            ?.takeIf { it - nextRequiredOnset <= WaitGate.CARRY_OVER_GAP_MS }
            ?: return@remember notesToStrike
        notesToStrike + waitChordNotes(closeNext, nextRequiredOnset).map { it.pitch }
    }

    LaunchedEffect(notesToStrikeWithNext, viewModel.isWaitModeEnabled, viewModel.isPlaying, MidiInputManager.isConnected) {
        AcousticNoteDetector.targetPitches = if (viewModel.isWaitModeEnabled && viewModel.isPlaying) notesToStrikeWithNext else emptySet()
    }

    // While wait mode listens through the microphone, the song itself stays silent: the user plays
    // it on their piano, and the phone's speaker would otherwise be heard by the mic
    val isAcousticWaitMode = viewModel.isWaitModeEnabled && !MidiInputManager.isConnected
    val isSongSoundOn by rememberUpdatedState(!isAcousticWaitMode)

    LaunchedEffect(isAcousticWaitMode) {
        if (isAcousticWaitMode) PianoPlayer.stopAllNotes()
    }

    // Other notes (a hand, a difficulty): the chord waited for may not be among them, so waiting starts afresh
    LaunchedEffect(noteEvents) {
        currentWaitOnsetMs = -1L
        chordHits.clear()
    }

    LaunchedEffect(viewModel.isPlaying, viewModel.speedMultiplier, viewModel.isWaitModeEnabled, noteEvents) {
        if (!viewModel.isPlaying) {
            playRun.isRunning = false
            return@LaunchedEffect
        }
        val isFreshStart = !playRun.isRunning
        playRun.isRunning = true
        // Pausing stopped every note
        if (isFreshStart) playRun.voices.clear()

        // The metronome follows the song's beats; wait mode stops at every chord, so it has none
        val hasMetronome = beats.isNotEmpty() && !viewModel.isWaitModeEnabled
        // One bar counted in before playing from [fromMs]. With the metronome on it's heard, and starts from
        // the beat at (or just before) [fromMs], moving the playhead back to it, so the clicks lead straight
        // into a beat; with it off, it's only counted on screen and playback starts where it was
        // Without the metronome (or beats) it's a plain countdown instead: 3, 2, 1, a second each, on screen
        // The playback position for the click scheduler below; null while it isn't moving (counting in)
        val clock = AtomicReference<PlaybackClock?>(null)
        suspend fun countIn(fromMs: Long) {
            if (viewModel.isWaitModeEnabled || !viewModel.isCountInEnabled) return
            clock.set(null)
            val isHeard = hasMetronome && viewModel.isMetronomeEnabled
            val startMs = if (isHeard) beatAtOrBefore(beats, fromMs)?.timeMs ?: fromMs else fromMs
            viewModel.playheadMs = startMs
            val plan = (if (isHeard) countInFor(beats, startMs) else null)
                ?: CountIn(clicks = COUNTDOWN_SECONDS, beatMs = 1000L)
            val beatNanos =
                if (!isHeard) plan.beatMs * 1_000_000L
                else (plan.beatMs * 1_000_000.0 / viewModel.speedMultiplier).toLong()
            val startNanos = System.nanoTime()
            // Waits in short steps so turning count-in off mid-count starts playback at once; false if it was
            suspend fun waitUntil(nanos: Long): Boolean {
                while (viewModel.isCountInEnabled) {
                    val left = (nanos - System.nanoTime()) / 1_000_000L
                    if (left <= 0) return true
                    delay(left.coerceAtMost(20L))
                }
                return false
            }
            try {
                for (click in 0 until plan.clicks) {
                    if (!waitUntil(startNanos + click * beatNanos)) return
                    // The beat of the bar this click stands for, so the count runs into the bar where it starts
                    val beatOfBar = plan.beatOfBar(click)
                    countInBeat = if (isHeard) beatOfBar + 1 else plan.clicks - click
                    if (isHeard) MetronomeClick.play(isBarStart = beatOfBar == 0)
                }
                waitUntil(startNanos + plan.clicks * beatNanos)
            } finally {
                countInBeat = 0
            }
        }

        // Play at the end starts the song over; otherwise it stopped again at once and seemed broken
        if (!(viewModel.isLoopingEnabled && viewModel.loopEndMs > viewModel.loopStartMs) && viewModel.playheadMs >= songDurationMs) {
            viewModel.playheadMs = 0L
        }
        if (isFreshStart) countIn(viewModel.playheadMs)

        // Each pitch the song sounds gets its note off once no note of it sounds any more: ended (or jumped past
        // by wait mode) and not held by its channel's sustain pedal
        val songVoices = playRun.voices
        fun songNoteOn(note: MidiNoteEvent) {
            PianoPlayer.noteOn(note.pitch, note.velocity)
            MidiInputManager.sendNoteOn(note.pitch, note.velocity)
            songVoices.started(note.pitch)
        }
        fun releaseEndedNotes() {
            songVoices.releaseEnded(noteEvents, viewModel.playheadMs) { pitch ->
                // A key the user holds (keyboard or on screen) shares the channel; cutting it would silence them
                if (pitch !in MidiInputManager.pressedKeys && !MidiInputManager.isSustaining(pitch)) PianoPlayer.noteOff(pitch)
                MidiInputManager.sendNoteOff(pitch)
            }
        }

        if (isSongSoundOn) {
            val head = viewModel.playheadMs
            // In wait mode a chord starting at the playhead is the user's to play (it sounds once they do), so only
            // notes already held from before it sound now; played here, the first chord of the song was given away
            val resumed = noteEvents.filter {
                head >= it.startMs && head < (it.startMs + it.durationMs) &&
                        !(viewModel.isWaitModeEnabled && it.startMs > head - 31L)
            }
            resumed.forEach(::songNoteOn)
        }

        lastTriggeredHeadMs = viewModel.playheadMs
        var lastTime = System.nanoTime()
        // Song time not yet added to the whole-millisecond playhead; dropping it every step made playback
        // run behind the clock (about half a millisecond per 10 ms step)
        var carryMs = 0.0

        // The clicks run on their own thread from the playback clock: each beat a short way ahead is waited
        // for and played at its own time, instead of on the next pass of this loop (up to a step late)
        val clickJob = if (!hasMetronome) null else launch(Dispatchers.Default) {
            val scheduler = ClickScheduler(
                beats,
                clickFromMs = if (viewModel.isMetronomeLeadInSilent) firstClickMs(wholeSong) ?: Long.MIN_VALUE else Long.MIN_VALUE
            )
            while (isActive) {
                val now = System.nanoTime()
                val current = clock.get()
                if (current == null || !viewModel.isMetronomeEnabled) {
                    scheduler.reset()
                    delay(CLICK_POLL_MS)
                    continue
                }
                for (beat in scheduler.due(current.headAt(now).toLong(), (CLICK_LOOKAHEAD_MS * current.speed).toLong())) {
                    // Read again just before playing: a seek, loop wrap or stop since then drops the click
                    var dueClock = clock.get() ?: break
                    val waitMs = (dueClock.nanosAt(beat.timeMs) - System.nanoTime()) / 1_000_000L
                    if (waitMs > 0) delay(waitMs)
                    dueClock = clock.get() ?: break
                    val lateMs = (System.nanoTime() - dueClock.nanosAt(beat.timeMs)) / 1_000_000L
                    if (lateMs in -CLICK_POLL_MS..CLICK_MAX_LATE_MS) MetronomeClick.play(isBarStart = beat.isBarStart)
                }
                delay(CLICK_POLL_MS)
            }
        }

        while (viewModel.isPlaying) {
            val now = System.nanoTime()
            carryMs += (now - lastTime) / 1_000_000.0 * viewModel.speedMultiplier
            lastTime = now
            val stepMs = carryMs.toLong()
            carryMs -= stepMs

            val targetNext = viewModel.playheadMs + stepMs

            if (viewModel.isWaitModeEnabled) {
                // The playhead went back (seek, drag, reset, loop wrap): chords at or after it must be
                // played again, and an interrupted wait restarts its timing
                if (lastCompletedWaitOnsetMs != -1L && viewModel.playheadMs <= lastCompletedWaitOnsetMs) {
                    lastCompletedWaitOnsetMs = -1L
                }
                if (currentWaitOnsetMs != -1L && viewModel.playheadMs < currentWaitOnsetMs) {
                    currentWaitOnsetMs = -1L
                }
                // Seeks elsewhere (drag, double tap, reset, voice) clear these two; the gate follows them
                if (currentWaitOnsetMs == -1L) waitGate.restartWait()
                if (lastCompletedWaitOnsetMs == -1L) waitGate.clearCarry()

                var upcoming: Long? = null
                var u = noteEvents.firstStartingAtOrAfter(viewModel.playheadMs)
                while (u < noteEvents.size && noteEvents[u].startMs <= targetNext) {
                    val onset = noteEvents[u++].startMs
                    // -1 is "no chord done yet", not a time: as one, it hid every note of the song's
                    // first 30 ms, so playing from the start skipped the first chord
                    if (lastCompletedWaitOnsetMs == -1L || abs(onset - lastCompletedWaitOnsetMs) > 30L) { upcoming = onset; break }
                }

                if (upcoming != null) {
                    val chordNotes = waitChordNotes(upcoming, lastCompletedWaitOnsetMs)
                    val required = chordNotes.filter { it.pitch in startPitch..endPitch }.map { it.pitch }.toSet()
                    val gate = waitGate.check(
                        chordOnsetMs = upcoming,
                        required = required,
                        now = System.currentTimeMillis(),
                        lastPressAt = { MidiInputManager.lastPressTimestamps[it] ?: 0L },
                        consumedAt = { MidiInputManager.consumedPressTimestamps[it] ?: 0L }
                    )
                    currentWaitOnsetMs = upcoming

                    if (gate.passed || gate.hits != chordHits.toSet()) {
                        Log.d("WaitGate", "onset=$upcoming required=$required hits=${gate.hits} passed=${gate.passed}")
                    }
                    chordHits.clear()
                    chordHits.addAll(gate.hits)

                    if (!gate.passed && required.isNotEmpty()) {
                        gate.expired.forEach(MidiInputManager::simulateExternalNoteOff)
                        viewModel.playheadMs = upcoming
                        playRun.still()
                        releaseEndedNotes()
                        delay(10)
                        continue
                    } else {
                        required.forEach { p ->
                            MidiInputManager.consumedPressTimestamps[p] = MidiInputManager.lastPressTimestamps[p] ?: 0L
                        }
                        // The jump below skips the trigger pass, so the rest of the song at this point
                        // (other hand, keys off screen) sounds here. The keys just played are left out:
                        // the keyboard, or its sound through the app, already plays them
                        if (isSongSoundOn) {
                            chordNotes.filter { it.pitch !in required }.forEach(::songNoteOn)
                        }
                        lastCompletedWaitOnsetMs = upcoming
                        currentWaitOnsetMs = -1L
                        chordHits.clear()
                        // Just past this chord's notes (within 30 ms); a note starting later, even 31 ms,
                        // is the next chord's, so it must not be jumped over (it was, at +35)
                        viewModel.playheadMs = upcoming + 31L
                        lastTriggeredHeadMs = upcoming + 31L
                    }
                }
            }

            val next = targetNext
            if (isSongSoundOn && abs(next - lastTriggeredHeadMs) < 500L) {
                var t = noteEvents.firstStartingAtOrAfter(lastTriggeredHeadMs + 1L)
                while (t < noteEvents.size && noteEvents[t].startMs <= next) songNoteOn(noteEvents[t++])
            }
            lastTriggeredHeadMs = next

            // A loop ending at or before its start (set that way in the loop settings) can't play: it
            // jumped back every frame, restarting its notes, so it counts as no loop
            val isLooping = viewModel.isLoopingEnabled && viewModel.loopEndMs > viewModel.loopStartMs
            if (isLooping && next >= viewModel.loopEndMs) {
                viewModel.playheadMs = viewModel.loopStartMs
                lastTriggeredHeadMs = viewModel.loopStartMs
                PianoPlayer.stopAllNotes()
                songVoices.clear()
                countIn(viewModel.loopStartMs)
                // The count-in may have moved it back to a beat
                val restartMs = viewModel.playheadMs
                lastTriggeredHeadMs = restartMs
                lastTime = System.nanoTime()
                carryMs = 0.0
                val loopNotes = noteEvents.filter { restartMs >= it.startMs && restartMs < (it.startMs + it.durationMs) }
                if (isSongSoundOn) loopNotes.forEach(::songNoteOn)
            } else if (!isLooping && next >= songDurationMs) {
                viewModel.playheadMs = songDurationMs
                viewModel.isPlaying = false
            } else {
                if (viewModel.playheadMs < next) {
                    viewModel.playheadMs = next
                }
            }
            releaseEndedNotes()
            // Where the song is now, for the clicks; in wait mode it stands still at chords, so none
            clock.set(if (hasMetronome && viewModel.isPlaying) PlaybackClock(viewModel.playheadMs + carryMs, lastTime, viewModel.speedMultiplier) else null)
            if (viewModel.isPlaying) playRun.stepped(viewModel.playheadMs, carryMs, lastTime) else playRun.still()
            delay(10)
        }
        playRun.still()
        clickJob?.cancel()
    }

    val isWaitingAtBaseline = viewModel.isPlaying && viewModel.isWaitModeEnabled && currentWaitOnsetMs != -1L

    // Mirrors the roll to a connected computer: the song's notes ahead of time and where playback is, so a
    // page there can show them falling, and stop with wait mode (see RollSync)
    val isWaitingNow by rememberUpdatedState(isWaitingAtBaseline)

    LaunchedEffect(noteEvents) {
        RollSync.startSong(noteEvents)
        try {
            while (isActive) {
                RollSync.tick(viewModel.playheadMs, viewModel.isPlaying, isWaitingNow, viewModel.isWaitModeEnabled, viewModel.speedMultiplier)
                delay(50)
            }
        } finally {
            RollSync.endSong()
        }
    }

    // ...and the page can drive the roll back: play / pause, wait mode, speed, and scrolling through the
    // song (see RemoteControl)
    val remoteSongLengthMs by rememberUpdatedState(songDurationMs)
    LaunchedEffect(Unit) {
        RemoteControl.commands.collect { command ->
            when (command) {
                is RemoteControl.Command.Play -> {
                    if (!command.on) PianoPlayer.stopAllNotes()
                    viewModel.isPlaying = command.on
                }
                is RemoteControl.Command.WaitMode -> when {
                    !command.on -> {
                        AcousticNoteDetector.stop()
                        viewModel.isWaitModeEnabled = false
                    }
                    // The computer that sent this plays into the app, so wait mode can hear the notes;
                    // without it, it would need the microphone, which can't be asked for from afar
                    MidiInputManager.isMidiDeviceConnected() -> viewModel.isWaitModeEnabled = true
                }
                is RemoteControl.Command.Speed -> {
                    val speed = PLAYBACK_SPEEDS.minBy { abs(it - command.speed) }
                    if (speed != viewModel.speedMultiplier) viewModel.selectPlaybackSpeed(context, speed)
                }
                is RemoteControl.Command.Seek -> {
                    // A scroll on the page is a drag on the roll here: it stops, and the song moves
                    viewModel.isPlaying = false
                    PianoPlayer.stopAllNotes()
                    currentWaitOnsetMs = -1L
                    lastCompletedWaitOnsetMs = -1L
                    chordHits.clear()
                    val newHead = (viewModel.playheadMs + command.deltaMs).coerceIn(0L, remoteSongLengthMs)
                    viewModel.playheadMs = newHead
                    lastTriggeredHeadMs = newHead
                }
            }
        }
    }
    val waitTargetPitches = if (isWaitingAtBaseline) notesToStrike else emptySet()
    // Where the stage is drawn, read only while drawing: the playhead moved on to this frame (see PlayRun.headAt)
    val stageHead: () -> Long = remember(playRun) {
        { playRun.headAt(viewModel.playheadMs, System.nanoTime(), viewModel.speedMultiplier, viewModel.isPlaying) }
    }
    var seekInfo by remember { mutableStateOf<SeekInfo?>(null) }
    var isUiHidden by remember { mutableStateOf(false) }
    // Where the button that hides and shows the bars was dragged to, from where it starts (elsewhere over the chords)
    val rollButtonOffset = remember { mutableStateOf(Offset.Zero) }
    val chartButtonOffset = remember { mutableStateOf(Offset.Zero) }
    val safeArea = WindowInsets.safeDrawing.asPaddingValues()
    val chartBar = remember { ChartBar() }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    // Sheet music or the chord chart in place of the falling notes (a setting, which a sideways swipe on any of them
    // moves along), of the difficulty shown: made by the server the first time (mostly ahead, for the whole library),
    // then kept on the device. A failure only shows its message there; the falling notes are a swipe away and keep working.
    val rollView = viewModel.rollView
    // Either is read, not played on keys: neither shows the keyboard
    val isSheetView = rollView != RollView.FALLING_NOTES
    // Song time scrolled through by hand on the falling notes this open, both ways: what offers the swipe's tip
    val manualScrollMs = remember(songPath) { mutableLongStateOf(0L) }
    val sheetVariant = viewModel.selectedVariant
    var sheetState by remember(song.file.absolutePath, sheetVariant) { mutableStateOf<SheetMusicState?>(null) }
    var sheetAttempt by remember(song.file.absolutePath, sheetVariant) { mutableIntStateOf(0) }
    LaunchedEffect(rollView, song.file.absolutePath, sheetVariant, sheetAttempt) {
        if (!isSheetView) return@LaunchedEffect
        // The chord view asks again for a chart that sheet music kept from before charts lacks; the sheet view never
        val needChart = rollView == RollView.CHORDS
        val shown = sheetState
        if (shown is SheetMusicState.Ready && (!needChart || shown.chart is ChartStatus.Found || shown.chart == ChartStatus.None)) return@LaunchedEffect
        // Sheet music already shown stays while its chart is asked for
        if (shown !is SheetMusicState.Ready) sheetState = SheetMusicState.Loading
        else if (shown.chart is ChartStatus.Failed) sheetState = shown.copy(chart = ChartStatus.Unchecked)
        sheetState = viewModel.loadSheetMusicImpl(context, song, sheetVariant, needChart)
    }
    // Newer versions of the music in view, asked of the server quietly; and the choice of one, from here or (by a sync)
    // from another device. Never under the editor's hands
    var musicUpdates by remember(song.file.absolutePath, sheetVariant) { mutableStateOf(MusicUpdates.NONE) }
    var musicNote by remember(song.file.absolutePath, sheetVariant) { mutableStateOf<Pair<MusicNote, Set<MusicPart>>?>(null) }
    var isEditingChart by remember(songPath) { mutableStateOf(false) }
    val isMusicShown = isSheetView && sheetState is SheetMusicState.Ready
    suspend fun reloadMusic() {
        val old = sheetState as? SheetMusicState.Ready ?: return
        val new = viewModel.loadSheetMusicImpl(context, song, sheetVariant, rollView == RollView.CHORDS)
        android.util.Log.i("MusicVersions", "Open song: shown ${old.version}, now ${(new as? SheetMusicState.Ready)?.version}")
        if (new is SheetMusicState.Ready && new.version != old.version) sheetState = new
    }
    LaunchedEffect(isMusicShown, isEditingChart, song.file.absolutePath, sheetVariant, viewModel.songs, viewModel.sidecarsTaken) {
        if (!isMusicShown || isEditingChart) return@LaunchedEffect
        reloadMusic()
        musicUpdates = viewModel.musicUpdatesImpl(context, song, sheetVariant)
    }
    LaunchedEffect(isMusicShown, song.file.absolutePath, sheetVariant, viewModel.sheetRevisions) {
        if (!isMusicShown) return@LaunchedEffect
        // The screen's own first
        delay(1_500)
        var tries = 0
        while (true) {
            val wait = viewModel.seekNewerMusicImpl(context, song, sheetVariant, tries++) ?: break
            delay(wait)
        }
        if (!isEditingChart) reloadMusic()
        musicUpdates = viewModel.musicUpdatesImpl(context, song, sheetVariant)
    }
    val answerMusic: (MusicAnswer, Set<MusicPart>) -> Unit = { answer, parts ->
        viewModel.viewModelScope.launch {
            val isKept = viewModel.chooseMusicImpl(context, song, sheetVariant, answer, parts)
            if (isKept) reloadMusic()
            musicUpdates = viewModel.musicUpdatesImpl(context, song, sheetVariant)
            musicNote = (if (!isKept) MusicNote.FAILED else when (answer) {
                MusicAnswer.UPDATE -> MusicNote.UPDATED
                MusicAnswer.KEEP -> MusicNote.KEPT
                MusicAnswer.UNDO -> MusicNote.UNDONE
            }) to parts
        }
    }
    // What the user made of the chart (sections, chord edits): read again after every library refresh, which a sync
    // that brought another device's ends with
    var chartEdits by remember(songPath) { mutableStateOf(ChartEditState.NONE) }
    // The chord chart's editor: playback paused while it is open, and no swipe to another view from under it
    LaunchedEffect(rollView) { if (rollView != RollView.CHORDS) isEditingChart = false }
    // What was typed in the editor and not kept when the chart last left the screen, for this song (one at a time)
    val chartDraft = remember(songPath) {
        AppPrefs.get(context).getString(AppPrefs.CHART_DRAFT, null)?.split('\n', limit = 2)
            ?.takeIf { it.size == 2 && it[0] == songPath }?.get(1)
    }
    LaunchedEffect(songPath, viewModel.songs, viewModel.sidecarsTaken, isSheetView) {
        if (isSheetView) chartEdits = viewModel.loadChartEditsImpl(context, song)
    }
    // A song whose lyrics fetch didn't finish as it was downloaded is asked once more, when its music is opened
    LaunchedEffect(songPath, isSheetView) {
        if (isSheetView && SongLyricsFetch.retryIfPending(context, song.file)) chartEdits = viewModel.loadChartEditsImpl(context, song)
    }
    // The lyrics as shown: the user's own, else the captions'
    val songLyricLines = remember(chartEdits) { Lyrics.shown(chartEdits.captions, chartEdits.edits.lyrics) }
    // The hand not practised, in the song's key, as the sheet is made
    val otherHand = remember(rawEvents, hands) { if (hands == HandChoice.BOTH) emptyList() else rawEvents.filterNot(hands::shows) }
    // Placed on the sheet music shown, and how well: what Settings say beside the lyrics' switch
    val sheetScore = (sheetState as? SheetMusicState.Ready)?.score
    val sheetLyrics = remember(sheetScore, songLyricLines) { if (sheetScore == null || songLyricLines.isEmpty()) null else SheetLyrics.of(sheetScore, songLyricLines) }
    DisposableEffect(sheetLyrics) {
        viewModel.isSheetLyricsApproximate = sheetLyrics?.isMatched == false
        onDispose { viewModel.isSheetLyricsApproximate = false }
    }
    // What the settings offer for this song
    val songMusic = remember(sheetState, chartEdits, songLyricLines.isNotEmpty(), musicUpdates) {
        val ready = sheetState as? SheetMusicState.Ready ?: return@remember null
        val chart = (ready.chart as? ChartStatus.Found)?.chart
        OpenSongMusic(
            hasLyrics = songLyricLines.isNotEmpty(),
            isMetered = chart?.metered != false,
            hasRepeats = chart == null || ChordChartLayout.shown(ready.score, chart, chartEdits.edits.layout, chartEdits.edits.chords, emptyList()).first.hasRepeats,
            updates = musicUpdates,
            answer = answerMusic
        )
    }
    DisposableEffect(songMusic) {
        viewModel.openSongMusic = songMusic
        onDispose { viewModel.openSongMusic = null }
    }

    // One-time hints, each answering something just done (only changes count, not how the song opened)
    val hints = remember(songPath) {
        PianoRollHints(context, viewModel) { hint ->
            when {
                showSettingsDialog || showTutorial || showVoiceHelp -> "a dialog"
                countInBeat > 0 -> "the count-in"
                isWaitingNow -> "wait mode waiting"
                // The swipe's tip points from the notes, there in full screen too; the others at the hidden bars
                isUiHidden && hint != PianoRollHint.SHEET_SWIPE -> "full screen"
                else -> null
            }
        }
    }
    LaunchedEffect(hints.current) {
        if (hints.current == null) return@LaunchedEffect
        delay(HINT_SHOWN_MILLIS)
        hints.dismiss()
    }
    // "Voice commands on / What can I say?": it shares the strip under the toolbar with the tips, and a tip is
    // one-time, so the pill gives way to one and stays away
    LaunchedEffect(hints, viewModel.isVoiceCommandsEnabled, viewModel.voiceModelState, viewModel.isVoiceCommandsPillEnabled) {
        showVoiceCommandsStatus = false
        if (!viewModel.isVoiceCommandsEnabled || !viewModel.isVoiceCommandsPillEnabled ||
            viewModel.voiceModelState != VoiceModelState.READY || hints.current != null
        ) return@LaunchedEffect
        showVoiceCommandsStatus = true
        withTimeoutOrNull(3000) { snapshotFlow { hints.current }.first { it != null } }
        showVoiceCommandsStatus = false
    }
    val currentBeatsForHints by rememberUpdatedState(beats)
    // Until when a change counts as made by a voice command (set as one is applied): those never prompt a tip
    val voiceActsUntil = remember { longArrayOf(0L) }
    fun byVoice() = SystemClock.uptimeMillis() < voiceActsUntil[0]
    // Pauses by tapping the notes, this open: the second says hands keep leaving the keys
    val tapPauses = remember(songPath) { intArrayOf(0) }
    LaunchedEffect(hints) {
        launch {
            var previous = viewModel.speedMultiplier
            snapshotFlow { viewModel.speedMultiplier }.drop(1).collect { speed ->
                val slower = speed < previous
                previous = speed
                if (byVoice()) return@collect
                // Slowing a song down says it's hard: an easier level, where the song has one
                if (slower && speed < 1f && viewModel.songVariants.size >= 2 && hints.offer(PianoRollHint.DIFFICULTY)) return@collect
                if (speed != 1f && currentBeatsForHints.isNotEmpty() && !viewModel.isWaitModeEnabled && !viewModel.isMetronomeEnabled) {
                    hints.offer(PianoRollHint.METRONOME)
                }
            }
        }
        launch {
            snapshotFlow { viewModel.isLoopingEnabled }.drop(1).collect { on ->
                if (on && !byVoice() && !viewModel.isSongMapEnabled) hints.offer(PianoRollHint.SONG_MAP)
            }
        }
        // Playing is back to practice: a tip still showing steps aside
        launch { snapshotFlow { viewModel.isPlaying }.drop(1).collect { playing -> if (playing) hints.dismiss() } }
        // A tip about the other view is gone once the view changes
        launch { snapshotFlow { viewModel.rollView }.drop(1).collect { hints.dismiss() } }
        // The falling notes scrolled through by hand, a good way: looking for a place in the music, which sheet music
        // shows at a glance, a swipe away. Offered once the hand rests, so the tip isn't missed mid-drag
        launch {
            snapshotFlow { manualScrollMs.longValue }.collectLatest { scrolled ->
                if (scrolled < SHEET_SWIPE_HINT_AFTER_SCROLL_MS || viewModel.rollView != RollView.FALLING_NOTES || !viewModel.supportsSheetMusic) return@collectLatest
                delay(SHEET_SWIPE_HINT_REST_MS)
                hints.offer(PianoRollHint.SHEET_SWIPE)
            }
        }
        launch {
            snapshotFlow { viewModel.isVoiceCommandsEnabled }.drop(1).collect { on ->
                if (!on) return@collect
                // The whole list of commands, a hold of the mic away: on turning them on a second time
                val timesOn = viewModel.countVoiceCommandsTurnedOn(context)
                if (isDebuggableBuild(context)) android.util.Log.d("PianoRollHints", "Voice commands turned on, time $timesOn")
                if (timesOn >= 2) hints.offer(PianoRollHint.VOICE_HELP)
            }
        }
        // Found without a tip
    }
    /** A tap on the notes or keys: plays or pauses, and the second pause this way offers voice commands instead. */
    fun tapPlayPause() {
        viewModel.isPlaying = !viewModel.isPlaying
        if (viewModel.isPlaying) return
        tapPauses[0]++
        if (tapPauses[0] >= 2 && !viewModel.isVoiceCommandsEnabled) hints.offer(PianoRollHint.VOICE_COMMANDS)
    }

    KeyboardNotices(snackbarHostState)

    // A voice model download that fails while practicing says so (the toolbar mic alone is easy to miss)
    var lastVoiceModelState by remember { mutableStateOf(viewModel.voiceModelState) }
    LaunchedEffect(viewModel.voiceModelState) {
        val failedNow = lastVoiceModelState == VoiceModelState.DOWNLOADING && viewModel.voiceModelState == VoiceModelState.FAILED
        lastVoiceModelState = viewModel.voiceModelState
        if (!failedNow || !viewModel.isVoiceCommandsEnabled) return@LaunchedEffect
        snackbarHostState.currentSnackbarData?.dismiss()
        val result = snackbarHostState.showSnackbar(
            message = voiceModelProblemText(VoiceModelState.FAILED, viewModel.voiceModelError),
            actionLabel = str(R.string.common_retry),
            duration = SnackbarDuration.Long
        )
        if (result == SnackbarResult.ActionPerformed) viewModel.downloadVoiceModel(context)
    }

    BackHandler(enabled = isUiHidden) {
        isUiHidden = false
    }

    // The controller outlives a change of song's beats (it's remembered once), so it reads the latest
    val currentBeats by rememberUpdatedState(beats)
    // The tempo (as heard, so at the chosen speed) and meter for the toolbar; derived, so the toolbar only
    // recomposes when they change, not every frame with the playhead
    val beatInfo by remember(beats) { derivedStateOf { beatInfoAt(beats, viewModel.playheadMs) } }
    val isTempoUnstable = remember(beats) { isTempoUnstable(beats) }
    val currentIsTempoUnstable by rememberUpdatedState(isTempoUnstable)
    // Voice commands listen while the screen is in the foreground (the recognizer frees its model on pause)
    val voiceController = remember {
        VoiceCommandController(
            viewModel,
            isFullscreen = { isUiHidden },
            setFullscreen = { isUiHidden = it },
            hasBeats = { currentBeats.isNotEmpty() },
            isTempoUnstable = { currentIsTempoUnstable }
        )
    }
    val isVoiceActive = viewModel.isVoiceCommandsEnabled && viewModel.voiceModelState == VoiceModelState.READY
    // The note of what a command did shows where the toolbar's tips do, and answers something just done: a tip goes
    LaunchedEffect(voiceController.feedback) {
        if (voiceController.feedback != null) hints.dismiss()
    }

    // Wait mode stops at every chord, so a steady click can't go with it (and the mic would hear it):
    // turning wait mode on, however it's done, turns the metronome off and says so
    LaunchedEffect(viewModel.isWaitModeEnabled) {
        if (viewModel.isWaitModeEnabled && viewModel.isMetronomeEnabled) {
            viewModel.setMetronomeEnabled(context, false)
            if (beats.isNotEmpty()) voiceController.showNote(str(R.string.roll_metronome_off_for_wait), Icons.Default.MusicNote)
        }
    }
    // A metronome left on from another song gives no "Metronome on" note, so an unstable tempo is said as
    // the song opens instead; once per song (the saved key keeps a rotation from saying it again)
    var tempoWarnedFor by rememberSaveable { mutableStateOf<Int?>(null) }
    LaunchedEffect(beats) {
        val key = beats.hashCode()
        if (key == tempoWarnedFor) return@LaunchedEffect
        tempoWarnedFor = key
        if (isTempoUnstable && viewModel.isMetronomeEnabled && !viewModel.isWaitModeEnabled) {
            // After the screen has opened, so it isn't missed in the transition
            delay(600)
            voiceController.showNote(str(R.string.roll_metronome_on_unstable), Icons.Default.Warning)
        }
    }
    DisposableEffect(lifecycleOwner, isVoiceActive) {
        if (!isVoiceActive) return@DisposableEffect onDispose { }
        val modelDir = VoiceModelStore.modelDir(context)
        // addObserver replays ON_RESUME when already resumed, which starts listening here
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) VoiceCommandRecognizer.start(context, modelDir)
            else if (event == Lifecycle.Event.ON_PAUSE) VoiceCommandRecognizer.stop()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            VoiceCommandRecognizer.stop()
        }
    }

    // A jump by voice resets the wait and sound state like the timeline's own seeks
    fun afterVoiceJump() {
        PianoPlayer.stopAllNotes()
        lastTriggeredHeadMs = viewModel.playheadMs
        currentWaitOnsetMs = -1L
        lastCompletedWaitOnsetMs = -1L
        chordHits.clear()
    }

    LaunchedEffect(viewModel.voiceListeningMode) {
        VoiceCommandRecognizer.listeningMode = viewModel.voiceListeningMode
    }

    val currentSongDurationMs by rememberUpdatedState(songDurationMs)
    LaunchedEffect(Unit) {
        VoiceCommandRecognizer.commands.collect { commands ->
            // Dialogs keep the song paused; a command there would start it behind them
            if (showTutorial || showSettingsDialog) return@collect
            voiceActsUntil[0] = SystemClock.uptimeMillis() + 1500
            if (voiceController.apply(context, commands, currentSongDurationMs)) afterVoiceJump()
        }
    }
    LaunchedEffect(Unit) {
        VoiceCommandRecognizer.woke.collect {
            if (!showTutorial && !showSettingsDialog) voiceController.showWoke()
        }
    }
    // Debug builds show what a missed command sounded like, to tune recognition on real rooms
    if (isDebuggableBuild(context)) {
        LaunchedEffect(Unit) {
            VoiceCommandRecognizer.unmatched.collect { heard ->
                if (!showTutorial && !showSettingsDialog) voiceController.showUnmatched(heard)
            }
        }
    }

    // Taller with the bars hidden; the count-in also uses it to sit in the middle of notes and keys together.
    // A tablet has height to spare, so its keys get closer to a real key's proportions and are easier to hit.
    val windowRoom = rememberWindowRoom()
    val isLargeWindow = windowRoom.isLarge
    // A phone in portrait: the footer's back-to-start moves onto the elapsed time
    val isCompactFooter = !windowRoom.isLandscape && !isLargeWindow
    val songBars = remember(noteEvents, beats, songDurationMs) { songMapBars(noteEvents, beats, songDurationMs) }
    // In full screen the keys give the strip under them (shown when only part of the keyboard is) some of the room
    // they gained, so the stage stays as tall as without it
    val stripTakesRoom = isUiHidden && !keyWindow.isWhole
    val keyboardHeight = when {
        isLargeWindow -> if (isUiHidden) (if (stripTakesRoom) 108.dp else 120.dp) else 104.dp
        else -> if (isUiHidden) (if (stripTakesRoom) 88.dp else 100.dp) else 70.dp
    }

    val toolbarInvite = remember {
        ToolbarInvite(
            onOpen = {
                viewModel.isPlaying = false
                showTutorial = true
            },
            onHide = {
                invites = false
                viewModel.setPianoRollTutorialSeen(context, true)
                coroutineScope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    val result = snackbarHostState.showSnackbar(
                        message = str(R.string.roll_how_hidden),
                        actionLabel = str(R.string.roll_undo),
                        duration = SnackbarDuration.Short
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.setPianoRollTutorialSeen(context, false)
                        invites = true
                    }
                }
            }
        )
    }

    // The walkthrough's invite, while paused, on every song, until its words are tapped (the walkthrough finished or
    // skipped) or its close mark
    // A tip has the floor for its few seconds (one thing to read at a time); the invite comes back after
    val showInvite = invites && !showTutorial && !viewModel.isPlaying && hints.current == null
    // As the toolbar decides it, so exactly one of the two places shows the invite
    val isPortraitScreen = LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT

    // What shows for a moment under the toolbar: clear of it, a pill of its own in portrait and over the chords
    val underToolbar = when {
        isUiHidden -> 12.dp
        isPortraitScreen || rollView == RollView.CHORDS -> 70.dp
        else -> 58.dp
    }

    // Holding the speed button
    val toggleMetronome: () -> Unit = {
        when {
            beats.isEmpty() ->
                voiceController.showNote(str(R.string.roll_metronome_no_beats), Icons.Default.MusicNote)
            viewModel.isWaitModeEnabled && !viewModel.isMetronomeEnabled ->
                voiceController.showNote(str(R.string.roll_metronome_no_wait), Icons.Default.MusicNote)
            else -> {
                val on = !viewModel.isMetronomeEnabled
                viewModel.setMetronomeEnabled(context, on)
                voiceController.showNote(
                    when {
                        !on -> str(R.string.roll_metronome_off)
                        isTempoUnstable -> str(R.string.roll_metronome_on_unstable)
                        else -> str(R.string.roll_metronome_on)
                    },
                    if (on && isTempoUnstable) Icons.Default.Warning else Icons.Default.MusicNote
                )
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ColorBg)
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
                // A sideways swipe, on the notes, the sheet or the chords: leftwards the next view, rightwards the one
                // before, round (the setting, kept for every song)
                .pointerInput(isEditingChart) {
                    if (!isEditingChart) detectSideSwipe { leftwards ->
                        viewModel.setRollView(context, if (leftwards) viewModel.rollView.next else viewModel.rollView.previous)
                    }
                }
                // Two fingers: pinch to show more or fewer keys, slide to move them (kept as Custom, or All 88)
                // Not over the sheet music, which shows no keys
                .then(if (isSheetView) Modifier else keysPinch)
                .onSizeChanged { containerSize = it }
                // The sheet music takes its own taps and drags (a drag scrolls it rather than seeking)
                .then(if (isSheetView) Modifier else Modifier.pointerInput(songDurationMs, isUiHidden) {
                    val scale = 0.25f
                    val maxDist = 35.dp.toPx()
                    detectPianoRollGestures(
                        maxDistance = maxDist,
                        onTap = { tapPlayPause() },
                        onDoubleTap = { offset ->
                            // Double tap on falling notes section turns on / off UI bars visibility
                            isUiHidden = !isUiHidden

                            /*
                             * PREVIOUS MECHANIC (Moving back/forward 5s on double tap):
                             * Preserved below for reference/restoration:
                             *
                             * val isLeft = offset.x < size.width / 2f
                             * PianoPlayer.stopAllNotes()
                             * currentWaitOnsetMs = -1L
                             * lastCompletedWaitOnsetMs = -1L
                             * chordHits.clear()
                             * viewModel.playheadMs = calculateSeekPosition(
                             *     currentMs = viewModel.playheadMs,
                             *     deltaMs = if (isLeft) -5000L else 5000L,
                             *     songDurationMs = songDurationMs,
                             *     isLoopingEnabled = viewModel.isLoopingEnabled,
                             *     loopStartMs = viewModel.loopStartMs,
                             *     loopEndMs = viewModel.loopEndMs
                             * )
                             * seekInfo = SeekInfo(if (isLeft) SeekDirection.BACKWARD else SeekDirection.FORWARD)
                             */
                        },
                        onDragStart = {
                            viewModel.isPlaying = false
                            PianoPlayer.stopAllNotes()
                            currentWaitOnsetMs = -1L
                            chordHits.clear()
                        },
                        onVerticalDrag = { dy ->
                            val deltaMs = (dy / scale).toLong()
                            manualScrollMs.longValue += abs(deltaMs)
                            val newHead = (viewModel.playheadMs + deltaMs).coerceIn(0L, songDurationMs)
                            viewModel.playheadMs = newHead
                            lastTriggeredHeadMs = newHead
                        }
                    )
                })
        ) {
            // A newer version of the music in view: said in a line of its own, which the music makes room for
            var offerHeight by remember { mutableIntStateOf(0) }
            val offerRoom = if (isMusicShown && !isEditingChart) with(LocalDensity.current) { offerHeight.toDp() } else 0.dp
            if (rollView == RollView.CHORDS) {
                ChordChartPane(
                    state = sheetState,
                    editState = chartEdits,
                    editing = isEditingChart,
                    savedDraft = chartDraft,
                    onEditingChange = { on ->
                        if (on) {
                            viewModel.isPlaying = false
                            PianoPlayer.stopAllNotes()
                        }
                        isEditingChart = on
                    },
                    headMs = { viewModel.playheadMs },
                    isPlaying = viewModel.isPlaying,
                    transposeOffset = viewModel.transposeOffset,
                    simple = viewModel.isChordChartSimple,
                    position = viewModel.chordPosition,
                    foldRepeats = viewModel.isChordChartFoldingRepeats,
                    showLyrics = viewModel.showLyricsInChords,
                    // The edit bar stands in the toolbar's place, in full screen too (which is back once it is done)
                    topPadding = (if (isUiHidden && !isEditingChart) maxOf(8.dp, safeArea.calculateTopPadding()) else 64.dp) + offerRoom,
                    showHeader = !isUiHidden,
                    bar = chartBar,
                    actions = remember(song, viewModel, musicUpdates) {
                        ChartActions(
                            onShowLyrics = { viewModel.setShowLyrics(context, RollView.CHORDS, true) },
                            onFoldRepeats = { viewModel.setChordChartFoldingRepeats(context, it) },
                            onRename = { chart, units, section, label, wholeGroup ->
                                viewModel.viewModelScope.launch { chartEdits = viewModel.renameSectionImpl(context, song, chart, units, section, label, wholeGroup) }
                            },
                            onEdit = { what, onKept, change ->
                                viewModel.viewModelScope.launch {
                                    chartEdits = viewModel.editChartImpl(context, song, what, change)
                                    onKept(chartEdits)
                                }
                            },
                            onReset = { sections, chords, lyrics ->
                                viewModel.viewModelScope.launch { chartEdits = viewModel.resetChartImpl(context, song, sections, chords, lyrics) }
                            },
                            onUndo = { only -> viewModel.viewModelScope.launch { chartEdits = viewModel.undoChartEditImpl(context, song, redo = false, only) } },
                            onRedo = { viewModel.viewModelScope.launch { chartEdits = viewModel.undoChartEditImpl(context, song, redo = true) } },
                            // Written at once (commit), as the app may be closed next
                            onDraft = { line ->
                                val prefs = AppPrefs.get(context)
                                val ours = prefs.getString(AppPrefs.CHART_DRAFT, null)?.startsWith(songPath + "\n") == true
                                if (line != null) prefs.edit().putString(AppPrefs.CHART_DRAFT, songPath + "\n" + line).commit()
                                else if (ours) prefs.edit().remove(AppPrefs.CHART_DRAFT).commit()
                            },
                            onRefresh = if (MusicPart.CHART in musicUpdates.available) { { answerMusic(MusicAnswer.UPDATE, setOf(MusicPart.CHART)) } } else null,
                            onPrevious = if (MusicPart.CHART in musicUpdates.undoable) { { answerMusic(MusicAnswer.UNDO, setOf(MusicPart.CHART)) } } else null
                        )
                    },
                    onRetry = { sheetAttempt++ },
                    onSeek = { ms ->
                        PianoPlayer.stopAllNotes()
                        viewModel.playheadMs = ms.coerceIn(0L, songDurationMs)
                        lastTriggeredHeadMs = viewModel.playheadMs
                        currentWaitOnsetMs = -1L
                        chordHits.clear()
                    },
                    onTap = { tapPlayPause() },
                    onDoubleTap = { isUiHidden = !isUiHidden }
                )
            } else if (isSheetView) {
                SheetMusicPane(
                    state = sheetState,
                    headMs = viewModel.playheadMs,
                    isPlaying = viewModel.isPlaying,
                    waitOnsetMs = if (isWaitingAtBaseline) currentWaitOnsetMs else -1L,
                    waitPitches = waitTargetPitches,
                    pressedPitches = chordHits,
                    transposeOffset = viewModel.transposeOffset,
                    topPadding = (if (isUiHidden) 8.dp else 64.dp) + offerRoom,
                    otherHand = otherHand,
                    lyrics = sheetLyrics.takeIf { viewModel.showLyricsInSheet },
                    onRetry = { sheetAttempt++ },
                    // Scrolled to another bar while paused: playing starts there, as dragging the notes does
                    onSeek = { ms ->
                        PianoPlayer.stopAllNotes()
                        viewModel.playheadMs = ms.coerceIn(0L, songDurationMs)
                        lastTriggeredHeadMs = viewModel.playheadMs
                        currentWaitOnsetMs = -1L
                        chordHits.clear()
                    },
                    onTap = { tapPlayPause() },
                    onDoubleTap = { isUiHidden = !isUiHidden }
                )
            } else {
                FallingNotesVisualizer(
                    events = noteEvents,
                    beats = beats,
                    head = stageHead,
                    start = keyWindow.low,
                    end = keyWindow.high,
                    numWhiteKeys = visibleWhiteKeys,
                    showNoteNames = viewModel.isNoteNamesEnabled,
                    isLargeScreen = isLargeWindow,
                    waitTargetPitches = waitTargetPitches,
                    satisfiedPitches = emptySet()
                )
            }
            if (isMusicShown && !isEditingChart) MusicOfferBar(
                offer = MusicOffer(musicUpdates, musicNote?.first, musicNote?.second.orEmpty()),
                part = if (rollView == RollView.CHORDS) MusicPart.CHART else MusicPart.SCORE,
                isPlaying = viewModel.isPlaying,
                isCovered = showSettingsDialog,
                onAnswer = answerMusic,
                onNoteDone = { musicNote = null },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .padding(top = if (isUiHidden) maxOf(8.dp, safeArea.calculateTopPadding()) else 64.dp)
                    .onSizeChanged { offerHeight = it.height }
            )
            // Where the swipe's tip points from: the notes themselves, under the toolbar (in the hints' reach, like the
            // toolbar's anchors: outside it the tip was marked shown but never drawn)
            CompositionLocalProvider(LocalPianoRollHints provides hints) {
                Box(Modifier.align(Alignment.TopCenter).padding(top = if (isUiHidden) 24.dp else 96.dp).size(1.dp)) {
                    HintAnchor(PianoRollHint.SHEET_SWIPE, below = true, glow = false)
                }
            }

            // The count, with a way to turn count-in off right where it's noticed; both only while counting
            var shownCountInBeat by remember { mutableIntStateOf(1) }
            LaunchedEffect(countInBeat) { if (countInBeat > 0) shownCountInBeat = countInBeat }
            // Qualified: inside the screen's Column, the bare name resolves to the Column-scoped overload
            androidx.compose.animation.AnimatedVisibility(
                visible = countInBeat > 0,
                // With the bars shown, nudged down toward the keyboard below the notes; in full screen, in the
                // middle of the notes
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset(y = if (isUiHidden) 0.dp else keyboardHeight * 0.33f),
                enter = fadeIn(tween(150)),
                exit = fadeOut(tween(200))
            ) {
                val accent = LocalAppTheme.current.primaryColor
                // The number on its own, centred, with a small ✕ at its top-right that looks like the
                // toolbar's round buttons (dark tile, faint edge, accent icon), so it plainly turns the
                // count-in off. The box is padded the same on both sides, which keeps the number in the
                // middle and the ✕ inside the box (taps outside a parent's bounds don't reach its children)
                Box(modifier = Modifier.padding(horizontal = 32.dp)) {
                    Text(
                        text = (if (countInBeat > 0) countInBeat else shownCountInBeat).toString(),
                        color = accent.copy(alpha = 0.85f),
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 72.sp
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 34.dp, y = 2.dp)
                            // A full-size touch target around the small circle
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable(onClickLabel = stringResource(R.string.roll_countin_turn_off), role = Role.Button) {
                                // Stops here instead of playing on: the count was the lead-in, and after closing
                                // it the user starts again when ready (with no count now)
                                viewModel.isPlaying = false
                                viewModel.setCountInEnabled(context, false)
                                // Like hiding the note banner: a snackbar says where it's brought back, with Undo
                                coroutineScope.launch {
                                    snackbarHostState.currentSnackbarData?.dismiss()
                                    val result = snackbarHostState.showSnackbar(
                                        message = if (viewModel.isVoiceCommandsEnabled) str(R.string.roll_countin_off_voice, "count") else str(R.string.roll_countin_off),
                                        actionLabel = str(R.string.roll_undo),
                                        duration = SnackbarDuration.Short
                                    )
                                    if (result == SnackbarResult.ActionPerformed) {
                                        viewModel.setCountInEnabled(context, true)
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        // Just a faint ✕, with no button around it: there when looked for, without inviting a
                        // tap or pulling the eye from the count
                        Icon(
                            Icons.Default.Close,
                            contentDescription = stringResource(R.string.roll_countin_turn_off),
                            tint = Ink.copy(alpha = 0.22f),
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }

            // Portrait: the invite as one quiet line on the stage under the toolbar (the title keeps its place)
            androidx.compose.animation.AnimatedVisibility(
                // Never over the chords, which start right under the toolbar
                // (nor under a voice pill, which has the same place for its few seconds)
                visible = showInvite && (isPortraitScreen || isUiHidden) && rollView != RollView.CHORDS &&
                    !showVoiceCommandsStatus && voiceController.feedback == null,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    // Its × stays clear of the hide button, also where the line is long
                    .padding(end = 58.dp, top = if (isUiHidden) 16.dp else 70.dp),
                enter = fadeIn(tween(400)),
                exit = fadeOut(tween(250))
            ) {
                PianoRollInvite(toolbarInvite, onStage = true)
            }

            // (the chord chart's edit bar takes its place)
            if (!isUiHidden && !isEditingChart) CompositionLocalProvider(LocalPianoRollHints provides hints) {
                ModernToolbar(
                    viewModel = viewModel,
                    onBack = onBack,
                    isReading = rollView == RollView.CHORDS,
                    chart = chartBar.takeIf { rollView == RollView.CHORDS },
                    onHide = { isUiHidden = true },
                    // Landscape: the invite in the title's place while paused; the title is back while the song plays
                    invite = if (showInvite && !isPortraitScreen) toolbarInvite else null,
                    onSetClick = {
                        viewModel.isPlaying = false
                        // From the chords straight to what decides how they look
                        if (rollView == RollView.CHORDS) settingsPage = SettingsPage.KeysAndNotes
                        showSettingsDialog = true
                    },
                    metronome = SpeedChipMetronome(
                        isOn = beats.isNotEmpty() && viewModel.isMetronomeEnabled,
                        label = beatInfo?.let { stringResource(R.string.roll_bpm_meter, (it.bpm * viewModel.speedMultiplier).roundToInt(), it.meter) },
                        onToggle = toggleMetronome,
                        pulse = {
                            // Bright on each beat, fading over 200 ms of real time; dim while paused
                            val beat = beatAtOrBefore(beats, viewModel.playheadMs)
                            if (beat == null || !viewModel.isPlaying) 0f
                            else (1f - (viewModel.playheadMs - beat.timeMs) / viewModel.speedMultiplier / 200f).coerceIn(0f, 1f)
                        }
                    )
                )
            }

            if (isWaitingAtBaseline && waitTargetPitches.isNotEmpty() && viewModel.isStrikeOverlayEnabled) {
                WaitModeOverlay(
                    notes = waitTargetPitches,
                    isUiHidden = isUiHidden,
                    onDismiss = {
                        viewModel.setStrikeOverlayEnabled(context, false)
                        coroutineScope.launch {
                            snackbarHostState.currentSnackbarData?.dismiss()
                            val result = snackbarHostState.showSnackbar(
                                message = str(R.string.roll_banner_hidden),
                                actionLabel = str(R.string.roll_undo),
                                duration = SnackbarDuration.Short
                            )
                            if (result == SnackbarResult.ActionPerformed) {
                                viewModel.setStrikeOverlayEnabled(context, true)
                            }
                        }
                    }
                )
            }

            SeekIndicatorOverlay(seekInfo)

            androidx.compose.animation.AnimatedVisibility(
                visible = showVoiceCommandsStatus,
                enter = fadeIn(tween(160)),
                exit = fadeOut(tween(200)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = underToolbar)
            ) {
                VoiceFeedbackChip(
                    feedback = VoiceFeedback(VoiceCommand.UNDO, stringResource(R.string.roll_voice_on), canUndo = false),
                    onUndo = { if (voiceController.undoLast(context)) afterVoiceJump() },
                    modifier = Modifier,
                    linkText = stringResource(R.string.roll_voice_what_can_i_say),
                    onOpenHelp = { showVoiceHelp = true },
                    onOpenSettings = {
                        settingsPage = SettingsPage.VoiceCommands
                        scrollToVoiceCommandsReminder = true
                        pulseVoiceCommandsReminder = false
                        showSettingsDialog = true
                    },
                    compactLinkOnly = true
                )
            }

            VoiceFeedbackChip(
                feedback = voiceController.feedback,
                onUndo = { if (voiceController.undoLast(context)) afterVoiceJump() },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = underToolbar)
            )

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = ColorSurface,
                    contentColor = Ink,
                    actionColor = LocalAppTheme.current.primaryColor
                )
            }

            // Over the chord chart it starts in the bottom corner: at the top stand the chart's first line and its pencil.
            // Not while editing, when the edit bar must stay
            if (rollView == RollView.CHORDS) {
                // (on a wide screen the bar has the way into full screen, this the way out)
                if (!isEditingChart && (isPortraitScreen || isUiHidden)) DraggableVisibilityButton(
                    isUiHidden = isUiHidden,
                    onToggleVisibility = { isUiHidden = !isUiHidden },
                    containerSize = containerSize,
                    offset = chartButtonOffset,
                    margin = 12.dp,
                    fromBottom = true,
                    // The chart's pencil: in the corner in full screen, else at the end of the chart's first line
                    keepClear = if (isUiHidden) DpSize(58.dp + safeArea.calculateEndPadding(LocalLayoutDirection.current), 52.dp + maxOf(8.dp, safeArea.calculateTopPadding())) else if (isSongbookWide()) DpSize(94.dp, 126.dp) else DpSize(58.dp, 114.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.End + WindowInsetsSides.Bottom))
                        .padding(end = 12.dp, bottom = 12.dp)
                )
            } else DraggableVisibilityButton(
                isUiHidden = isUiHidden,
                onToggleVisibility = { isUiHidden = !isUiHidden },
                containerSize = containerSize,
                offset = rollButtonOffset,
                margin = underToolbar,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 12.dp, top = underToolbar)
            )
        }


        // Sheet music is read, not matched to keys: the notes take the keyboard's room too
        if (!isSheetView) Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(keyboardHeight)
                // On the keys too, except while wait mode waits for a chord to be played on them
                .then(if (isWaitingAtBaseline) Modifier else keysPinch)
                .then(
                    if (!viewModel.isWaitModeEnabled) {
                        Modifier.pointerInput(Unit) {
                            val maxDist = 35.dp.toPx()
                            detectTapAndDoubleTap(
                                maxDistance = maxDist,
                                onTap = { tapPlayPause() },
                                onDoubleTap = { offset ->
                                    val isLeft = offset.x < size.width / 2f
                                    PianoPlayer.stopAllNotes()
                                    currentWaitOnsetMs = -1L
                                    lastCompletedWaitOnsetMs = -1L
                                    chordHits.clear()
                                    viewModel.playheadMs = calculateSeekPosition(
                                        currentMs = viewModel.playheadMs,
                                        deltaMs = if (isLeft) -5000L else 5000L,
                                        songDurationMs = songDurationMs,
                                        isLoopingEnabled = viewModel.isLoopingEnabled,
                                        loopStartMs = viewModel.loopStartMs,
                                        loopEndMs = viewModel.loopEndMs
                                    )
                                    seekInfo = SeekInfo(if (isLeft) SeekDirection.BACKWARD else SeekDirection.FORWARD)
                                }
                            )
                        }
                    } else Modifier
                )
        ) {
            PianoKeyboardRow(
                start = keyWindow.low,
                end = keyWindow.high,
                numWhiteKeys = visibleWhiteKeys,
                showNoteNames = viewModel.isNoteNamesEnabled,
                sustainedPitches = sustainedPitches,
                waitTargetPitches = waitTargetPitches,
                satisfiedPitches = emptySet(),
                isInteractive = isWaitingAtBaseline,
                keyboardHeight = keyboardHeight
            )
        }

        // Only part of the keyboard shown: the whole of it in miniature, the window marked, tap to move there.
        // In full screen too: it is how the keys are moved without the bars.
        if (!keyWindow.isWhole && !isSheetView) {
            KeyRangeStrip(
                window = keyWindow,
                songPitches = songPitches,
                label = keyWindowLabel,
                onPick = { pitch ->
                    // Moves the keys shown there, keeping their width and the keyboard's mode
                    if (follows) {
                        followLow = octaveFloor(pitch - FOLLOW_SPAN / 2).coerceIn(24, PIANO_HIGHEST - FOLLOW_SPAN)
                        // Kept there a while before following the music again
                        followHeldUntil = System.currentTimeMillis() + 5000L
                    } else {
                        val moved = keyWindow.centredOn(pitch)
                        viewModel.setCustomRange(context, moved.low, moved.high)
                        if (range != KeyboardRange.Custom) viewModel.setKeyboardRange(context, KeyboardRange.Custom)
                    }
                }
            )
        }

        // Editing the chord chart, nothing plays: its panel is at the foot instead
        if (!isUiHidden && !isEditingChart) CompositionLocalProvider(LocalPianoRollHints provides hints) {
            MediaTimelineFooter(
                viewModel = viewModel,
                dur = songDurationMs,
                songBars = songBars,
                isCompact = isCompactFooter,
                hands = if (hasHands) hands else null,
                onHands = { viewModel.handChoice = it },
                onSeekState = { isUserSeeking = it },
                onResetHead = {
                    viewModel.playheadMs = if (viewModel.isLoopingEnabled) viewModel.loopStartMs else 0L
                    lastTriggeredHeadMs = viewModel.playheadMs
                    currentWaitOnsetMs = -1L
                    chordHits.clear()
                    PianoPlayer.stopAllNotes()
                }
            )
        }
    }

    if (showSettingsDialog) {
        SettingsDialog(
            viewModel = viewModel,
            song = song,
            songDurationMs = songDurationMs,
            hasBeats = beats.isNotEmpty(),
            hasHands = hasHands,
            isTempoUnstable = isTempoUnstable,
            initialPage = settingsPage,
            scrollToVoiceCommandsReminder = scrollToVoiceCommandsReminder,
            pulseVoiceCommandsReminder = pulseVoiceCommandsReminder,
            onVoiceCommandsReminderScrolled = {
                scrollToVoiceCommandsReminder = false
                pulseVoiceCommandsReminder = true
            },
            onVoiceCommandsReminderPulseDone = { pulseVoiceCommandsReminder = false },
            onOpenTutorial = {
                showSettingsDialog = false
                settingsPage = SettingsPage.Main
                scrollToVoiceCommandsReminder = false
                pulseVoiceCommandsReminder = false
                showTutorial = true
            },
            onDismiss = {
                showSettingsDialog = false
                settingsPage = SettingsPage.Main
                scrollToVoiceCommandsReminder = false
                pulseVoiceCommandsReminder = false
            }
        )
    }

    if (showTutorial) {
        PianoRollTutorialDialog(
            onDismiss = { exit ->
                showTutorial = false
                // "Later" on its first step: the invite stays for another time
                if (exit == TutorialExit.Later) return@PianoRollTutorialDialog
                // Otherwise it was opened on purpose (only its link opens it), so skipping counts too: the invite never
                // comes back, and the first time says where the walkthrough lives from now on
                if (invites) {
                    coroutineScope.launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar(
                            message = str(R.string.roll_how_in_settings),
                            duration = SnackbarDuration.Short
                        )
                    }
                }
                viewModel.setPianoRollTutorialSeen(context, true)
                invites = false
            }
        )
    }
}
@Composable
private fun DraggableVisibilityButton(
    isUiHidden: Boolean,
    onToggleVisibility: () -> Unit,
    containerSize: IntSize,
    offset: MutableState<Offset>,
    /** Its start's distance from the top, or with [fromBottom] from the bottom. */
    margin: Dp,
    modifier: Modifier = Modifier,
    fromBottom: Boolean = false,
    /** A corner at the top right it stays out of, wherever it is dragged. */
    keepClear: DpSize = DpSize.Zero
) {
    var buttonOffset by offset
    val viewConfiguration = LocalViewConfiguration.current
    val density = LocalDensity.current
    val touchSlop = viewConfiguration.touchSlop

    /** [wanted] kept on the screen, and out of the corner it leaves clear: also as the bars come and go, or the screen turns. */
    fun placed(wanted: Offset): Offset = with(density) {
        if (containerSize == IntSize.Zero) return wanted
        val size = 38.dp.toPx()
        val marginEndPx = 12.dp.toPx()
        val marginPx = margin.toPx()
        val travel = (containerSize.height - size - marginPx).coerceAtLeast(0f)
        val x = wanted.x.coerceIn(-(containerSize.width - size - marginEndPx).coerceAtLeast(0f), marginEndPx)
        var y = if (fromBottom) wanted.y.coerceIn(-travel, marginPx) else wanted.y.coerceIn(-marginPx, travel)
        if (marginEndPx - x < keepClear.width.toPx()) {
            val top = if (fromBottom) travel + y else marginPx + y
            if (top < keepClear.height.toPx()) y += keepClear.height.toPx() - top
        }
        Offset(x, y)
    }

    Box(
        modifier = modifier
            .offset { placed(buttonOffset).let { IntOffset(it.x.roundToInt(), it.y.roundToInt()) } }
            .size(38.dp)
            .background(Color.Black.copy(alpha = 0.5f), CircleShape)
            .border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape)
            .pointerInput(containerSize, margin, keepClear) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    var totalDrag = 0f
                    val pointerId = down.id

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                        if (!change.pressed) {
                            if (totalDrag < touchSlop) {
                                onToggleVisibility()
                            }
                            change.consume()
                            break
                        }
                        val dragDelta = change.positionChange()
                        if (dragDelta != Offset.Zero) {
                            totalDrag += dragDelta.getDistance()
                            if (totalDrag >= touchSlop) {
                                buttonOffset = placed(buttonOffset + dragDelta)
                            }
                        }
                        change.consume()
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (isUiHidden) Icons.Default.Visibility else Icons.Default.VisibilityOff,
            contentDescription = stringResource(if (isUiHidden) R.string.roll_ui_show else R.string.roll_ui_hide),
            tint = Color.White.copy(alpha = 0.7f),
            modifier = Modifier.size(20.dp)
        )
    }
}

/** See `playRun` in [ModernPianoPlayerContent]. */
private class PlayRun {
    var isRunning = false
    /** The song's sounding pitches, kept across restarts of the playback loop (see [SongVoices]). */
    val voices = SongVoices()

    // The playhead the loop last moved on, the song time it hadn't added yet, and when (System.nanoTime)
    private var stepHead = -1L
    private var stepCarryMs = 0.0
    private var stepNanos = 0L

    /** The loop moved the playhead on to [head] at [nanos], with [carryMs] of song time still to add. */
    fun stepped(head: Long, carryMs: Double, nanos: Long) {
        stepHead = head
        stepCarryMs = carryMs
        stepNanos = nanos
    }

    /** The playhead stands still (paused, waiting at a chord, stopped): the stage shows it as it is. */
    fun still() {
        stepHead = -1L
    }

    /**
     * Where the stage is drawn at [now]: [head] moved on by the time since the loop's last step. The loop steps
     * every 10 ms or so, which doesn't line up with frames, so the notes moved one step on some frames and two on
     * others and the roll juddered. Any other change of the playhead (a seek, a loop wrap) is shown as it is.
     */
    fun headAt(head: Long, now: Long, speed: Float, isPlaying: Boolean): Long {
        if (!isPlaying || head != stepHead) return head
        val ahead = stepCarryMs + (now - stepNanos) / 1_000_000.0 * speed
        // A late step (a busy main thread) mustn't run the stage far ahead of the sound
        return head + ahead.coerceIn(0.0, MAX_STAGE_LEAD_MS * speed).toLong()
    }
}

/** How far the stage may be drawn ahead of the playhead waiting for the loop's next step. */
private const val MAX_STAGE_LEAD_MS = 40.0

/** The count-in without the metronome: a countdown of this many seconds. */
private const val COUNTDOWN_SECONDS = 3

/** How long the falling notes roll before the tip that sheet music is a swipe away. */
/** Song time scrolled through by hand, this open, before the sheet music swipe's tip is offered. */
private const val SHEET_SWIPE_HINT_AFTER_SCROLL_MS = 12_000L
/** How long the hand rests after scrolling before it shows. */
private const val SHEET_SWIPE_HINT_REST_MS = 700L

/** How far ahead of the playback clock, in real time, the click scheduler looks for beats, and how often. */
private const val CLICK_LOOKAHEAD_MS = 40L
private const val CLICK_POLL_MS = 10L
/** A click later than this (the thread held up) is dropped rather than heard off the beat. */
private const val CLICK_MAX_LATE_MS = 30L
