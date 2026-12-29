package com.lumenchord.pianoweave.ui.screens

import com.lumenchord.pianoweave.str
import com.lumenchord.pianoweave.billing.canAfford
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.ui.viewmodel.HeaderPillOverride
import com.lumenchord.pianoweave.api.TranscriptionMode
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import com.lumenchord.pianoweave.api.ServerMaintenance
import com.lumenchord.pianoweave.midi.StoredMidi
import com.lumenchord.pianoweave.midi.hasEditableDetails
import com.lumenchord.pianoweave.ui.components.AppSnackbar
import com.lumenchord.pianoweave.ui.components.EditSongDetailsDialog
import com.lumenchord.pianoweave.ui.components.ServerMaintenanceBanner
import com.lumenchord.pianoweave.ui.components.rememberWindowRoom
import com.lumenchord.pianoweave.ui.components.AnnouncementBanners
import com.lumenchord.pianoweave.ui.screens.learn.*
import com.lumenchord.pianoweave.ui.screens.learn.cards.HowItWorksPath
import com.lumenchord.pianoweave.ui.screens.learn.cards.RecentSongsSection
import com.lumenchord.pianoweave.util.RecentSongs
import com.lumenchord.pianoweave.ui.viewmodel.PianoWeaveViewModel
import com.lumenchord.pianoweave.ui.viewmodel.ServerStatus
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first

@OptIn(FlowPreview::class, ExperimentalLayoutApi::class)
@Composable
fun LearnScreen(
    viewModel: PianoWeaveViewModel,
    context: Context,
    onSongSelect: (StoredMidi) -> Unit = {}
) {
    var showCancelConfirmDialog by remember { mutableStateOf(false) }
    var songBeingEdited by remember { mutableStateOf<StoredMidi?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarScope = rememberCoroutineScope()

    val scrollState = rememberScrollState()
    val room = rememberWindowRoom()
    val isShort = room.isShort
    // Tablet landscape: transcribing on the left, recent songs on the right
    val twoPane = room.isLarge && room.isLandscape

    var viewportHeightPx by remember { mutableFloatStateOf(0f) }
    var scrollContainerTopInRoot by remember { mutableFloatStateOf(0f) }
    var progressCardTopInRoot by remember { mutableFloatStateOf(0f) }
    var progressCardHeightPx by remember { mutableFloatStateOf(0f) }

    // Centers the progress card once when a transcription starts. Re-centering on every layout change
    // fought the user's scrolling and jumped whenever the card or the content above it changed size.
    LaunchedEffect(viewModel.isLoading) {
        if (!viewModel.isLoading) return@LaunchedEffect
        // Wait until the layout settles: the Transcribe button disappears and the keyboard closes.
        snapshotFlow { Triple(viewportHeightPx, progressCardTopInRoot, progressCardHeightPx) }
            .filter { (viewport, _, cardHeight) -> viewport > 0f && cardHeight > 0f }
            .debounce(150)
            .first()

        val cardCenterInRoot = progressCardTopInRoot + (progressCardHeightPx / 2f)
        val viewportCenterInRoot = scrollContainerTopInRoot + (viewportHeightPx / 2f)
        val deltaOnScreen = cardCenterInRoot - viewportCenterInRoot
        if (abs(deltaOnScreen) > 2f) {
            val targetScroll = (scrollState.value + deltaOnScreen)
                .toInt()
                .coerceIn(0, scrollState.maxValue)
            scrollState.animateScrollTo(targetScroll, animationSpec = tween(durationMillis = 300))
        }
    }

    // Typing a link: scroll once, as the keyboard starts to open, so the Transcribe button ends up just above
    // the keyboard. The link field matters more, so scrolling stops before the field's top leaves the screen.
    // Aiming at the keyboard's final height (not following it frame by frame) keeps this a single smooth scroll.
    val linkInputAnchors = remember { LinkInputAnchors() }
    val density = LocalDensity.current
    var rootHeightPx by remember { mutableFloatStateOf(0f) }
    val imeTargetPx = WindowInsets.imeAnimationTarget.getBottom(density)
    val imeNowPx = WindowInsets.ime.getBottom(density)
    fun overlapWith(imePx: Int): Float =
        if (rootHeightPx <= 0f) 0f
        else (scrollContainerTopInRoot + viewportHeightPx - (rootHeightPx - imePx)).coerceAtLeast(0f)
    // While closing, follows the keyboard down so the content doesn't jump.
    val keyboardOverlapPx = maxOf(overlapWith(imeTargetPx), overlapWith(imeNowPx))

    LaunchedEffect(linkInputAnchors.isLinkFieldFocused, imeTargetPx) {
        if (!linkInputAnchors.isLinkFieldFocused || imeTargetPx <= 0 || rootHeightPx <= 0f) return@LaunchedEffect
        val margin = with(density) { 12.dp.toPx() }
        val visibleTop = scrollContainerTopInRoot + margin
        val visibleBottom = minOf(scrollContainerTopInRoot + viewportHeightPx, rootHeightPx - imeTargetPx) - margin
        val needed = linkInputAnchors.transcribeButtonBottomInRoot - visibleBottom
        val allowed = linkInputAnchors.linkFieldTopInRoot - visibleTop
        val delta = minOf(needed, allowed)
        if (delta <= 0f) return@LaunchedEffect

        val target = scrollState.value + delta.roundToInt()
        // The spacer below grows in the next layout pass; until then the scroll range may be too short.
        withTimeoutOrNull(500) { snapshotFlow { scrollState.maxValue }.first { it >= target } }
        scrollState.animateScrollTo(
            target.coerceAtMost(scrollState.maxValue),
            animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
        )
    }

    LaunchedEffect(viewModel.isLoading, viewModel.readySong) {
        if (!viewModel.isLoading && viewModel.readySong != null) {
            scrollState.animateScrollTo(0, animationSpec = tween(durationMillis = 150))
        }
    }

    fun handleCancelClick() {
        if (viewModel.progress >= 0.03f) {
            showCancelConfirmDialog = true
        } else {
            viewModel.cancelTranscription(context)
        }
    }

    if (showCancelConfirmDialog) {
        CancelTranscriptionDialog(
            progressPercent = (viewModel.progress * 100).toInt(),
            isBilledServer = viewModel.isBilledServer,
            mode = viewModel.transcriptionMode,
            onConfirmCancel = {
                showCancelConfirmDialog = false
                viewModel.cancelTranscription(context)
            },
            onDismiss = { showCancelConfirmDialog = false }
        )
    }

    if (viewModel.showShopDialog) {
        ShopHost(
            viewModel = viewModel,
            context = context,
            onDismiss = { viewModel.dismissShop() }
        )
    }

    viewModel.billingNotice?.let { notice ->
        BillingMessageDialog(title = notice.title, text = notice.text, onDismiss = { viewModel.dismissBillingNotice() })
    }

    songBeingEdited?.let { song ->
        EditSongDetailsDialog(
            song = song,
            onSave = { title, artist ->
                songBeingEdited = null
                viewModel.updateSongDetails(context, song, title, artist)
            },
            onDismiss = { songBeingEdited = null }
        )
    }

    if (viewModel.showSupportDialog && !viewModel.supportMeLink.isNullOrBlank()) {
        SupportDialog(
            supportUrl = viewModel.supportMeLink!!,
            message = viewModel.supportText,
            context = context,
            onDismiss = { viewModel.dismissSupport() }
        )
    }

    viewModel.accountTitle?.takeIf { viewModel.showTitleDialog }?.let { title ->
        TitleDialog(
            title = title,
            // The selected server's limit says something about the title only on the official server
            maxVideoMinutes = viewModel.maxVideoLengthMinutes.takeIf { viewModel.isUsingDefaultServer },
            supportUrl = viewModel.supportMeLink,
            showSupport = viewModel.isOfficialServerBilled == false,
            onOpenShop = if (viewModel.isBilledServer && !title.unlimited) {
                { viewModel.dismissTitle(); viewModel.openShop(context) }
            } else null,
            context = context,
            onDismiss = { viewModel.dismissTitle() }
        )
    }

    if (viewModel.showNotEnoughCreditsDialog && viewModel.isGoogleSignedIn) {
        NotEnoughCreditsDialog(
            requiredCredits = viewModel.creditsNeeded,
            // A balance that covers it is an old one the server no longer agrees with: never "needs 3, you have 5"
            availableCredits = viewModel.userCredits.takeUnless { canAfford(it, viewModel.creditsNeeded) },
            plansAvailable = viewModel.subscriptionPlans.isNotEmpty() && viewModel.activeSubscription == null,
            onBuyCredits = { viewModel.openShop(context) },
            onDismiss = { viewModel.dismissNotEnoughCredits() }
        )
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize()
    ) {
        val viewportHeight = maxHeight

        Column(
            modifier = Modifier
                .fillMaxSize()
                // Before verticalScroll, so this measures the visible viewport rather than the scrolled content
                .onGloballyPositioned { coordinates ->
                    viewportHeightPx = coordinates.size.height.toFloat()
                    scrollContainerTopInRoot = coordinates.positionInRoot().y
                    rootHeightPx = coordinates.findRootCoordinates().size.height.toFloat()
                }
                .verticalScroll(scrollState),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = viewportHeight)
                    .padding(bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Top Right Action Button (Far top right edge, moves out on scroll)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = if (isShort) 2.dp else 8.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Debug builds can force either pill (Settings → About), to see both on any server
                    if (viewModel.headerPillOverride == HeaderPillOverride.Credits) {
                        CreditsBalancePill(credits = viewModel.userCredits, onClick = { viewModel.openShop(context) })
                    } else if (viewModel.headerPillOverride == HeaderPillOverride.Support) {
                        SupportPill(onClick = { viewModel.openSupport() })
                    } else
                    // Support follows the official server's billing, so it also shows while a custom server is selected.
                    if (viewModel.serverStatus == ServerStatus.ONLINE && viewModel.isBilledServer && viewModel.isDeveloper) {
                        DeveloperBalancePill(onClick = { viewModel.openDeveloperPanel() }, title = viewModel.accountTitle?.title)
                    } else if (viewModel.accountTitle != null) {
                        // The administrator's title, on any server and from memory while the official one is offline
                        val title = viewModel.accountTitle!!
                        TitleBalancePill(title = title.title, unlimited = title.unlimited, onClick = { viewModel.openTitle() })
                    } else if (viewModel.serverStatus == ServerStatus.ONLINE && viewModel.isBilledServer &&
                        (viewModel.isUnlimitedPlan || viewModel.isGrantedUnlimited)
                    ) {
                        UnlimitedBalancePill(onClick = { viewModel.openShop(context) })
                    } else if (viewModel.serverStatus == ServerStatus.ONLINE && viewModel.isBilledServer) {
                        CreditsBalancePill(
                            credits = viewModel.userCredits,
                            onClick = { viewModel.openShop(context) }
                        )
                    } else if (viewModel.canShowSupport) {
                        SupportPill(onClick = { viewModel.openSupport() })
                    }
                }

                // Success, input, progress, error and How it works: everything about the next transcription
                val transcribeCards = @Composable {
                    // 1. SUCCESS HERO - High visibility practicing prompt
                    if (!viewModel.isLoading && viewModel.readySong != null) {
                        viewModel.readySong?.let { song ->
                            TranscriptionSuccessCard(
                                song = song,
                                onSongSelect = onSongSelect,
                                onEditDetails = if (song.hasEditableDetails) {
                                    { songBeingEdited = song }
                                } else null
                            )
                        }
                    }

                    // Planned server restart or shutdown, above the input it affects
                    ServerMaintenance.notice?.let { notice ->
                        ServerMaintenanceBanner(notice = notice)
                    }

                    // Messages from the server's administrator
                    AnnouncementBanners()

                    // 2. INPUT CARD - Primary conversion entry
                    TranscriptionInputCard(
                        viewModel = viewModel,
                        context = context,
                        onOpenServerSettings = { viewModel.showServerSettingsDialog = true },
                        linkInputAnchors = linkInputAnchors
                    )

                    // 3. PROGRESS CARD - Active loading feedback
                    if (viewModel.isLoading) {
                        TranscriptionProgressCard(
                            viewModel = viewModel,
                            progress = viewModel.progress,
                            status = viewModel.status,
                            onCancelClick = { handleCancelClick() },
                            modifier = Modifier.onGloballyPositioned { coordinates ->
                                progressCardTopInRoot = coordinates.positionInRoot().y
                                progressCardHeightPx = coordinates.size.height.toFloat()
                            }
                        )
                    }

                    // 4. ERROR CARD - Persistent error feedback (dismissible)
                    if (!viewModel.isLoading && (viewModel.transcriptionError != null || viewModel.transcriptionStatusIsError)) {
                        val errorMsg = viewModel.transcriptionError ?: viewModel.transcriptionStatusProblem.orEmpty()
                        TranscriptionErrorCard(
                            errorMessage = errorMsg,
                            onErrorDismiss = { viewModel.clearTranscriptionError() },
                            onUploadInstead = if (viewModel.uploadOfferedFor == errorMsg) {
                                { viewModel.uploadInsteadOfLink() }
                            } else null
                        )
                    }

                    // 5. HOW IT WORKS - for new users, right under the input it explains; stays until finished or hidden.
                    // Hidden while transcribing so the progress card has the screen to itself.
                    AnimatedVisibility(
                        visible = viewModel.showHowItWorksHint && !viewModel.isLoading,
                        enter = fadeIn(tween(400)),
                        exit = fadeOut(tween(300))
                    ) {
                        HowItWorksPath(
                            onClick = { viewModel.openWelcomeTutorial() },
                            onHide = {
                                viewModel.setHowItWorksHintShown(context, false)
                                snackbarScope.launch {
                                    snackbarHostState.currentSnackbarData?.dismiss()
                                    val result = snackbarHostState.showSnackbar(
                                        message = str(R.string.learn_hint_hidden),
                                        actionLabel = str(R.string.learn_undo),
                                        duration = SnackbarDuration.Short
                                    )
                                    if (result == SnackbarResult.ActionPerformed) {
                                        viewModel.setHowItWorksHintShown(context, true)
                                    }
                                }
                            },
                            modifier = Modifier.padding(top = if (isShort) 4.dp else 20.dp)
                        )
                    }
                }

                // 6. RECENT SONGS - added or practiced lately, a quick way back in; tablets have room for a few more
                val recentSongs = remember(viewModel.songs, viewModel.recentSongUses, viewModel.readySong, room) {
                    RecentSongs.ordered(
                        library = viewModel.songs,
                        uses = viewModel.recentSongUses,
                        exclude = viewModel.readySong,
                        limit = if (!room.isLarge) 3 else if (twoPane) 6 else 8
                    )
                }

                val sideBySide = twoPane && recentSongs.isNotEmpty()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        // Side by side, the panes are short for a tablet's height: held a little above the middle
                        // rather than against the top, with the empty space below
                        .then(if (sideBySide) Modifier.defaultMinSize(minHeight = viewportHeight * 0.8f) else Modifier)
                        .padding(top = if (isShort) 10.dp else if (room.isLarge) 12.dp else 4.dp, bottom = 12.dp),
                    contentAlignment = if (sideBySide) BiasAlignment(0f, -0.4f) else Alignment.TopCenter
                ) {
                    if (sideBySide) {
                        // A tablet in landscape: the songs sit beside the cards rather than far below them
                        Row(
                            modifier = Modifier
                                .widthIn(max = 1120.dp)
                                .fillMaxWidth(0.96f),
                            horizontalArrangement = Arrangement.spacedBy(40.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(1.3f),
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                transcribeCards()
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                RecentSongsSection(songs = recentSongs, onSongSelect = onSongSelect, showHeaderGap = false)
                            }
                        }
                    } else {
                        Column(
                            // Capped so cards don't stretch into long, thin strips on a tablet
                            modifier = Modifier
                                .widthIn(max = 680.dp)
                                .fillMaxWidth(0.9f),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            transcribeCards()
                            if (recentSongs.isNotEmpty()) {
                                RecentSongsSection(songs = recentSongs, onSongSelect = onSongSelect)
                            }
                        }
                    }
                }
            }

            // Room to scroll the Transcribe button above the keyboard, which covers the screen rather than shrinking it.
            Spacer(Modifier.height(with(density) { keyboardOverlapPx.toDp() }))
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) { data ->
            AppSnackbar(data)
        }
    }
}
