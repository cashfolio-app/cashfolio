package de.girocrab.wallet

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import de.girocrab.wallet.platform.androidPlatform
import de.girocrab.wallet.sync.AutoSync
import java.util.concurrent.TimeUnit
import kotlin.random.Random
import kotlinx.coroutines.CancellationException

/** Syncs the banks while the app is closed. Every run plans the next one. */
class AutoSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        try {
            AutoSync.runInBackground(androidPlatform(applicationContext))
        } catch (e: CancellationException) {
            // Stopped by the system, which starts this run again
            throw e
        } catch (_: Exception) {
            // The next run or the open app tries again
        }
        enqueue(applicationContext, ExistingWorkPolicy.APPEND_OR_REPLACE)
        return Result.success()
    }

    companion object {
        private const val NAME = "auto-sync"

        /** Does nothing if the next run is already planned. */
        fun schedule(context: Context) = enqueue(context, ExistingWorkPolicy.KEEP)

        private fun enqueue(context: Context, policy: ExistingWorkPolicy) {
            val now = System.currentTimeMillis() / 1000L
            // Not all phones at the same minute
            val delay = AutoSync.nextTime(now) - now + Random.nextLong(30 * 60)
            val request = OneTimeWorkRequestBuilder<AutoSyncWorker>()
                .setInitialDelay(delay, TimeUnit.SECONDS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .setRequiresBatteryNotLow(true)
                        .build(),
                )
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(NAME, policy, request)
        }
    }
}
