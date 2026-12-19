package com.example.clashapp

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/** Saves a snapshot of each starred clan (max 5). Short, network-only, no foreground service. */
class SnapshotWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val store = Store(applicationContext)
        val s = store.loadSettings()
        if (!s.bgEnabled) return Result.success()
        val clans = store.loadStars().filter { it.isClan }.take(5)
        if (clans.isEmpty()) return Result.success()

        val api = Api.service
        var failed = false
        for (c in clans) {
            try {
                val tag = c.tag.removePrefix("#")
                val clan = api.getClan("%23$tag")
                val war = if (s.saveWar) {
                    try {
                        computeWarData(api.getRaceLog("%23$tag", 5), "#$tag")
                    } catch (e: Exception) {
                        null
                    }
                } else null
                store.addSnapshot(clan.tag, makeSnapshot(clan, war, s, System.currentTimeMillis()), s)
            } catch (e: Exception) {
                failed = true
            }
        }
        return if (failed && runAttemptCount < 3) Result.retry() else Result.success()
    }
}

object Scheduler {
    private const val NAME = "clash_snapshots"

    /** replace = true applies new settings now; false keeps an already scheduled job untouched. */
    fun sync(ctx: Context, s: Settings, replace: Boolean) {
        val wm = WorkManager.getInstance(ctx)
        if (!s.bgEnabled) {
            wm.cancelUniqueWork(NAME)
            return
        }
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (s.bgWifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .setRequiresBatteryNotLow(true)
            .build()
        val req = PeriodicWorkRequestBuilder<SnapshotWorker>(s.bgIntervalHours.toLong(), TimeUnit.HOURS)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
            .build()
        wm.enqueueUniquePeriodicWork(
            NAME,
            if (replace) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP,
            req
        )
    }
}
