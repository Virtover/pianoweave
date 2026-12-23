package com.lumenchord.pianoweave.ui.viewmodel

import com.lumenchord.pianoweave.str
import com.lumenchord.pianoweave.R
import android.content.Context
import androidx.lifecycle.viewModelScope
import com.lumenchord.pianoweave.api.DeveloperJobDetails
import com.lumenchord.pianoweave.api.PianoApiFactory
import com.lumenchord.pianoweave.api.TranscriptionStatusResponse
import com.lumenchord.pianoweave.ui.components.developer.DeveloperAdStore
import com.lumenchord.pianoweave.util.AppPrefs
import com.lumenchord.pianoweave.util.LauncherIcon
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.lumenchord.pianoweave.ui.components.developer.parseDeveloperAds
import retrofit2.HttpException

/**
 * A job as a developer saw it last: the server's status plus [DeveloperJobDetails], kept for the developer panel.
 * [details] is null for a job the server didn't describe (an account that isn't a developer's, an older server).
 */
data class DeveloperJobSnapshot(
    val jobId: String,
    val status: String,
    val progress: Float,
    val backend: String?,
    val mode: String?,
    val errorCode: String?,
    val details: DeveloperJobDetails?
)

/**
 * Developer accounts: the server's administrator makes an account a developer's (admin web page, or
 * `python -m app.admin user <who> developer on`). The balance then says `developer: true`; the server never charges
 * its jobs, so the app shows unlimited credits, skips its own balance check, and offers the developer extras.
 */
internal fun PianoWeaveViewModel.loadDeveloperPreferences(context: Context) {
    isDeveloperBackgroundEnabled = AppPrefs.get(context).getBoolean(AppPrefs.IS_DEVELOPER_BACKGROUND_ENABLED, true)
    isDeveloperIdleFunEnabled = AppPrefs.get(context).getBoolean(AppPrefs.IS_DEVELOPER_IDLE_FUN_ENABLED, true)
}

internal fun PianoWeaveViewModel.setDeveloperBackgroundEnabledImpl(context: Context, enabled: Boolean) {
    isDeveloperBackgroundEnabled = enabled
    AppPrefs.get(context).edit().putBoolean(AppPrefs.IS_DEVELOPER_BACKGROUND_ENABLED, enabled).apply()
    if (isDeveloper) LauncherIcon.requestDeveloper(context, wantsDeveloperIcons)
}

internal fun PianoWeaveViewModel.setDeveloperIdleFunEnabledImpl(context: Context, enabled: Boolean) {
    isDeveloperIdleFunEnabled = enabled
    AppPrefs.get(context).edit().putBoolean(AppPrefs.IS_DEVELOPER_IDLE_FUN_ENABLED, enabled).apply()
}

/** Maxwell and the idle notice: a developer's, with either background, unless switched off. */
val PianoWeaveViewModel.wantsDeveloperIdleFun: Boolean
    get() = isDeveloper && isDeveloperIdleFunEnabled

/**
 * The developer look: the cat background, the cat logo and the cat launcher icon, together. A developer who picks
 * the regular background gets the regular icons too; the developer extras (unlimited credits, the panel) stay.
 */
val PianoWeaveViewModel.wantsDeveloperIcons: Boolean
    get() = isDeveloper && isDeveloperBackgroundEnabled

/** Called with every job status: a developer's panel shows the latest. */
internal fun PianoWeaveViewModel.rememberDeveloperJob(job: TranscriptionStatusResponse) {
    if (!isDeveloper) return
    developerLastJob = DeveloperJobSnapshot(
        jobId = job.job_id,
        status = job.status,
        progress = job.progress,
        backend = job.backend,
        mode = job.mode,
        errorCode = job.errorCode,
        details = job.developer
    )
}

/**
 * The server's developer ads (DeveloperAdStore), for the idle ads; a server without them (404) leaves only the
 * app's own. Never shown as an error: they are a joke.
 */
internal fun PianoWeaveViewModel.refreshDeveloperAdsImpl(context: Context, force: Boolean = false) {
    if (!isDeveloper) return
    val url = activeServerUrl
    viewModelScope.launch {
        DeveloperAdStore.refresh(
            context = context.applicationContext,
            serverUrl = url,
            force = force,
            fetchList = {
                val body = executeServerCallImpl(context, url) { authHeader ->
                    PianoApiFactory.getApi(url).getDeveloperAds(authHeader = authHeader)
                }
                withContext(Dispatchers.IO) { parseDeveloperAds(body) }
            },
            fetchImage = { id ->
                executeServerCallImpl(context, url) { authHeader ->
                    PianoApiFactory.getApi(url).getDeveloperAdImage(id, authHeader = authHeader)
                }
            }
        )
    }
}

/** Asks the server for its queues and workers. A 403 means the account is no longer a developer's. */
internal fun PianoWeaveViewModel.refreshDeveloperServerStateImpl(context: Context) {
    if (!isDeveloper || isLoadingDeveloperServerState) return
    val url = activeServerUrl
    isLoadingDeveloperServerState = true
    viewModelScope.launch {
        try {
            developerServerState = executeServerCallImpl(context, url) { authHeader ->
                PianoApiFactory.getApi(url).getDeveloperServerState(authHeader = authHeader)
            }
            developerServerError = null
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (e is HttpException && e.code() == 403) {
                // Ended on the server meanwhile: the balance tells the rest of the app
                developerServerError = str(R.string.developer_ended)
                showDeveloperPanel = false
                refreshUserBalanceImpl(context)
            } else {
                developerServerError = str(R.string.developer_unreachable, e.message ?: e.javaClass.simpleName)
            }
        } finally {
            isLoadingDeveloperServerState = false
        }
    }
}
