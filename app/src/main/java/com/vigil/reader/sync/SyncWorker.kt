package com.vigil.reader.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.vigil.reader.VigilApp
import com.vigil.reader.data.Settings
import java.util.concurrent.TimeUnit

class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as VigilApp
        val force = inputData.getBoolean(KEY_FORCE, false)
        val ids = inputData.getLongArray(KEY_IDS)?.toList()
        var lastReport = 0L
        app.engine.sync(force, ids) { done, total ->
            val now = System.currentTimeMillis()
            if (now - lastReport > 400 || done == total) {
                lastReport = now
                setProgress(workDataOf(KEY_DONE to done, KEY_TOTAL to total))
            }
        }
        return Result.success()
    }

    companion object {
        const val PERIODIC = "sync-periodic"
        const val MANUAL = "sync-manual"
        const val KEY_FORCE = "force"
        const val KEY_IDS = "ids"
        const val KEY_DONE = "done"
        const val KEY_TOTAL = "total"

        fun schedule(context: Context, s: Settings) {
            val wm = WorkManager.getInstance(context)
            if (s.baseIntervalMin <= 0) {
                wm.cancelUniqueWork(PERIODIC); return
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (s.wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .setRequiresCharging(s.chargingOnly)
                .build()
            val req = PeriodicWorkRequestBuilder<SyncWorker>(s.baseIntervalMin.toLong().coerceAtLeast(15), TimeUnit.MINUTES)
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.MINUTES)
                .build()
            wm.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.UPDATE, req)
        }

        /** User-initiated refresh: checks everything now (still using conditional requests). */
        fun refreshNow(context: Context, feedIds: List<Long>? = null) {
            val data = if (feedIds != null) workDataOf(KEY_FORCE to true, KEY_IDS to feedIds.toLongArray()) else workDataOf(KEY_FORCE to true)
            val req = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setInputData(data)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(MANUAL, ExistingWorkPolicy.APPEND_OR_REPLACE, req)
        }
    }
}
