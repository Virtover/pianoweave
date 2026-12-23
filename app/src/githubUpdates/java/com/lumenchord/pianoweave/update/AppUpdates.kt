package com.lumenchord.pianoweave.update

import com.lumenchord.pianoweave.str
import com.lumenchord.pianoweave.R
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.activity.result.ActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.lumenchord.pianoweave.BuildConfig
import com.lumenchord.pianoweave.billing.buildBilling
import com.lumenchord.pianoweave.util.AppPrefs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Updates from GitHub releases (builds with UPDATE_SOURCE=github): the latest release of UPDATE_REPOSITORY is read
 * at start and on returns, at most every 6 h ([UpdateSchedule]), with its ETag so an unchanged release costs no rate
 * limit. An asset `pianoweave-<billing>-<versionCode>.apk` for this build's billing provider and newer than this
 * version is offered in a dialog; "Later" keeps that version from being offered again. Accepting downloads it to the
 * cache, checks it is this app, newer and signed with the same certificates ([ApkInstaller]), and hands it to
 * Android's installer, whose prompt the user confirms. The file is deleted either way.
 *
 * The same entry points as the Play build's object, so MainActivity doesn't know which it has.
 */
object AppUpdates {
    private const val TAG = "AppUpdates"

    /** What Settings -> Debug -> "Simulate app update" does in this build. */
    const val SIMULATION_DESCRIPTION = "Ask GitHub now, ignoring the 6 h pause and Later"

    sealed interface State {
        data object Idle : State
        data class Offer(val update: UpdateCandidate) : State
        /** Android doesn't yet let this app install apps; the dialog sends the user to that setting. */
        data class NeedsPermission(val update: UpdateCandidate) : State
        data class Downloading(val update: UpdateCandidate, val progress: Float) : State
        data class Verifying(val update: UpdateCandidate) : State
        /** Handed to Android's installer; its prompt asks the user. */
        data class Installing(val update: UpdateCandidate) : State
        data class Failed(val message: String) : State
        /** Debug: a forced check found nothing newer. */
        data class NothingNewer(val message: String) : State
    }

    var state by mutableStateOf<State>(State.Idle)
        private set

    /** The installer's confirmation screen, started by [AppUpdateNotices] from the activity. */
    var pendingConfirmation by mutableStateOf<Intent?>(null)
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var started = false
    private var checking = false
    private var offeredThisRun = 0L
    private var downloadJob: Job? = null
    /** A [preview] is showing: the dialogs' buttons only step through it, nothing is downloaded or installed. */
    private var previewing = false
    /** Accepted while the install permission was missing; installed once it is given. */
    private var awaitingPermission: UpdateCandidate? = null

    /** Checks for a new release (when due) and offers it. Call once the startup prompts are done. */
    fun offerUpdate(activity: Activity, @Suppress("UNUSED_PARAMETER") launcher: ActivityResultLauncher<IntentSenderRequest>) {
        started = true
        check(activity.applicationContext, force = false)
    }

    /** On every return: carries on an accepted update once installing apps was allowed, else checks when due. */
    fun onResume(activity: Activity, @Suppress("UNUSED_PARAMETER") launcher: ActivityResultLauncher<IntentSenderRequest>) {
        if (!started) return
        val context = activity.applicationContext
        val waiting = awaitingPermission
        if (waiting != null && context.packageManager.canRequestPackageInstalls()) {
            awaitingPermission = null
            startDownload(context, waiting)
            return
        }
        check(context, force = false)
    }

    /** Play's update flow result; GitHub updates have none. */
    fun onFlowResult(@Suppress("UNUSED_PARAMETER") context: Context, @Suppress("UNUSED_PARAMETER") result: ActivityResult) = Unit

    /** Debug: asks GitHub at once, offering even a version answered "Later". */
    fun simulate(activity: Activity, @Suppress("UNUSED_PARAMETER") launcher: ActivityResultLauncher<IntentSenderRequest>) {
        started = true
        offeredThisRun = 0
        check(activity.applicationContext, force = true)
    }

    fun accept(context: Context, update: UpdateCandidate) {
        if (previewing) {
            state = State.Downloading(update, 0f)
            return
        }
        if (!context.packageManager.canRequestPackageInstalls()) {
            awaitingPermission = update
            state = State.NeedsPermission(update)
            return
        }
        startDownload(context.applicationContext, update)
    }

    /** "Later" (or the dialog closed): this version isn't offered again; a newer one is. */
    fun later(context: Context, update: UpdateCandidate) {
        if (!previewing) {
            AppPrefs.get(context).edit().putLong(AppPrefs.RELEASE_LATER_VERSION_CODE, update.versionCode).apply()
        }
        dismiss()
    }

    /** Opens Android's "Install unknown apps" page for this app; [onResume] carries on once it's allowed. */
    fun openInstallPermissionSettings(context: Context) {
        if (previewing) {
            dismiss()
            return
        }
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }.onFailure {
            awaitingPermission = null
            state = State.Failed(str(R.string.update_settings_not_opened))
        }
    }

    fun cancelPermission() {
        awaitingPermission = null
        dismiss()
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        dismiss()
    }

    /** Clears a shown message or a finished preview. */
    fun dismiss() {
        previewing = false
        state = State.Idle
    }

    /** A previewed state was shown in full (the install prompt's message): back to idle. */
    fun endPreview() {
        if (previewing) dismiss()
    }

    fun confirmationStarted() {
        pendingConfirmation = null
    }

    internal fun onInstallerNeedsUser(confirm: Intent) {
        pendingConfirmation = confirm
    }

    internal fun onInstallFinished(success: Boolean, message: String?) {
        state = when {
            success -> State.Idle
            // The user said no in Android's prompt: nothing to report
            message == null -> State.Idle
            else -> State.Failed(str(R.string.update_not_installed, message))
        }
    }

    /** Debug: the states of the offer, with a made-up release, one per call; nothing is downloaded or installed. */
    val PREVIEW_CASES = listOf(
        "Offer", "Downloading", "Verifying", "Install prompt", "Signature mismatch", "Allow installing apps"
    )

    fun preview(case: Int, currentVersionCode: Long) {
        downloadJob?.cancel()
        previewing = true
        val fake = UpdateCandidate(
            versionCode = currentVersionCode + 1,
            tag = "v9.9",
            title = "Piano Weave 9.9 (preview)",
            notes = "A made-up release to preview this dialog.\n\n- Faster transcriptions\n- A new theme\n- Fixes",
            asset = ReleaseAsset("pianoweave-${buildBilling.id}-${currentVersionCode + 1}.apk", "https://example.invalid/", 80_000_000)
        )
        state = when (PREVIEW_CASES[case % PREVIEW_CASES.size]) {
            "Offer" -> State.Offer(fake)
            "Downloading" -> State.Downloading(fake, 0.42f)
            "Verifying" -> State.Verifying(fake)
            "Install prompt" -> State.Installing(fake)
            "Signature mismatch" -> State.Failed("The update wasn't installed: signed by someone else")
            else -> State.NeedsPermission(fake)
        }
    }

    private fun check(context: Context, force: Boolean) {
        if (checking || state != State.Idle) return
        val repository = UpdateRepository.parse(BuildConfig.UPDATE_REPOSITORY) ?: return
        checking = true
        scope.launch {
            try {
                val prefs = AppPrefs.get(context)
                val now = System.currentTimeMillis()
                val due = force || UpdateSchedule.shouldCheck(
                    now,
                    prefs.getLong(AppPrefs.RELEASE_CHECKED_AT, 0),
                    prefs.getLong(AppPrefs.RELEASE_CHECK_NOT_BEFORE, 0)
                )
                if (due) fetch(context, repository, now)
                // From the last good answer too, so an update accepted before a restart (or the install
                // permission page, which may end the app) is offered again without asking GitHub
                val release = prefs.getString(AppPrefs.RELEASE_JSON, null)?.let(GithubReleases::parse)
                val current = currentVersionCode(context)
                val update = release?.let { GithubReleases.pickUpdate(it, buildBilling.id, current) }
                val later = prefs.getLong(AppPrefs.RELEASE_LATER_VERSION_CODE, 0)
                when {
                    update == null -> if (force) state = State.NothingNewer(str(R.string.update_nothing_newer, current))
                    state != State.Idle -> Unit
                    !force && (update.versionCode == later || update.versionCode == offeredThisRun) -> Unit
                    else -> {
                        offeredThisRun = update.versionCode
                        state = State.Offer(update)
                    }
                }
            } finally {
                checking = false
            }
        }
    }

    /** Asks GitHub for the latest release and keeps the answer, or pauses after a rate limit or failure. Silent. */
    private suspend fun fetch(context: Context, repository: String, now: Long) {
        val prefs = AppPrefs.get(context)
        val etag = prefs.getString(AppPrefs.RELEASE_ETAG, null)?.takeIf { prefs.contains(AppPrefs.RELEASE_JSON) }
        val result = withContext(Dispatchers.IO) { GithubClient.latestRelease(repository, etag) }
        val edit = prefs.edit()
        when (result) {
            is GithubClient.LatestResult.Fresh -> edit
                .putString(AppPrefs.RELEASE_JSON, result.json)
                .putString(AppPrefs.RELEASE_ETAG, result.etag)
                .putLong(AppPrefs.RELEASE_CHECKED_AT, now)
                .putInt(AppPrefs.RELEASE_RATE_LIMIT_STRIKES, 0)
            GithubClient.LatestResult.NotModified -> edit
                .putLong(AppPrefs.RELEASE_CHECKED_AT, now)
                .putInt(AppPrefs.RELEASE_RATE_LIMIT_STRIKES, 0)
            is GithubClient.LatestResult.RateLimited -> {
                val strikes = prefs.getInt(AppPrefs.RELEASE_RATE_LIMIT_STRIKES, 0) + 1
                Log.i(TAG, "Rate limited by GitHub ($strikes)")
                edit.putInt(AppPrefs.RELEASE_RATE_LIMIT_STRIKES, strikes).putLong(
                    AppPrefs.RELEASE_CHECK_NOT_BEFORE,
                    UpdateSchedule.afterRateLimit(now, strikes, result.retryAfterSeconds, result.resetEpochSeconds)
                )
            }
            is GithubClient.LatestResult.Failed -> {
                Log.i(TAG, "Release check failed: ${result.reason}")
                edit.putLong(AppPrefs.RELEASE_CHECK_NOT_BEFORE, now + UpdateSchedule.FAILURE_PAUSE_MS)
            }
        }
        edit.apply()
    }

    private fun startDownload(context: Context, update: UpdateCandidate) {
        downloadJob?.cancel()
        state = State.Downloading(update, 0f)
        downloadJob = scope.launch {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            // Only the file being installed is kept, and only until it is handed over
            dir.listFiles()?.forEach { it.delete() }
            val apk = File(dir, "update.apk")
            try {
                var lastShown = -1
                withContext(Dispatchers.IO) {
                    GithubClient.download(update.asset, apk, cancelled = { !downloadRunning() }) { fraction ->
                        val percent = (fraction * 100).toInt()
                        if (percent != lastShown) {
                            lastShown = percent
                            scope.launch { if (state is State.Downloading) state = State.Downloading(update, fraction) }
                        }
                    }
                }
                state = State.Verifying(update)
                val refusal = withContext(Dispatchers.IO) { ApkInstaller.refusal(context, apk, update.versionCode) }
                if (refusal != null) {
                    Log.w(TAG, "Refused the downloaded update: $refusal")
                    state = State.Failed(str(R.string.update_not_installed, refusal))
                    return@launch
                }
                withContext(Dispatchers.IO) { ApkInstaller.install(context, apk) }
                state = State.Installing(update)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Cancelled by the user: the download stops with an error of its own, nothing to report
                if (!currentCoroutineContext().isActive) return@launch
                Log.w(TAG, "Update failed", e)
                state = State.Failed(str(R.string.update_download_failed))
            } finally {
                // The installer session holds its own copy
                apk.delete()
            }
        }
    }

    private fun downloadRunning(): Boolean = downloadJob?.isActive != false

    private fun currentVersionCode(context: Context): Long {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
    }
}
