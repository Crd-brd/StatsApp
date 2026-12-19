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
                val now = System.currentTimeMillis()
                val clan = api.getClan("%23$tag")

                var war: WarData? = null
                if (s.saveWar) {
                    // war results change slowly: reuse the last snapshot's war numbers if it is < 3 h old
                    val prev = store.lastSnapshot(clan.tag)
                    val reused = if (prev != null && now - prev.time < 3L * 3_600_000L) warFromSnapshot(prev) else null
                    war = reused ?: try {
                        computeWarData(api.getRaceLog("%23$tag", 5), "#$tag")
                    } catch (e: Exception) {
                        null
                    }
                }
                store.addSnapshot(clan.tag, makeSnapshot(clan, war, s, now), s)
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
        // WorkManager's minimum period is 15 minutes; the app offers 30 minutes and up
        val minutes = s.bgIntervalMinutes.coerceAtLeast(15).toLong()
        val req = PeriodicWorkRequestBuilder<SnapshotWorker>(minutes, TimeUnit.MINUTES)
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
