package com.lumenchord.pianoweave.ui

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.google.gson.JsonParser
import com.lumenchord.pianoweave.Language
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.api.AnnouncementParser
import com.lumenchord.pianoweave.api.Announcements
import com.lumenchord.pianoweave.api.Clip
import com.lumenchord.pianoweave.api.LinkPreview
import com.lumenchord.pianoweave.api.MaintenanceNotice
import com.lumenchord.pianoweave.api.TranscriptionMode
import com.lumenchord.pianoweave.audio.VoiceModelError
import com.lumenchord.pianoweave.billing.AccountTitle
import com.lumenchord.pianoweave.billing.CurrentPlanAction
import com.lumenchord.pianoweave.billing.PlanAction
import com.lumenchord.pianoweave.billing.RememberedAccountTitle
import com.lumenchord.pianoweave.billing.SubscriptionState
import com.lumenchord.pianoweave.cloud.sheetMusicStore
import com.lumenchord.pianoweave.midi.Beat
import com.lumenchord.pianoweave.midi.MidiNoteEvent
import com.lumenchord.pianoweave.plural
import com.lumenchord.pianoweave.sheet.ChordCharts
import com.lumenchord.pianoweave.sheet.ChordPosition
import com.lumenchord.pianoweave.sheet.GeneratedSongs
import com.lumenchord.pianoweave.sheet.MusicPart
import com.lumenchord.pianoweave.sheet.MusicUpdates
import com.lumenchord.pianoweave.sheet.Revisions
import com.lumenchord.pianoweave.sheet.SectionLayout
import com.lumenchord.pianoweave.sheet.SheetMusicStore
import com.lumenchord.pianoweave.str
import com.lumenchord.pianoweave.ui.components.AdaptiveNavigation
import com.lumenchord.pianoweave.ui.components.AnnouncementDialog
import com.lumenchord.pianoweave.ui.components.AnnouncementListDialog
import com.lumenchord.pianoweave.ui.components.AppSettingsDialog
import com.lumenchord.pianoweave.ui.components.BilledServerGoogleAccountDialog
import com.lumenchord.pianoweave.ui.components.CloudSyncDialogs
import com.lumenchord.pianoweave.ui.components.EditSongDetailsDialog
import com.lumenchord.pianoweave.ui.components.ExportConfirmationDialog
import com.lumenchord.pianoweave.ui.components.HideCriticalAnnouncementDialog
import com.lumenchord.pianoweave.ui.components.MicPermissionDialog
import com.lumenchord.pianoweave.ui.components.MoveToSettingsDialog
import com.lumenchord.pianoweave.ui.components.NoGoogleAccountDialog
import com.lumenchord.pianoweave.ui.components.ServerConnectionDialog
import com.lumenchord.pianoweave.ui.components.ServerMaintenanceBanner
import com.lumenchord.pianoweave.ui.components.TermsChangeDialog
import com.lumenchord.pianoweave.ui.components.settings.LanguageDialog
import com.lumenchord.pianoweave.ui.screens.LearnScreen
import com.lumenchord.pianoweave.ui.screens.ModernPianoPlayerContent
import com.lumenchord.pianoweave.ui.screens.StorageScreen
import com.lumenchord.pianoweave.ui.screens.export.SongExportScreen
import com.lumenchord.pianoweave.ui.screens.learn.CancelTranscriptionDialog
import com.lumenchord.pianoweave.ui.screens.learn.CreditsBalancePill
import com.lumenchord.pianoweave.ui.screens.learn.DeveloperBalancePill
import com.lumenchord.pianoweave.ui.screens.learn.DiscardRecordingDialog
import com.lumenchord.pianoweave.ui.screens.learn.NotEnoughCreditsDialog
import com.lumenchord.pianoweave.ui.screens.learn.PartOverlapDialog
import com.lumenchord.pianoweave.ui.screens.learn.ServerSettingsDialog
import com.lumenchord.pianoweave.ui.screens.learn.ShopBalance
import com.lumenchord.pianoweave.ui.screens.learn.ShopFrame
import com.lumenchord.pianoweave.ui.screens.learn.ShopPack
import com.lumenchord.pianoweave.ui.screens.learn.ShopPlan
import com.lumenchord.pianoweave.ui.screens.learn.ShopTab
import com.lumenchord.pianoweave.ui.screens.learn.ShopUiState
import com.lumenchord.pianoweave.ui.screens.learn.SupportDialog
import com.lumenchord.pianoweave.ui.screens.learn.SupportPill
import com.lumenchord.pianoweave.ui.screens.learn.TitleBalancePill
import com.lumenchord.pianoweave.ui.screens.learn.TitleDialog
import com.lumenchord.pianoweave.ui.screens.learn.TranscriptionModeDialog
import com.lumenchord.pianoweave.ui.screens.learn.TranscriptionTermsDialog
import com.lumenchord.pianoweave.ui.screens.learn.TrimDialog
import com.lumenchord.pianoweave.ui.screens.learn.UnlimitedBalancePill
import com.lumenchord.pianoweave.ui.screens.learn.WelcomeTutorialDialog
import com.lumenchord.pianoweave.ui.screens.pianoroll.ChartActions
import com.lumenchord.pianoweave.ui.screens.pianoroll.ChartBar
import com.lumenchord.pianoweave.ui.screens.pianoroll.ChordChartPane
import com.lumenchord.pianoweave.ui.screens.pianoroll.EditPanel
import com.lumenchord.pianoweave.ui.screens.pianoroll.MusicNote
import com.lumenchord.pianoweave.ui.screens.pianoroll.MusicOffer
import com.lumenchord.pianoweave.ui.screens.pianoroll.MusicOfferBar
import com.lumenchord.pianoweave.ui.screens.pianoroll.NameTools
import com.lumenchord.pianoweave.ui.screens.pianoroll.PianoRollTutorialDialog
import com.lumenchord.pianoweave.ui.screens.pianoroll.SettingsDialog
import com.lumenchord.pianoweave.ui.screens.pianoroll.SettingsPage
import com.lumenchord.pianoweave.ui.screens.pianoroll.VoiceCommandsHelpDialog
import com.lumenchord.pianoweave.ui.screens.pianoroll.VoiceCommandsIntroDialog
import com.lumenchord.pianoweave.ui.screens.pianoroll.VoiceModelProblemDialog
import com.lumenchord.pianoweave.ui.screens.pianoroll.settings.DifficultySection
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme
import com.lumenchord.pianoweave.ui.viewmodel.KeyboardRange
import com.lumenchord.pianoweave.ui.viewmodel.ChartEditState
import com.lumenchord.pianoweave.ui.viewmodel.ChartStatus
import com.lumenchord.pianoweave.ui.viewmodel.OpenSongMusic
import com.lumenchord.pianoweave.ui.viewmodel.OverlapWarning
import com.lumenchord.pianoweave.ui.viewmodel.PianoWeaveViewModel
import com.lumenchord.pianoweave.ui.viewmodel.RollView
import com.lumenchord.pianoweave.ui.viewmodel.SelectedMediaFile
import com.lumenchord.pianoweave.ui.viewmodel.ServerConnectionProblem
import com.lumenchord.pianoweave.ui.viewmodel.ServerStatus
import com.lumenchord.pianoweave.ui.viewmodel.SheetExportFormat
import com.lumenchord.pianoweave.ui.viewmodel.SheetMusicState
import com.lumenchord.pianoweave.ui.viewmodel.TranscriptionSource
import com.lumenchord.pianoweave.ui.viewmodel.VoiceModelState
import com.lumenchord.pianoweave.update.AppUpdateNotices
import com.lumenchord.pianoweave.update.AppUpdates
import com.lumenchord.pianoweave.util.AppPrefs
import com.lumenchord.pianoweave.util.LegalChanges
import com.lumenchord.pianoweave.util.LegalConsent

/** The app's screens and dialogs as [LanguageLayoutTest] draws them, with made-up songs, prices and messages. */
internal object LanguageScreens {
    const val TITLE = "Clair de Lune, Suite bergamasque (live in the old concert hall)"
    const val AUTHOR = "The Quiet Evening Piano Channel"
    const val EMAIL = "someone.with.a.long.name@example.invalid"
    private const val USER_TITLE = "Keeper of the Songbook"
    private const val USER_REASON = "For the songs shared with everyone."
    private const val LINK = "https://example.invalid/watch"
    private const val SERVER = "https://pianoweave.invalid"

    /** What a user or a server wrote: its length is not the app's. */
    private val USERS = listOf(TITLE.take(14), "server.pianoweave.com", AUTHOR, EMAIL, USER_TITLE, USER_REASON, LINK, "pianoweave.invalid", "home.invalid", "Announced")
    /** Users' and administrators' words, which may be cut, and the developers' own section, only in English; and the made-up song of the chord chart's preview, cut as a song's own words are. */
    fun isWrittenByUsers(text: String) = text == "Developer" || USERS.any { it in text } ||
        listOf(R.string.chords_preview_line_1, R.string.chords_preview_line_2, R.string.chords_preview_line_3).any { str(it) == text }

    private val LEVELS = listOf("beginner", "easy", "intermediate", "advanced", "full")
    private val BOTH = setOf(MusicPart.CHART, MusicPart.SCORE)
    private val ANNOUNCED = JsonParser.parseString(
        """[{"id":"a","severity":"info","title":"Announced news","body":"Announced words of a few lines, as an administrator writes them.","dismissible":true,"starts_at":1700000000,"link":{"url":"https://example.invalid","label":"Announced link"}},
            {"id":"b","severity":"critical","title":"Announced trouble","body":"Announced words.","dismissible":false,"starts_at":1700000000}]"""
    ).asJsonArray

    /** One note, in 4/4 at 120. */
    val MIDI = byteArrayOf(
        0x4D, 0x54, 0x68, 0x64, 0, 0, 0, 6, 0, 0, 0, 1, 1, 0xE0.toByte(), 0x4D, 0x54, 0x72, 0x6B, 0, 0, 0, 13,
        0, 0x90.toByte(), 60, 80, 0x83.toByte(), 0x60, 0x80.toByte(), 60, 0, 0, 0xFF.toByte(), 0x2F, 0
    )

    // --- Shop ---

    private fun plan(id: String, name: String, price: String, action: PlanAction, unlimited: Boolean = false) = ShopPlan(
        id, name, if (unlimited) str(R.string.plan_unlimited_transcriptions) else plural(R.plurals.plan_allowance_month, 1, plural(R.plurals.credits_count, 100)),
        str(R.string.price_per_period, price, plural(R.plurals.billing_period_month, 1)), action, isUnlimited = unlimited, canBuy = true
    )

    private fun pro(action: PlanAction = PlanAction.Subscribe) = plan("pro", "Pro", "19,99 PLN", action)
    private fun unlimited(action: PlanAction = PlanAction.Subscribe) = plan("unlimited", "Unlimited", "49,99 PLN", action, true)
    private val packs = listOf(ShopPack("a", 100, "16,99 PLN", canBuy = true), ShopPack("b", 1_000, "129,99 PLN", canBuy = true), ShopPack("c", 50, null))
    private fun balance() = ShopBalance(total = 1_234, periodCredits = 34, paidCredits = 1_200, freeMinutes = 30, freeEvery = "30")

    private fun shop(name: String, tab: ShopTab, shot: Boolean = false, state: () -> ShopUiState) = Screen("shop $name", shot = shot) {
        val shown = remember { billed(); vm.shopSelectedTab = tab; state() }
        ShopFrame(shown, vm, {}, {}, {}, {})
    }

    private fun shops() = listOf(
        shop("plans", ShopTab.Plans, shot = true) { ShopUiState(balance(), listOf(pro(), unlimited()), packs, freeMinutes = 30) },
        shop("packs", ShopTab.Packs) { ShopUiState(balance(), listOf(pro(), unlimited()), packs, freeMinutes = 30) },
        shop("subscriber", ShopTab.Plans) {
            val renews = str(R.string.sub_renews_on, "17.12.2026")
            ShopUiState(
                balance().copy(planName = "Pro", planMinutes = 100, planStatus = renews),
                listOf(pro(PlanAction.Current).copy(status = renews, state = SubscriptionState.Active, currentAction = CurrentPlanAction.Manage), unlimited(PlanAction.Upgrade)),
                packs, freeMinutes = 30, subscribedProductId = "pro"
            )
        },
        shop("switch", ShopTab.Plans) {
            ShopUiState(
                ShopBalance(null, paidCredits = 24, planName = "Unlimited", unlimited = true, heavyUse = true),
                listOf(pro(PlanAction.Switch), unlimited(PlanAction.Current).copy(status = str(R.string.sub_ends_on, "17.12.2026"), state = SubscriptionState.Canceled, currentAction = CurrentPlanAction.Resubscribe)),
                freeMinutes = 30, subscribedProductId = "unlimited"
            )
        },
        shop("scheduled", ShopTab.Plans) {
            ShopUiState(
                ShopBalance(null, paidCredits = 24, planName = "Unlimited", unlimited = true),
                listOf(
                    pro(PlanAction.Scheduled).copy(status = str(R.string.sub_starts_on, "17.12.2026"), hint = str(R.string.sub_scheduled_change_hint)),
                    unlimited(PlanAction.Current).copy(status = str(R.string.sub_switches_on, "Pro", "17.12.2026"), state = SubscriptionState.Active, currentAction = CurrentPlanAction.Manage)
                ), freeMinutes = 30, subscribedProductId = "unlimited"
            )
        },
        shop("payment problem", ShopTab.Plans) {
            ShopUiState(balance(), listOf(pro(PlanAction.Current).copy(state = SubscriptionState.GracePeriod, currentAction = CurrentPlanAction.FixPayment), unlimited(PlanAction.Upgrade)), subscribedProductId = "pro", busyProductId = "unlimited")
        },
        shop("empty", ShopTab.Plans) { ShopUiState(balance()) },
        Screen("credits needed") { NotEnoughCreditsDialog(120, 34, true, {}, {}) },
        Screen("credits needed unknown") { NotEnoughCreditsDialog(null, null, false, {}, {}) },
        Screen("support") { SupportDialog(SERVER, vm.supportText, phone) {} },
        Screen("title") { TitleDialog(AccountTitle(USER_TITLE, USER_REASON, true), 120f, SERVER, true, null, phone) {} },
        Screen("title shop") { TitleDialog(AccountTitle(USER_TITLE, null, false), 120f, SERVER, false, {}, phone) {} },
        Screen("pills") {
            Column {
                CreditsBalancePill(1_234, {})
                CreditsBalancePill(null, {})
                UnlimitedBalancePill({})
                SupportPill({})
                DeveloperBalancePill({})
                TitleBalancePill(null, true, {})
                TitleBalancePill(USER_TITLE, false, {})
            }
        }
    )

    // --- Dialogs around a transcription ---

    private fun dialogs() = buildList {
        for (mode in TranscriptionMode.entries) {
            add(Screen("cancel $mode", shot = mode == TranscriptionMode.Transcription) { CancelTranscriptionDialog(64, true, mode, {}, {}) })
            for (clip in listOf(null, Clip(0, 95))) {
                add(Screen("overlap $mode ${clip != null}") { PartOverlapDialog(OverlapWarning(mode, clip, listOf(null, Clip(30, 90), Clip(60, null))), {}, {}) })
            }
        }
        for (mode in listOf(TranscriptionMode.Transcription, TranscriptionMode.Ensemble, TranscriptionMode.Arrangement)) {
            add(Screen("mode $mode") { TranscriptionModeDialog(mode, {}, if (mode == TranscriptionMode.Arrangement) mode else TranscriptionMode.Ensemble, 12, {}, {}) })
        }
        add(Screen("terms") { TranscriptionTermsDialog(true, {}, {}) })
        add(Screen("terms song") { TranscriptionTermsDialog(false, {}, {}) })
        add(Screen("terms changed") { TermsChangeDialog(LegalChanges("2027-01-15", "2027-01-15"), {}) })
        add(Screen("trim") { TrimDialog(312f, Clip(30, 95), true, null, {}, {}, {}) })
        add(Screen("trim failed") { TrimDialog(null, null, false, str(R.string.err_connection), {}, {}, {}) })
        add(Screen("discard recording") { DiscardRecordingDialog(true, {}, {}) })
        add(Screen("discard recorded") { DiscardRecordingDialog(false, {}, {}) })
        add(Screen("microphone") { MicPermissionDialog(str(R.string.input_mic_reason), {}) })
        add(Screen("no account") { NoGoogleAccountDialog(vm, phone) {} })
        add(Screen("sign in offer") { BilledServerGoogleAccountDialog(vm, phone) {} })
        add(Screen("edit details") { EditSongDetailsDialog(song, { _, _ -> }, {}) })
        add(Screen("export midi") { ExportConfirmationDialog(TITLE, {}, {}) })
        for (format in SheetExportFormat.entries) add(Screen("export $format") { remember { keepSheet() }; SongExportScreen(vm, song, format, {}, {}) })
    }

    // --- The app's settings ---

    private fun settings() = buildList {
        for (lying in listOf(false, true)) for (chosen in listOf(null, Language.PORTUGUESE)) add(Screen("languages ${chosen?.tag ?: "system"}", lying) {
            LanguageDialog(chosen, LocalAppTheme.current, {}) {}
        })
        add(Screen("app settings", steps = listOf(Step(R.string.language_title)), shot = true) { AppSettingsDialog(vm, phone, {}, {}, {}) })
        add(Screen("app settings signed in", steps = listOf(Step(R.string.comp_signout_button))) {
            remember { billed().apply { isDeveloper = true; isLightThemeUnlocked = true; isCloudSyncEnabled = true } }
            AppSettingsDialog(vm, phone, {}, {}, {})
        })
        for ((name, show) in listOf<Pair<String, PianoWeaveViewModel.() -> Unit>>(
            "on" to { showTurnOnCloudSyncConfirmDialog = true }, "off" to { showTurnOffCloudSyncConfirmDialog = true },
            "working" to { isCloudSyncing = true }, "failed" to { showCloudSyncErrorDialog = true }
        )) add(Screen("cloud sync $name") { remember { vm.show() }; CloudSyncDialogs(vm, phone); Navigation(false) {} })
    }

    // --- The server away, its messages, updates ---

    private fun notices() = buildList {
        for ((name, problem) in listOf(
            "offline" to ServerConnectionProblem.NoInternet, "password" to ServerConnectionProblem.PasswordRequired, "unreachable" to ServerConnectionProblem.Unreachable(null),
            "maintenance" to ServerConnectionProblem.Maintenance(MaintenanceNotice(MaintenanceNotice.RESTART, 1_700_000_000, "Announced", 1_700_000_600))
        )) for (custom in listOf(false, true)) add(Screen("connection $name $custom") { ServerConnectionDialog(problem, custom, custom, {}, {}, {}) })
        add(Screen("server settings") { ServerSettingsDialog(vm, phone) {} })
        add(Screen("server settings own") { remember { vm.isCustomServer = true; vm.customServerUrl = "https://home.invalid" }; ServerSettingsDialog(vm, phone) {} })
        add(Screen("maintenance") {
            val soon = remember { System.currentTimeMillis() / 1000 + 1_000 }
            Column(Modifier.padding(16.dp)) {
                ServerMaintenanceBanner(MaintenanceNotice(MaintenanceNotice.RESTART, soon, "Announced", soon + 600))
                ServerMaintenanceBanner(MaintenanceNotice(MaintenanceNotice.SHUTDOWN, soon))
                ServerMaintenanceBanner(MaintenanceNotice(MaintenanceNotice.RESTART, 1_700_000_000))
            }
        })
        val announced = AnnouncementParser.parseList(ANNOUNCED, SERVER)
        add(Screen("announcement") { AnnouncementDialog(announced[0], {}, {}, {}, {}) })
        add(Screen("announcement critical") { AnnouncementDialog(announced[1], {}, {}) })
        add(Screen("announcements") { AnnouncementListDialog(announced, {}, {}) })
        add(Screen("announcement to settings") { MoveToSettingsDialog({}, {}) })
        add(Screen("announcement hidden") { HideCriticalAnnouncementDialog({}, {}) })
        for ((i, case) in AppUpdates.PREVIEW_CASES.withIndex()) add(Screen("update $case") {
            val host = remember { AppUpdates.preview(i, 1); SnackbarHostState() }
            Navigation(true) {
                AppUpdateNotices(host)
                SnackbarHost(host, Modifier.align(Alignment.BottomCenter))
            }
        })
        val next = Step(R.string.welcome_next)
        for (kind in 0..2) add(Screen("welcome $kind", steps = listOf(Step(R.string.welcome_show_me)) + List(if (kind == 0) 2 else 3) { next }) { WelcomeTutorialDialog(kind > 0, kind == 1) {} })
        for (lying in listOf(false, true)) add(Screen("roll tutorial", lying, List(3) { Step(R.string.roll_tutorial_next) }) { PianoRollTutorialDialog {} })
    }

    // --- Learn and library ---

    @Composable
    private fun Navigation(isLearn: Boolean, content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) =
        AdaptiveNavigation(isLearn, {}, !isLearn, {}, {}, 7_000L, {}, logo = null) { Box(Modifier.fillMaxSize(), content = content) }

    private fun learn(name: String, lying: Boolean = false, with: Stage.() -> Unit) = Screen("learn $name", lying) {
        remember { with() }
        Navigation(true) { LearnScreen(vm, phone) }
    }

    private fun Stage.full() {
        // The card then has its footnote
        LegalConsent.acceptTerms(phone)
        billed()
        vm.maxUploadSizeMb = 200f
        vm.serverMaxVideoLengthMinutes = 90f
        vm.supportsEnsemble = true
        vm.supportsTrimming = true
        vm.estimatedCostCredits = 12
        vm.songs = listOf(song, song("two", "https://example.invalid/two", "Gymnopédie"))
    }

    private fun Stage.link() {
        vm.videoUrl = LINK
        vm.linkPreviews = mapOf(LINK to LinkPreview(TITLE, AUTHOR, null, 312f))
        vm.linkDurations = mapOf(LINK to 312f)
    }

    private fun learnAndLibrary() = buildList {
        add(learn("new") { vm.serverStatus = ServerStatus.ONLINE; vm.showHowItWorksHint = true })
        add(learn("offline") { vm.serverStatus = ServerStatus.OFFLINE; vm.setErrorStatus(str(R.string.err_connection)) })
        add(learn("password") {
            vm.serverStatus = ServerStatus.PASSWORD_REQUIRED
            vm.maxUploadSizeMb = 200f
            vm.supportsEnsemble = true
            vm.isCustomServer = true
            vm.customServerUrl = "https://home.invalid"
        })
        for (lying in listOf(false, true)) add(learn("link", lying) { full(); link() })
        add(learn("empty") { full() })
        add(learn("sign in") { full(); link(); vm.googleToken = "" })
        add(learn("cost") { full(); link(); vm.isCalculatingCost = true })
        val file = SelectedMediaFile(Uri.parse("file:///none"), "$TITLE.mp3", 7_000_000, 312f)
        add(learn("file") { full(); vm.transcriptionSource = TranscriptionSource.File })
        add(learn("file chosen") { full(); vm.transcriptionSource = TranscriptionSource.File; vm.selectedMediaFile = file })
        add(learn("record") { full(); vm.transcriptionSource = TranscriptionSource.Record })
        add(learn("recording") { full(); vm.transcriptionSource = TranscriptionSource.Record; vm.isRecording = true; vm.recordingElapsedMs = 61_000 })
        add(learn("recorded") { full(); vm.transcriptionSource = TranscriptionSource.Record; vm.recordedMediaFile = file })
        add(learn("working") { full(); link(); vm.isLoading = true; vm.progress = 0.4f; vm.transcriptionMode = TranscriptionMode.Ensemble })
        add(learn("ready") { full(); vm.readySong = song })
        add(learn("failed") { full(); link(); str(R.string.err_connection).let { vm.transcriptionError = it; vm.uploadOfferedFor = it } })
        add(learn("title") { full(); vm.rememberedAccountTitle = RememberedAccountTitle(EMAIL, USER_TITLE, USER_REASON) })
        add(learn("announced") { full(); Announcements.follow(listOf(SERVER)); Announcements.onFetched(phone, SERVER, ANNOUNCED) })
        for ((name, with) in listOf<Pair<String, Stage.() -> Unit>>(
            "empty" to { vm.songs = emptyList() }, "songs" to { full() }, "synced" to { full(); vm.isCloudSyncEnabled = true },
            "sync failed" to { full(); vm.isCloudSyncEnabled = true; vm.hasCloudSyncError = true }
        )) add(Screen("library $name", steps = if (name == "songs") listOf(Step(R.string.comp_song_more_options, TITLE)) else emptyList()) {
            remember { with() }
            Navigation(false) {
                StorageScreen(vm, vm.songs, {}, phone, {}, {}, { _, _ -> }, {}, importError = if (name == "empty") str(R.string.err_connection) else null)
            }
        })
    }

    // --- The player ---

    @Composable
    private fun Stage.Player(view: RollView = RollView.FALLING_NOTES, beatCount: Int = 64, pitches: IntRange = 48..83, with: Stage.() -> Unit = {}) {
        remember {
            vm.songVariants = LEVELS
            vm.selectedVariant = "advanced"
            vm.rollView = view
            with()
        }
        val notes = remember { (0 until beatCount).map { val pitch = pitches.first + it * 7 % pitches.count(); MidiNoteEvent(pitch, it * 500L, 400L, 80, isLeftHand = pitch < 60) } }
        val beats = remember { (0 until beatCount).map { Beat(it * 500L, it % 4 == 0) } }
        ModernPianoPlayerContent(song, notes, beats, vm) {}
    }

    /** The server's answer, as if it had come before. */
    private fun Stage.keepSheet() = ChordCharts.keep(
        sheetMusicStore(phone), SheetMusicStore.keyFor(MIDI),
        InstrumentationRegistry.getInstrumentation().context.assets.open("sheet/four-bars.json").use { it.readBytes() }
    )

    private fun rollSettings(name: String, lying: Boolean, page: SettingsPage, with: Stage.() -> Unit = {}) = Screen("roll settings $name", lying) {
        remember {
            vm.songVariants = LEVELS
            vm.selectedVariant = "intermediate"
            vm.openSongMusic = OpenSongMusic(hasLyrics = true, isMetered = true, hasRepeats = true, updates = MusicUpdates(Revisions(2, 3), BOTH, BOTH, BOTH))
            with()
        }
        SettingsDialog(vm, song, 200_000, hasBeats = true, hasHands = true, isTempoUnstable = true, initialPage = page, onOpenTutorial = {}, onDismiss = {})
    }

    private fun chart(name: String, editing: Boolean, position: ChordPosition = ChordPosition.BESIDE, fold: Boolean = false, steps: List<Step> = emptyList()) = Screen("chord chart $name", steps = steps) {
        val made = remember { GeneratedSongs.song(GeneratedSongs.Words.CHORUS, GeneratedSongs.Music.STEADY, 1) }
        val nothing = remember { ChartActions({}, {}, { _, _, _, _, _ -> }, { _, _, _ -> }, { _, _, _ -> }, {}, {}, onRefresh = {}, onPrevious = {}) }
        val bar = remember { ChartBar() }
        ChordChartPane(
            SheetMusicState.Ready(made.score, ChartStatus.Found(made.chart)), ChartEditState.NONE.copy(canUndo = true), editing, {}, null, { 0 }, false, 2, false,
            position, fold, true, 60.dp, true, bar, nothing, {}, {}, {}, {}
        )
    }

    private fun player() = buildList {
        for (lying in listOf(false, true)) {
            // Three digits of bars and ten minutes: the longest the time under the bar becomes
            add(Screen("player long", lying) { Player(beatCount = 1240) { vm.isSongMapEnabled = true; vm.playheadMs = 615_000L } })
            add(Screen("player", lying, listOf(Step(R.string.roll_speed)), shot = true) { Player { vm.isSongMapEnabled = true } })
            // A song of six octaves: all of them are shown
            add(Screen("player song keys", lying, shot = true) { Player(pitches = 29..98) { vm.keyboardRange = KeyboardRange.Song } })
            add(Screen("player at work", lying) {
                Player {
                    vm.isWaitModeEnabled = true
                    vm.markPianoRollHintDone(phone, AppPrefs.HAS_SEEN_PIANO_ROLL_TUTORIAL)
                    vm.isLoopingEnabled = true
                    vm.loopEndMs = 9_000
                    vm.isVoiceCommandsEnabled = true
                    vm.voiceModelState = VoiceModelState.READY
                }
            })
            add(Screen("player sheet", lying) { Player(RollView.SHEET_MUSIC) { keepSheet() } })
            add(Screen("player chords", lying) { Player(RollView.CHORDS) { keepSheet() } })
            add(Screen("player no sheet", lying) { Player(RollView.CHORDS) { vm.supportsSheetMusic = false } })
            add(rollSettings("main", lying, SettingsPage.Main))
            add(rollSettings("raw", lying, SettingsPage.Main) { vm.songVariants = LEVELS + "raw"; vm.selectedVariant = "raw" })
            add(rollSettings("views", lying, SettingsPage.KeysAndNotes) { vm.rollView = RollView.CHORDS })
            add(rollSettings("keyboard", lying, SettingsPage.KeysAndNotes))
            add(rollSettings("midi", lying, SettingsPage.Midi))
            add(rollSettings("wait", lying, SettingsPage.WaitMode) { vm.isWaitModeEnabled = true })
            add(rollSettings("voice", lying, SettingsPage.VoiceCommands) { vm.isVoiceCommandsEnabled = true; vm.voiceModelState = VoiceModelState.READY })
            add(Screen("voice help", lying) { VoiceCommandsHelpDialog(vm) {} })
            add(Screen("voice intro", lying) { VoiceCommandsIntroDialog(true, {}, {}) })
        }
        for (error in VoiceModelError.entries) add(Screen("voice model $error") { VoiceModelProblemDialog(VoiceModelState.FAILED, error, {}, {}, {}) })
        add(Screen("voice model missing") { VoiceModelProblemDialog(VoiceModelState.MISSING, null, {}, {}, {}) })
        add(Screen("difficulty", steps = listOf(Step(R.string.roll_difficulty))) {
            remember { vm.songVariants = LEVELS + "raw"; vm.selectedVariant = "raw" }
            Box(Modifier.padding(16.dp)) { DifficultySection(vm, song, phone) }
        })
        add(chart("reading", false))
        add(chart("above", false, ChordPosition.ABOVE, fold = true))
        add(chart("editing", true))
        for (note in listOf(null) + MusicNote.entries) add(Screen("newer music $note") {
            Box(Modifier.fillMaxSize()) {
                MusicOfferBar(MusicOffer(MusicUpdates(Revisions(2, 3), BOTH, BOTH), note, if (note != null) BOTH else emptySet()), MusicPart.CHART, false, false, { _, _ -> }, {})
            }
        })
        add(Screen("section tools") {
            val made = remember { GeneratedSongs.song(GeneratedSongs.Words.CHORUS, GeneratedSongs.Music.STEADY, 1) }
            val editable = remember { SectionLayout.editable(made.chart, made.score.measures.size, null, 0) }
            Box(Modifier.fillMaxSize(), Alignment.BottomCenter) {
                EditPanel(Modifier, false) { NameTools(made.layout.sections[1], 1, made.layout, editable, 1, false, {}, {}, {}, {}, { _, _, _ -> }, {}, { _, _ -> }, {}) }
            }
        })
    }

    fun all(): List<Screen> = settings() + shops() + dialogs() + notices() + learnAndLibrary() + player()
}
