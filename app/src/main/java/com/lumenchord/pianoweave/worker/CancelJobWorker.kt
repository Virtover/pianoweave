package com.lumenchord.pianoweave.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.lumenchord.pianoweave.api.PianoApiFactory
import com.lumenchord.pianoweave.api.executeServerCall
import kotlinx.coroutines.CancellationException
import retrofit2.HttpException

/** Deletes a job the user cancelled while the server couldn't be reached, so it doesn't run on and get charged. */
class CancelJobWorker(appContext: Context, workerParams: WorkerParameters) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val jobId = inputData.getString(KEY_JOB_ID) ?: return Result.failure()
        val serverUrl = inputData.getString(KEY_SERVER_URL) ?: return Result.failure()
        PianoApiFactory.initializeInBackground(applicationContext)
        return try {
            executeServerCall(applicationContext, serverUrl) { authHeader ->
                PianoApiFactory.getApi(serverUrl).deleteTranscription(jobId, authHeader = authHeader, userId = inputData.getString(KEY_USER_ID))
            }
            Result.success()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (mayWorkLater(e) && runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()
        }
    }

    companion object {
        private const val KEY_JOB_ID = "job_id"
        private const val KEY_SERVER_URL = "server_url"
        private const val KEY_USER_ID = "user_id"

        /** With WorkManager's growing waits, about a day; by then the job has long ended. */
        private const val MAX_ATTEMPTS = 12

        /** False after a final answer, such as 404 for a job that is gone or 409 for one that has ended. */
        fun mayWorkLater(e: Exception): Boolean {
            val code = (e as? HttpException)?.code() ?: return true
            return code >= 500 || code == 401 || code == 408 || code == 429
        }

        fun enqueue(context: Context, jobId: String, serverUrl: String, userId: String?) {
            val request = OneTimeWorkRequestBuilder<CancelJobWorker>()
                .setInputData(workDataOf(KEY_JOB_ID to jobId, KEY_SERVER_URL to serverUrl, KEY_USER_ID to userId))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork("cancel_$jobId", ExistingWorkPolicy.KEEP, request)
        }
    }
}
