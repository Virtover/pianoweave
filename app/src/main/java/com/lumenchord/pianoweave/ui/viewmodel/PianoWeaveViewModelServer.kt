package com.lumenchord.pianoweave.ui.viewmodel

import com.lumenchord.pianoweave.plural
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.midi.PianoLevels
import android.app.Activity
import android.content.Context
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.viewModelScope
import com.lumenchord.pianoweave.api.ConnectionErrors
import com.lumenchord.pianoweave.api.MaintenanceNotice
import com.lumenchord.pianoweave.api.PianoApiFactory
import com.lumenchord.pianoweave.api.ServerMaintenance
import com.lumenchord.pianoweave.api.UserBalanceResponse
import com.lumenchord.pianoweave.api.videoLimit
import com.lumenchord.pianoweave.api.config.AppConfig
import com.lumenchord.pianoweave.api.config.DebugServerChoice
import com.lumenchord.pianoweave.api.config.DebugServerSettings
import com.lumenchord.pianoweave.api.config.PrefsDebugServerStore
import com.lumenchord.pianoweave.util.isDebuggable
import com.lumenchord.pianoweave.auth.GoogleAuthManager
import com.lumenchord.pianoweave.billing.AccountTitle
import com.lumenchord.pianoweave.billing.RememberedAccountTitle
import com.lumenchord.pianoweave.billing.buildBilling
import com.lumenchord.pianoweave.billing.offeredProviders
import com.lumenchord.pianoweave.ui.theme.AppThemeManager
import com.lumenchord.pianoweave.midi.MidiInputManager
import com.lumenchord.pianoweave.ui.components.developer.DeveloperAdStore
import com.lumenchord.pianoweave.util.AccountProgress
import com.lumenchord.pianoweave.util.AppPrefs
import com.lumenchord.pianoweave.util.LauncherIcon
import com.lumenchord.pianoweave.util.Connectivity
import com.lumenchord.pianoweave.util.SecretStore
import com.lumenchord.pianoweave.util.findActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.util.UUID

/** Servers from before `result_retention_seconds` kept finished jobs for a fixed hour. */
private const val LEGACY_RESULT_RETENTION_SECONDS = 3600L

internal fun PianoWeaveViewModel.formatRetentionTimeImpl(seconds: Long? = resultRetentionSeconds): String {
    val s = seconds ?: LEGACY_RESULT_RETENTION_SECONDS
    val days = s / 86400
    val hours = s / 3600
    val mins = s / 60
    return when {
        days >= 1 && s % 86400 == 0L -> plural(R.plurals.retention_days, days.toInt())
        hours >= 1 -> plural(R.plurals.retention_hours, hours.toInt())
        mins >= 1 -> plural(R.plurals.retention_minutes, mins.toInt())
        else -> plural(R.plurals.retention_seconds, s.toInt())
    }
}

internal fun PianoWeaveViewModel.getOrCreateUserIdImpl(context: Context): String {
    if (userId.isNotBlank()) return userId
    val prefs = AppPrefs.get(context)
    val id = prefs.getString(AppPrefs.USER_ID, null).takeUnless { it.isNullOrBlank() }
        ?: UUID.randomUUID().toString().also { prefs.edit().putString(AppPrefs.USER_ID, it).apply() }
    userId = id
    return id
}

/** Checks [url]'s /health; [onError] receives the failure when no answer came at all. */
internal suspend fun PianoWeaveViewModel.testServerConnectionImpl(
    url: String,
    onError: (Exception) -> Unit = {}
): ServerStatus = withContext(Dispatchers.IO) {
    if (url.isBlank()) return@withContext ServerStatus.OFFLINE
    try {
        val api = PianoApiFactory.getApi(url)
        val response = api.checkHealth()
        when {
            // The saved password, if any, went along: this means it's missing or wrong
            PianoApiFactory.isServerPasswordRequired(response.code(), response.headers()) -> ServerStatus.PASSWORD_REQUIRED
            // Only the API's own /health answer counts: a proxy in front of a down server still answers
            // (Cloudflare Tunnel with 502/530), and so does any other site at a mistyped address (404)
            response.isSuccessful -> ServerStatus.ONLINE
            else -> ServerStatus.OFFLINE
        }
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        onError(e)
        if (!isOnline()) ServerStatus.NO_INTERNET else ServerStatus.OFFLINE
    }
}

/** What the startup connection dialog should explain for [status], or null when the server is usable. */
private fun PianoWeaveViewModel.connectionProblemFor(status: ServerStatus, error: Exception?): ServerConnectionProblem? {
    val notice = ServerMaintenance.notice
    return when (status) {
        ServerStatus.ONLINE, ServerStatus.CHECKING, ServerStatus.UNKNOWN -> null
        ServerStatus.PASSWORD_REQUIRED -> ServerConnectionProblem.PasswordRequired
        ServerStatus.NO_INTERNET -> ServerConnectionProblem.NoInternet
        ServerStatus.OFFLINE ->
            if (notice != null && notice.hasStarted(System.currentTimeMillis() / 1000)) {
                ServerConnectionProblem.Maintenance(notice)
            } else {
                ServerConnectionProblem.Unreachable(error?.let { connectionMessage(it) })
            }
    }
}

private fun PianoWeaveViewModel.isOnline(): Boolean = appContext?.let(Connectivity::isOnline) ?: true

/**
 * [ConnectionErrors.message] for a request that got no answer: from the selected server, or from [target]
 * (such as "Google Drive"). Null if [e] is not a connection failure.
 */
internal fun PianoWeaveViewModel.connectionMessage(e: Throwable, target: String? = null): String? =
    if (target != null) ConnectionErrors.message(e, isOnline(), target)
    else ConnectionErrors.message(e, isOnline(), isCustomServer = !isUsingDefaultServer)

private val ServerStatus.isUnreachable get() = this == ServerStatus.OFFLINE || this == ServerStatus.NO_INTERNET

internal fun PianoWeaveViewModel.startAutoReconnectImpl(context: Context? = null) {
    if (context != null) {
        appContext = context.applicationContext
    }
    if (autoReconnectJob?.isActive == true) return
    autoReconnectJob = viewModelScope.launch {
        while (serverStatus.isUnreachable) {
            delay(reconnectIntervalMs(ServerMaintenance.notice))
            if (!serverStatus.isUnreachable) break
            val targetContext = appContext ?: context
            checkServerHealthAndInfoImpl(targetContext, isUserAction = false, fromAutoReconnect = true)
        }
    }
}

internal fun PianoWeaveViewModel.checkServerHealthAndInfoImpl(
    context: Context? = null,
    isUserAction: Boolean = false,
    fromAutoReconnect: Boolean = false
) {
    if (context != null) {
        appContext = context.applicationContext
    }
    if (!fromAutoReconnect) {
        autoReconnectJob?.cancel()
        autoReconnectJob = null
    }

    val url = activeServerUrl
    // Another server's arrangements say nothing about this one; rechecks of the same server keep them,
    // so its texts don't flicker while it reconnects
    if (url != arrangementInfoServerUrl) {
        supportsArrangement = false
        supportsEnsemble = false
        supportsTrimming = false
    }
    ServerMaintenance.watch(url)
    startMaintenanceWatch()
    // A changed server brings its own announcements (and the official server's, for a custom one)
    (context ?: appContext)?.let { refreshAnnouncementsImpl(it) }
    // Only the newest check counts: typing a server URL checks on every key, and an older check
    // answering last would otherwise show the status of a half-typed address
    serverCheckJob?.cancel()
    // The check MainActivity runs on opening; the earlier one from loadPreferences has no Activity
    val isStartupCheck = isInitialConnection && context is Activity
    serverCheckJob = viewModelScope.launch {
        serverStatus = ServerStatus.CHECKING
        var connectError: Exception? = null
        serverStatus = testServerConnectionImpl(url) { connectError = it }
        val targetContext = context ?: appContext
        if (serverStatus == ServerStatus.ONLINE) {
            autoReconnectJob?.cancel()
            autoReconnectJob = null
            if (targetContext != null) {
                try {
                    val api = PianoApiFactory.getApi(url)
                    val info = api.getServerInfo()
                    ServerMaintenance.onNotice(url, info.maintenance)
                    serverInfoUrl = url
                    serverInfoReadAt = android.os.SystemClock.elapsedRealtime()
                    isServerInfoStale = false
                    serverInfoRetryJob?.cancel()
                    billingProviders = info.offeredProviders()
                    serverOffers = buildBilling.offers(info)
                    subscriptionPlans = buildBilling.plans(info)
                    resultRetentionSeconds = info.resultRetentionSeconds
                    maxUploadSizeMb = info.maxUploadSizeMb
                    supportsEnsemble = info.ensemble == true
                    // An old server's piano arrangements; a server with ensembles never offers them
                    supportsArrangement = info.arrangement == true && !supportsEnsemble
                    supportsTrimming = info.trimming == true
                    PianoLevels.remember(AppPrefs.get(targetContext), url, info.pianoLevels == true)
                    supportsSheetMusic = info.sheetMusic == true
                    sheetRevisions = com.lumenchord.pianoweave.sheet.Revisions.read(info.sheetMusicRevisions).takeIf { supportsSheetMusic }
                    prefetchSheetMusicImpl(targetContext)
                    arrangementInfoServerUrl = url
                    serverMaxVideoLengthMinutes = info.maxVideoLengthMinutes
                    freeMinutes = info.freeMinutes ?: 0
                    freeMinutesPeriod = info.freeMinutesPeriod
                    if (PianoApiFactory.isOfficialServer(url)) {
                        rememberOfficialServerBilled(isBilledServer)
                        rememberSupportMessage(info.supportMessage)
                    }


                    if (isBilledServer) {
                        if (isGoogleSignedIn) {
                            refreshUserBalanceImpl(targetContext)
                            // Billing is known only now; a link or file chosen before has no cost yet
                            if (estimatedCostCredits == null) recalculateCostImpl()
                        } else if (isUserAction) {
                            signInWithGoogleImpl(targetContext, isAutoSignIn = true, onResult = null)
                        } else if (context is Activity &&
                            !AppPrefs.get(context).getBoolean(AppPrefs.HAS_PROMPTED_BILLED_SERVER_SIGN_IN, false)
                        ) {
                            // First ever connection to a billed server: offer sign-in once. Needs an
                            // Activity for the account picker, so background reconnects wait for the next check.
                            // MainActivity shows it after the first-open tutorial and permission request.
                            pendingBilledServerSignInOffer = true
                        } else {
                            userCredits = null
                        }
                    }
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    val passwordRequired = PianoApiFactory.isServerPasswordRequired(e)
                    if (keepsServerInfoOnFailure(sameServer = serverInfoUrl == url, passwordRequired = passwordRequired)) {
                        // A restart or a proxy error, not a different server: the plans, packs, balance and
                        // subscription it showed stay, and server-info is asked for again shortly
                        isServerInfoStale = true
                        retryServerInfoSoon(targetContext)
                    } else {
                        billingProviders = emptySet()
                        subscriptionPlans = emptyList()
                        maxUploadSizeMb = null
                        supportsArrangement = false
                        supportsEnsemble = false
                        supportsTrimming = false
                    }
                    if (passwordRequired) serverStatus = ServerStatus.PASSWORD_REQUIRED
                }
            }
        } else if (serverStatus.isUnreachable) {
            startAutoReconnectImpl(targetContext)
        }
        // Explained once on opening; while that dialog is up, later checks (auto-reconnect, "Try again")
        // keep it current and close it once the server is back
        if (isStartupCheck || startupConnectionProblem != null) {
            isInitialConnection = false
            startupConnectionProblem = connectionProblemFor(serverStatus, connectError)
        }
    }
    refreshOfficialServerBilling()
    (context ?: appContext)?.let { refreshAccountTitleImpl(it) }
}

/**
 * How often to look for the server while it cannot be reached. After an announced shutdown it stays
 * offline for a while, so it is checked only now and then.
 */
private fun reconnectIntervalMs(notice: MaintenanceNotice?): Long {
    val nowSec = System.currentTimeMillis() / 1000
    return if (notice != null && notice.isShutdown && notice.hasStarted(nowSec)) 60_000L else 10_000L
}

/**
 * While a restart or shutdown is announced, asks the server now and then, so the notice follows a
 * reschedule or cancellation and disappears once the server is back. Nothing runs while none is pending.
 */
private fun PianoWeaveViewModel.startMaintenanceWatch() {
    if (maintenanceWatchJob?.isActive == true) return
    maintenanceWatchJob = viewModelScope.launch {
        while (true) {
            val notice = ServerMaintenance.notice ?: snapshotFlow { ServerMaintenance.notice }.filterNotNull().first()
            val nowSec = System.currentTimeMillis() / 1000
            delay(
                when {
                    !notice.hasStarted(nowSec) -> 30_000L
                    notice.isShutdown -> 60_000L
                    else -> 10_000L
                }
            )
            val url = activeServerUrl
            try {
                val info = PianoApiFactory.getApi(url).getServerInfo()
                ServerMaintenance.onNotice(url, info.maintenance)
                // Back after the restart or shutdown: reload everything that failed meanwhile, and server-info even where
                // nothing failed, as a restart is how a server takes new code (newer sheet music, other plans)
                if (reloadsAfterMaintenance(notice.hasStarted(System.currentTimeMillis() / 1000), ServerMaintenance.notice != null, serverStatus == ServerStatus.ONLINE))
                    checkServerHealthAndInfoImpl(appContext)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
            }
        }
    }
}

/** Asks the official server whether it bills, also while a custom server is selected (see [PianoWeaveViewModel.canShowSupport]). */
private fun PianoWeaveViewModel.refreshOfficialServerBilling() {
    // With the official server selected, its server-info above already answers this; otherwise asked once a run
    if (hasCheckedOfficialBillingThisRun || isUsingDefaultServer) return
    val officialUrl = defaultServerUrl.takeIf { it.isNotBlank() } ?: return
    viewModelScope.launch {
        try {
            val info = PianoApiFactory.getApi(officialUrl).getServerInfo()
            rememberOfficialServerBilled(info.offeredProviders().isNotEmpty())
            rememberSupportMessage(info.supportMessage)
        } catch (_: Exception) {
            // Unreachable: the last known answer stands (the Support pill doesn't vanish with the connection)
        }
    }
}

/**
 * Asks the official server for the signed-in account's title, unless its balance answers that (the official server
 * selected and billing). Only the official server ever gets the Google identity, and no sign-in is started for this.
 * A refused token or any failure keeps the title shown; only a successful answer replaces it.
 */
internal fun PianoWeaveViewModel.refreshAccountTitleImpl(context: Context, force: Boolean = false) {
    if (!isGoogleSignedIn) return
    // Server checks repeat (reconnects, a typed URL): the title is asked for at most every two minutes
    val now = android.os.SystemClock.elapsedRealtime()
    if (!force && accountTitleAskedAt != 0L && now - accountTitleAskedAt < 120_000L) return
    if (isUsingDefaultServer && isBilledServer) return
    val officialUrl = defaultServerUrl.takeIf { it.isNotBlank() } ?: return
    if (!PianoApiFactory.isOfficialServer(officialUrl)) return
    accountTitleJob?.cancel()
    accountTitleAskedAt = now
    val email = googleUserEmail
    accountTitleJob = viewModelScope.launch {
        try {
            val answer = executeServerCallImpl(context, officialUrl) { authHeader ->
                PianoApiFactory.getApi(officialUrl).getAccountTitle(authHeader = authHeader ?: return@executeServerCallImpl null)
            } ?: return@launch
            // Signed out or another account meanwhile: this answer is not theirs
            if (!isGoogleSignedIn || !googleUserEmail.equals(email, ignoreCase = true)) return@launch
            rememberAccountTitle(context, answer.toTitle())
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            // Unreachable, 401 or 503: the remembered title stands
        }
    }
}

/** Takes a successful answer about the signed-in account's title (null: none) and remembers it with the account. */
internal fun PianoWeaveViewModel.rememberAccountTitle(context: Context, answer: AccountTitle?) {
    val remembered = RememberedAccountTitle.after(googleUserEmail, answer)
    rememberedAccountTitle = remembered
    AppPrefs.get(context).edit().apply {
        if (remembered == null) remove(AppPrefs.ACCOUNT_TITLE) else putString(AppPrefs.ACCOUNT_TITLE, remembered.toJson())
    }.apply()
}

internal fun PianoWeaveViewModel.startBalanceTicker(context: Context) {
    balanceTickerJob?.cancel()
    balanceTickerJob = viewModelScope.launch {
        while (isBilledServer) {
            val nextGrant = freeMinutesNextGrantAt
            if (nextGrant != null && nextGrant > 0) {
                val nowSec = System.currentTimeMillis() / 1000
                val remaining = (nextGrant - nowSec).coerceAtLeast(0L)
                freeMinutesSecondsUntilNextGrant = remaining
                if (remaining <= 0L) {
                    refreshUserBalanceImpl(context)
                    delay(10000)
                    continue
                }
            }
            delay(1000)
        }
    }
}

internal fun PianoWeaveViewModel.refreshUserBalanceImpl(context: Context) {
    if (!isBilledServer || !isGoogleSignedIn) {
        userCredits = null
        return
    }
    viewModelScope.launch { loadUserBalance(context) }
}

/** Asks the server for the balance and shows it; returns it, or null if the server couldn't be asked. */
internal suspend fun PianoWeaveViewModel.loadUserBalance(context: Context): Int? {
    if (!isBilledServer || !isGoogleSignedIn) {
        userCredits = null
        return null
    }
    val url = activeServerUrl
    val uId = getOrCreateUserIdImpl(context)
    return try {
        val balance = executeServerCallImpl(context, url) { authHeader ->
            val api = PianoApiFactory.getApi(url)
            api.getUserBalance(
                authHeader = authHeader,
                userId = if (authHeader == null) uId else null
            )
        }
        applyBalance(context, balance)
        buildBilling.recover(this, context)
        balance.minutes
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        null
    }
}

/** Shows [balance], the whole answer of the balance endpoint (also part of a subscription's verification). */
internal fun PianoWeaveViewModel.applyBalance(context: Context, balance: UserBalanceResponse) {
    userCredits = balance.minutes
    // After the total, whose setter would otherwise take a drop out of this exact value
    freeCredits = balance.monthlyMinutes?.takeIf { balance.paidMinutes != null }
    freeMinutesSecondsUntilNextGrant = balance.freeMinutesSecondsUntilNextGrant
    freeMinutesNextGrantAt = balance.freeMinutesNextGrantAt
    isDeveloper = balance.developer == true
    activeSubscription = balance.subscription?.takeIf { !it.productId.isNullOrBlank() }
    isUnlimitedPlan = balance.unlimited == true
    isGrantedUnlimited = balance.grantedUnlimited == true
    // The official server's balance is also its answer about the account's title
    if (PianoApiFactory.isOfficialServer(activeServerUrl)) {
        rememberAccountTitle(context, AccountTitle.of(balance.title, balance.titleReason, balance.grantedUnlimited))
    }
    isUnlimitedHeavyUse = balance.unlimitedHeavyUse == true
    userVideoLimit = balance.videoLimit
    billingAccountId = balance.userId.takeIf { (it as String?)?.isNotBlank() == true }
    LauncherIcon.requestDeveloper(context, wantsDeveloperIcons)
    // At most every 10 minutes; the first balance of a developer reads them at once
    if (isDeveloper) refreshDeveloperAdsImpl(context) else DeveloperAdStore.clear()
    startBalanceTicker(context)
}

internal fun PianoWeaveViewModel.loadPreferencesImpl(context: Context) {
    AccountProgress.migrate(context)
    val prefs = AppPrefs.get(context)
    getOrCreateUserIdImpl(context)
    isStrikeOverlayEnabled = prefs.getBoolean(AppPrefs.IS_STRIKE_OVERLAY_ENABLED, true)
    loadDisplayPreferences(context)
    isKeyboardSoundEnabled = prefs.getBoolean(AppPrefs.IS_KEYBOARD_SOUND_ENABLED, true)
    MidiInputManager.isSoundEnabled = isKeyboardSoundEnabled
    isMidiOutputEnabled = prefs.getBoolean(AppPrefs.IS_MIDI_OUTPUT_ENABLED, true)
    MidiInputManager.isOutputEnabled = isMidiOutputEnabled
    isMetronomeEnabled = prefs.getBoolean(AppPrefs.IS_METRONOME_ENABLED, false)
    isCountInEnabled = prefs.getBoolean(AppPrefs.IS_COUNT_IN_ENABLED, false)
    isMetronomeLeadInSilent = prefs.getBoolean(AppPrefs.IS_METRONOME_LEAD_IN_SILENT, false)
    loadVoicePreferences(context)
    loadDeveloperPreferences(context)
    // A theme merged into another resolves to its replacement, so the picker shows it as selected
    selectedThemeId = AppThemeManager.resolveId(prefs.getString(AppPrefs.SELECTED_THEME_ID, null)) ?: AppThemeManager.defaultTheme.id
    isIgnoringAccountProgress = AccountProgress.isIgnoringAccount(context)
    reloadProgressImpl(context)
    topBarSpeed = prefs.getFloat(AppPrefs.TOP_BAR_SPEED, 1.0f)
    isCloudSyncEnabled = prefs.getBoolean(AppPrefs.IS_CLOUD_SYNC_ENABLED, false)
    hasCloudSyncError = prefs.getBoolean(AppPrefs.HAS_CLOUD_SYNC_ERROR, false)
    cloudSyncError = prefs.getString(AppPrefs.CLOUD_SYNC_ERROR, null)

    googleToken = GoogleAuthManager.getSavedToken(context) ?: ""
    googleUserEmail = GoogleAuthManager.getSavedEmail(context) ?: ""
    rememberedAccountTitle = RememberedAccountTitle.fromJson(prefs.getString(AppPrefs.ACCOUNT_TITLE, null))
    customGoogleClientId = prefs.getString(AppPrefs.CUSTOM_GOOGLE_CLIENT_ID, "") ?: ""
    savedUnauthenticatedServerUrl = prefs.getString(AppPrefs.LAST_BILLED_SERVER_UNAUTHENTICATED, "") ?: ""
    isInitialConnection = true

    defaultServerUrl = try {
        AppConfig.initialize(context)
        AppConfig.getConfig().baseUrl
    } catch (_: Exception) {
        ""
    }
    supportMeLink = AppConfig.getConfigOrNull()?.supportMeLink
    if (context.isDebuggable) {
        // The config's own dev defaults are for a never-saved choice, so the official config is not the dev one
        val saved = DebugServerSettings.load(PrefsDebugServerStore(context), AppConfig.getConfigOrNull())
        debugServerEnabled = saved.enabled
        debugServerUrl = saved.url
        debugServerName = saved.name
        debugServerPassword = saved.password
    }
    isOfficialServerBilled = if (prefs.contains(AppPrefs.OFFICIAL_SERVER_BILLED)) prefs.getBoolean(AppPrefs.OFFICIAL_SERVER_BILLED, true) else null
    supportMessage = prefs.getString(AppPrefs.SUPPORT_MESSAGE, null)
    isCustomServer = prefs.getBoolean(AppPrefs.USE_CUSTOM_SERVER, false)
    customServerUrl = prefs.getString(AppPrefs.CUSTOM_SERVER_URL, "") ?: ""
    customServerPassword = SecretStore.get(context, AppPrefs.CUSTOM_SERVER_PASSWORD).orEmpty()

    // Schedule background retries for any pending purchase verifications across app restarts
    buildBilling.onAppStart(context)

    if (context.findActivity() != null) {
        checkServerHealthAndInfoImpl(context, isUserAction = false)
    }
}

internal fun PianoWeaveViewModel.openShopImpl(context: Context) {
    // A refresh that failed earlier (e.g. during a restart) is tried again, so the shop shows current plans
    if (isServerInfoStale) checkServerHealthAndInfoImpl(context)
    shopSelectedTab = null
    withEnsuredSignInImpl(context) { showShopDialog = true }
}

/**
 * True if a failed server-info read should keep what the same server said last time: a restart, a timeout or a
 * proxy error says nothing about its plans or billing. A different server, or one that now wants a password, starts
 * from nothing.
 */
internal fun keepsServerInfoOnFailure(sameServer: Boolean, passwordRequired: Boolean): Boolean = sameServer && !passwordRequired

/** How long to wait before asking for server-info again after a failed read. */
private const val SERVER_INFO_RETRY_MS = 15_000L

/** Asks for server-info again in a while, until it is read (the server is back after a restart). */
private fun PianoWeaveViewModel.retryServerInfoSoon(context: Context?) {
    if (serverInfoRetryJob?.isActive == true) return
    serverInfoRetryJob = viewModelScope.launch {
        delay(SERVER_INFO_RETRY_MS)
        if (isServerInfoStale) checkServerHealthAndInfoImpl(context ?: appContext)
    }
}

/** Throttle of [refreshServerStateOnResumeImpl], so switching apps back and forth doesn't flood the server. */
private const val RESUME_REFRESH_MS = 30_000L
/** Server-info older than this is read again on returning to the app: a server updated meanwhile shows what it offers now. */
internal const val SERVER_INFO_MAX_AGE_MS = 15 * 60_000L

/**
 * Whether server-info is read again on returning to the app: the last read failed, or it is older than
 * [SERVER_INFO_MAX_AGE_MS] (an app kept open for days would otherwise never see a server's new sheet music). Never read
 * ([readAt] 0): the start's own check is under way.
 */
internal fun serverInfoNeedsReading(stale: Boolean, readAt: Long, now: Long): Boolean =
    stale || readAt != 0L && now - readAt >= SERVER_INFO_MAX_AGE_MS

/**
 * Whether server-info is read again once a maintenance notice's server answers: always after a restart or shutdown that
 * had begun and is over (its new code may offer more), and while the server isn't marked online.
 */
internal fun reloadsAfterMaintenance(hadStarted: Boolean, noticeLeft: Boolean, online: Boolean): Boolean =
    !online || hadStarted && !noticeLeft

/**
 * On returning to the app: server-info if the last read failed or is old, else the balance, so a plan changed or a
 * server restarted meanwhile shows as it is now.
 */
internal fun PianoWeaveViewModel.refreshServerStateOnResumeImpl(context: Context) {
    val now = android.os.SystemClock.elapsedRealtime()
    if (lastResumeRefreshAt != 0L && now - lastResumeRefreshAt < RESUME_REFRESH_MS) return
    lastResumeRefreshAt = now
    when {
        serverInfoNeedsReading(isServerInfoStale, serverInfoReadAt, now) -> checkServerHealthAndInfoImpl(context)
        serverStatus == ServerStatus.ONLINE && isBilledServer && isGoogleSignedIn -> refreshUserBalanceImpl(context)
    }
}

/** Saves the custom server's password (blank removes it) and checks the server again with it. */
internal fun PianoWeaveViewModel.updateServerPasswordImpl(context: Context, password: String) {
    if (isLoading) return
    customServerPassword = password
    SecretStore.put(context, AppPrefs.CUSTOM_SERVER_PASSWORD, password)
    if (isCustomServer) checkServerHealthAndInfoImpl(context, isUserAction = true)
}

internal fun PianoWeaveViewModel.updateServerSettingsImpl(context: Context, useCustom: Boolean, customUrl: String, customClientId: String = customGoogleClientId) {
    if (isLoading) return
    var formattedUrl = customUrl.trim()
    if (formattedUrl.isNotEmpty()) {
        if (!formattedUrl.startsWith("http://") && !formattedUrl.startsWith("https://")) {
            formattedUrl = "http://$formattedUrl"
        }
        if (!formattedUrl.endsWith("/")) {
            formattedUrl = "$formattedUrl/"
        }
    }
    isCustomServer = useCustom
    customServerUrl = formattedUrl
    customGoogleClientId = customClientId.trim()

    showShopDialog = false
    userCredits = null
    serverOffers = emptyList()
    subscriptionPlans = emptyList()
    billingProviders = emptySet()

    AppPrefs.get(context).edit()
        .putBoolean(AppPrefs.USE_CUSTOM_SERVER, useCustom)
        .putString(AppPrefs.CUSTOM_SERVER_URL, formattedUrl)
        .putString(AppPrefs.CUSTOM_GOOGLE_CLIENT_ID, customGoogleClientId)
        .apply()

    checkServerHealthAndInfoImpl(context, isUserAction = true)
}

/**
 * Debug builds only: makes the official server the dev server at [url] (named [name]) when [enabled], or the real
 * one again, and connects to it. Everything about the old official server (balance, offers, its billing answer) is
 * dropped, as for any change of server.
 */
internal fun PianoWeaveViewModel.setDebugServerImpl(
    context: Context,
    enabled: Boolean,
    url: String,
    name: String,
    password: String
): DebugServerResult {
    if (!context.isDebuggable) return DebugServerResult.NotDebugBuild
    // Switching servers under a running job would send its polls to the other server
    if (isLoading) return DebugServerResult.Busy
    val saved = DebugServerSettings.save(PrefsDebugServerStore(context), DebugServerChoice(enabled, url, name, password))
    debugServerEnabled = saved.enabled
    debugServerUrl = saved.url
    debugServerName = saved.name
    debugServerPassword = saved.password
    // Another official server: its billing and its support text are asked afresh
    AppPrefs.get(context).edit().remove(AppPrefs.OFFICIAL_SERVER_BILLED).remove(AppPrefs.SUPPORT_MESSAGE).apply()
    supportMessage = null
    AppConfig.applyDebugServer(context)
    defaultServerUrl = AppConfig.getConfigOrNull()?.baseUrl.orEmpty()
    supportMeLink = AppConfig.getConfigOrNull()?.supportMeLink
    isOfficialServerBilled = null
    hasCheckedOfficialBillingThisRun = false

    showShopDialog = false
    userCredits = null
    serverOffers = emptyList()
    subscriptionPlans = emptyList()
    billingProviders = emptySet()
    checkServerHealthAndInfoImpl(context, isUserAction = true)
    return DebugServerResult.Saved
}

/** What saving the debug dev server option did. */
enum class DebugServerResult {
    /** Saved, applied, and the app reconnects to it. */
    Saved,
    /** Not saved: a transcription is running, and finishing or cancelling it comes first. */
    Busy,
    /** Not saved: only debug builds have the option. */
    NotDebugBuild
}
