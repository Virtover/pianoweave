package com.lumenchord.pianoweave.update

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
}
