package com.example.clashapp

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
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
                val prev = store.lastSnapshot(clan.tag)

                var war: WarData? = null
                if (s.saveWar) {
                    // war results change slowly: fetch the war log at most every 3 hours
                    val fresh = now - store.lastWarFetch(clan.tag) < 3L * 3_600_000L
                    val reused = if (fresh && prev != null) warFromSnapshot(prev) else null
                    war = reused ?: try {
                        val w = computeWarData(api.getRaceLog("%23$tag", 5), "#$tag")
                        store.setLastWarFetch(clan.tag, now)
                        w
                    } catch (e: Exception) {
                        null
                    }
                }

                val snap = makeSnapshot(clan, war, s, now)
                // nothing changed since the last save? skip it, so very frequent runs stay tiny
                if (prev == null || prev.copy(time = 0L) != snap.copy(time = 0L)) {
                    store.addSnapshot(clan.tag, snap, s)
                }
            } catch (e: Exception) {
                failed = true
            }
        }

        val retrying = failed && runAttemptCount < 3
        if (!retrying) Scheduler.chainNext(applicationContext, s)
        return if (retrying) Result.retry() else Result.success()
    }
}

object Scheduler {
    private const val PERIODIC = "clash_snapshots"
    private const val CHAIN = "clash_snapshots_chain"

    private fun constraints(s: Settings): Constraints =
        Constraints.Builder()
            .setRequiredNetworkType(if (s.bgWifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .setRequiresBatteryNotLow(true)
            .build()

    private fun chainRequest(s: Settings, delayMinutes: Long): OneTimeWorkRequest =
        OneTimeWorkRequestBuilder<SnapshotWorker>()
            .setInitialDelay(delayMinutes, TimeUnit.MINUTES)
            .setConstraints(constraints(s))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.MINUTES)
            .build()

    /**
     * Intervals of 15 min and up use WorkManager's periodic work. Shorter ones (10 min) are not allowed
     * there, so each run schedules the next one itself.
     * replace = true applies new settings now; false keeps an already scheduled job untouched.
     */
    fun sync(ctx: Context, s: Settings, replace: Boolean) {
        val wm = WorkManager.getInstance(ctx)
        if (!s.bgEnabled) {
            wm.cancelUniqueWork(PERIODIC)
            wm.cancelUniqueWork(CHAIN)
            return
        }
        if (s.bgIntervalMinutes < 15) {
            wm.cancelUniqueWork(PERIODIC)
            wm.enqueueUniqueWork(
                CHAIN,
                if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
                chainRequest(s, if (replace) 0L else s.bgIntervalMinutes.toLong())
            )
        } else {
            wm.cancelUniqueWork(CHAIN)
            val req = PeriodicWorkRequestBuilder<SnapshotWorker>(s.bgIntervalMinutes.toLong(), TimeUnit.MINUTES)
                .setConstraints(constraints(s))
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
                .build()
            wm.enqueueUniquePeriodicWork(
                PERIODIC,
                if (replace) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP,
                req
            )
        }
    }

    /** Called at the end of a run when the short (10 min) interval is selected. */
    fun chainNext(ctx: Context, s: Settings) {
        if (!s.bgEnabled || s.bgIntervalMinutes >= 15) return
        WorkManager.getInstance(ctx).enqueueUniqueWork(
            CHAIN,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            chainRequest(s, s.bgIntervalMinutes.toLong())
        )
    }
}
