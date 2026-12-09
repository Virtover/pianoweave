package com.lumenchord.pianoweave

import com.lumenchord.pianoweave.ui.viewmodel.applyDaylightOutsideApp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.runtime.DisposableEffect
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import kotlin.concurrent.thread
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.lumenchord.pianoweave.api.PianoApiFactory
import com.lumenchord.pianoweave.audio.AcousticNoteDetector
import com.lumenchord.pianoweave.audio.PianoPlayer
import com.lumenchord.pianoweave.midi.BleMidiPeripheral
import com.lumenchord.pianoweave.midi.BluetoothMidi
import com.lumenchord.pianoweave.midi.MidiInputManager
import com.lumenchord.pianoweave.ui.components.AdaptiveNavigation
import com.lumenchord.pianoweave.ui.components.AppSettingsDialog
import com.lumenchord.pianoweave.ui.components.DeveloperPanelDialog
import com.lumenchord.pianoweave.R
import androidx.compose.ui.res.painterResource
import com.lumenchord.pianoweave.ui.components.BilledServerGoogleAccountDialog
import com.lumenchord.pianoweave.ui.components.NoGoogleAccountDialog
import com.lumenchord.pianoweave.ui.components.ServerConnectionDialog
import com.lumenchord.pianoweave.ui.components.TermsChangeDialog
import com.lumenchord.pianoweave.ui.components.CriticalAnnouncementHost
import com.lumenchord.pianoweave.ui.components.developer.DeveloperIdle
import com.lumenchord.pianoweave.ui.components.developer.DeveloperIdleHost
import com.lumenchord.pianoweave.ui.screens.LearnScreen
import com.lumenchord.pianoweave.ui.screens.PianoRollScreen
import com.lumenchord.pianoweave.ui.viewmodel.*
import com.lumenchord.pianoweave.ui.screens.StorageScreen
import com.lumenchord.pianoweave.ui.screens.VerseOfLightScreen
import com.lumenchord.pianoweave.ui.screens.learn.ServerSettingsDialog
import com.lumenchord.pianoweave.ui.screens.learn.WelcomeTutorialDialog
import com.lumenchord.pianoweave.ui.theme.AppThemeManager
import com.lumenchord.pianoweave.ui.theme.PianoWeaveTheme
import com.lumenchord.pianoweave.ui.viewmodel.PianoWeaveViewModel
import com.lumenchord.pianoweave.util.AccountProgress
import com.lumenchord.pianoweave.util.AppPrefs
import com.lumenchord.pianoweave.util.LauncherIcon
import com.lumenchord.pianoweave.util.LegalConsent
import com.lumenchord.pianoweave.update.AppUpdates
import com.lumenchord.pianoweave.ui.components.AppSnackbar
import com.lumenchord.pianoweave.update.SimulatedUpdatePromptDialog
import androidx.activity.result.IntentSenderRequest
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import com.lumenchord.pianoweave.ui.components.KeyboardNotices
import androidx.compose.material3.SnackbarResult
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {

    private val viewModel: PianoWeaveViewModel by viewModels()

    // One request for all of them: Android shows one permission request at a time and drops a second
    // one made while the first is open, so the notification prompt never appeared on a fresh install
    private val requestPermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ -> viewModel.startupPermissionsAnswered = true }

    /** Play's in-app update dialog (see [AppUpdates]). */
    private val updateFlowLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result -> AppUpdates.onFlowResult(this, result) }

    private fun offerAppUpdate() = AppUpdates.offerUpdate(this, updateFlowLauncher)
    private fun simulateAppUpdate() = AppUpdates.simulate(this, updateFlowLauncher)

    /**
     * Notifications for finished transcriptions and exports, and on Android 9 and below storage, which saving
     * an export to Downloads needs there. The microphone isn't asked here: wait mode and recording ask for it
     * when used, with their reason.
     */
    private fun requestStartupPermissions() {
        if (viewModel.startupPermissionsRequested) return
        viewModel.startupPermissionsRequested = true
        val wanted = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
            if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (wanted.isNotEmpty()) requestPermissionsLauncher.launch(wanted.toTypedArray())
        else viewModel.startupPermissionsAnswered = true
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // By day the window is sunlit before the first frame (the splash itself is set in applyDaylightOutsideApp)
        if (prefersLightTheme()) setTheme(R.style.Theme_PianoWeave_Light)
        super.onCreate(savedInstanceState)
        LegalConsent.onAppStart(this)
        PianoApiFactory.initialize(application, applicationContext)
        PianoPlayer.initialize(applicationContext)
        // Loads a large model; off the main thread so it never holds up the first frame
        thread(name = "AcousticInit") { AcousticNoteDetector.initialize(applicationContext) }
        enableEdgeToEdge()

        // Load saved preferences (including theme & server settings) early. Once per ViewModel: a recreated
        // Activity (rotation, resize) keeps them, and reloading would mark the next server check as the
        // startup one again, bringing back a connection dialog the user already closed
        if (!viewModel.preferencesLoaded) {
            viewModel.preferencesLoaded = true
            viewModel.loadPreferences(applicationContext)
        }

        // Enable full immersive mode to hide navigation and status bars
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        // Initialize physical hardware MIDI listener framework at application launch
        MidiInputManager.initialize(applicationContext)
        // Bluetooth MIDI: reconnect the last keyboard, and stay visible to computers if that's on
        BluetoothMidi.initialize(applicationContext)
        BleMidiPeripheral.initialize(applicationContext)

        viewModel.loadHowItWorksHint(applicationContext)

        setContent {
            val currentTheme = AppThemeManager.getTheme(viewModel.selectedThemeId)
            // The bars come only on a swipe, but then their icons must read on the day's light background
            LaunchedEffect(currentTheme.isLight) {
                WindowInsetsControllerCompat(window, window.decorView).apply {
                    isAppearanceLightStatusBars = currentTheme.isLight
                    isAppearanceLightNavigationBars = currentTheme.isLight
                }
                applyDaylightOutsideApp(this@MainActivity, currentTheme.isLight)
            }
            PianoWeaveTheme(theme = currentTheme) {
                Surface(
                    modifier = Modifier.fillMaxSize()
                ) {
                    // Pre-load local MIDI history when screen mounts
                    LaunchedEffect(Unit) {
                        viewModel.loadSongs(this@MainActivity)
                        viewModel.checkServerHealthAndInfo(this@MainActivity)
                    }

                    // Check if an active practice session is opened
                    val activeSong = viewModel.activePracticeSong
                    if (activeSong != null) {
                        PianoRollScreen(
                            song = activeSong,
                            viewModel = viewModel,
                            onBack = {
                                viewModel.activePracticeSong = null
                                viewModel.isPlaying = false
                            }
                        )
                    } else {
                        PianoWeaveApp(
                            viewModel = viewModel,
                            context = this@MainActivity,
                            requestStartupPermissions = ::requestStartupPermissions,
                            offerAppUpdate = ::offerAppUpdate,
                            simulateAppUpdate = ::simulateAppUpdate
                        )
                    }

                    // Over everything, the piano roll included
                    CriticalAnnouncementHost()

                    // A developer's Maxwell and idle notice; a playing song counts as someone being there
                    DeveloperIdleHost(
                        enabled = viewModel.wantsDeveloperIdleFun,
                        busy = activeSong != null && viewModel.isPlaying
                    )
                }
            }
        }
    }

    /** Whether the light themes were chosen, read straight from the preferences before anything is loaded. */
    private fun prefersLightTheme(): Boolean =
        AppPrefs.get(this).getBoolean(AppPrefs.IS_LIGHT_THEME, false) &&
            AccountProgress.getFlag(this, AppPrefs.IS_LIGHT_THEME_UNLOCKED)

    override fun onResume() {
        super.onResume()
        // Time away from the app isn't time spent idle in it
        DeveloperIdle.poke()
        BluetoothMidi.onAppVisible(this)
        AppUpdates.onResume(this, updateFlowLauncher)
        // Announcements may say how to keep using the app; asked again on every return (throttled)
        viewModel.refreshAnnouncements(this)
        // A plan changed in Google Play, or a server that restarted meanwhile (throttled)
        viewModel.refreshServerStateOnResume(this)
    }

    // Touches and keys in the activity's own window; dialogs report theirs through DialogSurface
    override fun onUserInteraction() {
        super.onUserInteraction()
        DeveloperIdle.poke()
    }

    override fun onPause() {
        BluetoothMidi.onAppHidden()
        super.onPause()
    }

    override fun onStop() {
        super.onStop()
        // Out of sight: a launcher that closes the app over an icon swap closes nothing the user is looking at
        if (!isChangingConfigurations) LauncherIcon.applyPending(this)
    }

    override fun onDestroy() {
        // Only when leaving for good; a recreated activity (e.g. resized window) keeps the loaded model
        if (isFinishing) AcousticNoteDetector.cleanup()
        super.onDestroy()
    }
}

private enum class AppTab {
    Learn,
    Storage
}

@Composable
private fun PianoWeaveApp(
    viewModel: PianoWeaveViewModel,
    context: Context,
    requestStartupPermissions: () -> Unit,
    offerAppUpdate: () -> Unit,
    simulateAppUpdate: () -> Unit
) {
    // Tabs are pages, so Learn and Library can also be reached by swiping left or right
    val pagerState = rememberPagerState { AppTab.entries.size }
    val scope = rememberCoroutineScope()
    val selectedTab = AppTab.entries[pagerState.currentPage]
    val selectTab = { tab: AppTab -> scope.launch { pagerState.animateScrollToPage(tab.ordinal) }; Unit }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showVerseOfLight by remember { mutableStateOf(false) }
    // The first discovery takes a longer hold; once found, shorter is enough
    // Read again when the account's progress arrives (or the debug switch changes it)
    var verseOfLightOpens by remember(AccountProgress.revision) {
        mutableIntStateOf(AccountProgress.getCount(context, AppPrefs.VERSE_OF_LIGHT_OPEN_COUNT))
    }
    LaunchedEffect(AccountProgress.revision) { viewModel.reloadProgress(context) }
    val snackbarHost = remember { SnackbarHostState() }

    // Songs whose Drive backup failed when they were saved are uploaded at the next return to the app
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.catchUpCloudBackup(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Automatically refresh local song lists whenever the user navigates to the Storage/Library tab
    LaunchedEffect(pagerState.settledPage) {
        if (AppTab.entries[pagerState.settledPage] == AppTab.Storage) {
            viewModel.loadSongs(context)
        }
    }

//    LaunchedEffect(viewModel.signInCancelEvent) {
//        if (viewModel.signInCancelEvent > 0) {
//            snackbarHost.showSnackbar("Sign in to continue", duration = SnackbarDuration.Short)
//        }
//    }

    AdaptiveNavigation(
        isLearnSelected = selectedTab == AppTab.Learn,
        onLearnSelect = { selectTab(AppTab.Learn) },
        isStorageSelected = selectedTab == AppTab.Storage,
        onStorageSelect = { selectTab(AppTab.Storage) },
        onOpenSettingsDialog = { showSettingsDialog = true },
        logoHoldMillis = when (verseOfLightOpens) {
            0 -> 7_000L
            1 -> 3_000L
            else -> 2_000L
        },
        onLogoLongHold = {
            showVerseOfLight = true
            if (verseOfLightOpens < 2) {
                verseOfLightOpens++
                AccountProgress.setCount(context, AppPrefs.VERSE_OF_LIGHT_OPEN_COUNT, verseOfLightOpens)
                viewModel.pushAccountProgress(context)
            }
        },
        // The developer look, or the regular one a developer can pick in Settings: background and icons together
        backdrop = if (viewModel.wantsDeveloperIcons) painterResource(R.drawable.developer_background) else null,
        logo = if (viewModel.wantsDeveloperIcons) painterResource(R.drawable.developer_icon) else null
    ) {
        Box(Modifier.fillMaxSize()) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                key = { AppTab.entries[it] }
            ) { page ->
                when (AppTab.entries[page]) {
                    AppTab.Learn -> {
                        LearnScreen(
                            viewModel = viewModel,
                            context = context,
                            onSongSelect = { selectedSong ->
                                viewModel.openPracticeSession(context, selectedSong)
                                viewModel.readySong = null
                            }
                        )
                    }
        
                    AppTab.Storage -> {
                        StorageScreen(
                            viewModel = viewModel,
                            songs = viewModel.songs,
                            onSongsChange = { /* Handled reactively by viewModel state updates */ },
                            context = context,
                            onSongSelect = { clickedSong ->
                                viewModel.openPracticeSession(context, clickedSong)
                            },
                            onDeleteClick = { songToDelete ->
                                viewModel.deleteSong(context, songToDelete)
                            },
                            onImportMidi = { uri ->
                                viewModel.importMidiFile(context, uri)
                            },
                            importError = viewModel.importError,
                            onClearImportError = {
                                viewModel.clearImportError()
                            }
                        )
                    }
                }
            }

            // In-app update progress and the Restart prompt, above the tabs' content
            SnackbarHost(
                hostState = snackbarHost,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) { data ->
                AppSnackbar(data)
            }
        }
    }

    KeyboardNotices(snackbarHost)

    val updateState = AppUpdates.state
    LaunchedEffect(updateState) {
        when (updateState) {
            AppUpdates.State.Downloading ->
                // Short and hideable: the download carries on in the background either way
                snackbarHost.showSnackbar(
                    "Downloading the new version of Piano Weave…",
                    actionLabel = "Hide",
                    duration = SnackbarDuration.Short
                )
            AppUpdates.State.Downloaded -> {
                val result = snackbarHost.showSnackbar(
                    "A new version is ready",
                    actionLabel = "Restart",
                    duration = SnackbarDuration.Indefinite
                )
                if (result == SnackbarResult.ActionPerformed) AppUpdates.completeUpdate()
            }
            // Cleared only after it was shown: clearing first restarts this effect and cancels the snackbar
            AppUpdates.State.SimulatedInstall -> {
                snackbarHost.showSnackbar(
                    "Simulated update installed (a real one restarts the app)",
                    duration = SnackbarDuration.Short
                )
                AppUpdates.acknowledgeSimulatedInstall()
            }
            AppUpdates.State.SimulatedPrompt, AppUpdates.State.Idle -> Unit
        }
    }

    if (updateState == AppUpdates.State.SimulatedPrompt) {
        SimulatedUpdatePromptDialog(onAnswer = AppUpdates::answerSimulatedPrompt)
    }

    if (showVerseOfLight) {
        VerseOfLightScreen(onClose = { showVerseOfLight = false })
    }

    if (viewModel.showDeveloperPanel && viewModel.isDeveloper) {
        DeveloperPanelDialog(viewModel = viewModel, context = context)
    }

    // Startup permissions and server status notifications
    val startupPromptsDone = viewModel.startupPermissionsAnswered
    LaunchedEffect(Unit) {
        requestStartupPermissions()
    }
    // After the permission prompts, so Play's update sheet doesn't land on top of them
    LaunchedEffect(startupPromptsDone) {
        if (startupPromptsDone) offerAppUpdate()
    }
    LaunchedEffect(startupPromptsDone, viewModel.pendingBilledServerSignInOffer) {
        if (startupPromptsDone && viewModel.pendingBilledServerSignInOffer) viewModel.offerBilledServerSignIn(context)
    }

    val connectionProblem = viewModel.startupConnectionProblem
    if (startupPromptsDone && connectionProblem != null) {
        ServerConnectionDialog(
            problem = connectionProblem,
            isCustomServer = !viewModel.isUsingDefaultServer,
            isChecking = viewModel.serverStatus == ServerStatus.CHECKING,
            onRetry = { viewModel.checkServerHealthAndInfo(context) },
            onOpenServerSettings = { viewModel.showServerSettingsDialog = true },
            onDismiss = { viewModel.startupConnectionProblem = null }
        )
    }

    if (viewModel.showServerSettingsDialog) {
        ServerSettingsDialog(
            viewModel = viewModel,
            context = context,
            onDismiss = { viewModel.showServerSettingsDialog = false }
        )
    }

    if (showSettingsDialog) {
        AppSettingsDialog(
            viewModel = viewModel,
            context = context,
            onDismiss = { showSettingsDialog = false },
            onSimulateUpdate = {
                showSettingsDialog = false
                simulateAppUpdate()
            },
            onOpenWalkthrough = {
                showSettingsDialog = false
                viewModel.openWelcomeTutorial()
            }
        )
    }

    // App-level, as Settings opens it from either tab
    if (viewModel.showWelcomeTutorial) {
        WelcomeTutorialDialog(
            withArrangements = viewModel.supportsArrangement,
            onDismiss = { finished -> viewModel.dismissWelcomeTutorial(context, finished) }
        )
    }

    // Advance notice of new Terms and/or Privacy Policy (one dialog for both), once, after startup prompts and
    // the walkthrough are out of the way. The published version list may announce a change this build doesn't
    // know about yet.
    var legalChanges by remember { mutableStateOf(LegalConsent.changesToAnnounce(context)) }
    LaunchedEffect(Unit) {
        if (LegalConsent.refreshVersions(context)) legalChanges = LegalConsent.changesToAnnounce(context)
    }
    val announcedChanges = legalChanges
    if (announcedChanges != null && startupPromptsDone && connectionProblem == null && !viewModel.showWelcomeTutorial) {
        TermsChangeDialog(
            changes = announcedChanges,
            onDismiss = {
                LegalConsent.markChangesSeen(context, announcedChanges)
                legalChanges = null
            }
        )
    }

    if (viewModel.showNoGoogleAccountDialog) {
        NoGoogleAccountDialog(
            viewModel = viewModel,
            context = context,
            onDismiss = {
                viewModel.signInCancelEvent++
                viewModel.showNoGoogleAccountDialog = false
            }
        )
    }

    if (viewModel.showBilledServerGoogleAccountDialog) {
        BilledServerGoogleAccountDialog(
            viewModel = viewModel,
            context = context,
            onDismiss = {
                viewModel.dismissBilledServerGoogleAccountDialog()
            }
        )
    }
}
