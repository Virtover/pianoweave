package com.lumenchord.pianoweave.update

import com.lumenchord.pianoweave.str
import com.lumenchord.pianoweave.R
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect

/** Play in-app update progress and the Restart prompt in [snackbarHost], and the debug simulation's stand-in sheet. */
@Composable
fun AppUpdateNotices(snackbarHost: SnackbarHostState) {
    val updateState = AppUpdates.state
    LaunchedEffect(updateState) {
        when (updateState) {
            AppUpdates.State.Downloading ->
                // Short and hideable: the download carries on in the background either way
                snackbarHost.showSnackbar(
                    str(R.string.update_play_downloading),
                    actionLabel = str(R.string.update_play_hide),
                    duration = SnackbarDuration.Short
                )
            AppUpdates.State.Downloaded -> {
                val result = snackbarHost.showSnackbar(
                    str(R.string.update_play_ready),
                    actionLabel = str(R.string.update_play_restart),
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
}
