package com.lumenchord.pianoweave.worker

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.lumenchord.pianoweave.api.PianoApiFactory
import com.lumenchord.pianoweave.billing.CheckoutCheck
import com.lumenchord.pianoweave.billing.Checkouts
import com.lumenchord.pianoweave.billing.NetworkCheckoutServer
import com.lumenchord.pianoweave.billing.PendingCheckoutStore
import com.lumenchord.pianoweave.util.AppPrefs
import java.util.concurrent.TimeUnit

/** Asks the server about pending payments in the background until each is paid, expired or too old to follow. */
class CheckoutStatusWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        // In a cold process: tells the official server apart (the token goes only there) and gives it its password
        PianoApiFactory.initializeInBackground(applicationContext)
        val store = PendingCheckoutStore.get(applicationContext)
        val checkouts = Checkouts(store, NetworkCheckoutServer(applicationContext))
        var unsettled = false
        for (entry in store.all()) {
            if (entry.sessionId == null || !PianoApiFactory.isOfficialServer(entry.serverUrl)) continue
            when (val check = checkouts.check(entry)) {
                is CheckoutCheck.Paid -> check.answer.fullBalance?.let { balance ->
                    AppPrefs.get(applicationContext).edit().putInt(AppPrefs.USER_CREDITS, balance.minutes).apply()
                }
                is CheckoutCheck.Waiting, is CheckoutCheck.NoAnswer -> unsettled = true
                // Another account's is asked about again when it signs in
                CheckoutCheck.Gone, CheckoutCheck.OtherAccount -> Unit
            }
        }
        return if (unsettled) Result.retry() else Result.success()
    }

    companion object {
        private const val WORK_NAME = "check_pending_checkouts"

        /** Starts following pending payments if there are any; a new schedule starts its backoff afresh. */
        fun schedule(context: Context) {
            if (PendingCheckoutStore.get(context).all().none { it.sessionId != null }) return
            val request = OneTimeWorkRequestBuilder<CheckoutStatusWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                // The open app asks at once by itself; this is for when it isn't
                .setInitialDelay(30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
        }
    }
}
