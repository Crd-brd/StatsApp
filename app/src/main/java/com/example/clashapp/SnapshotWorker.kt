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
import androidx.work.workDataOf
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * Saves a snapshot of each starred clan (max 5). Returns true if something failed.
 * force = true always saves (scheduled saves); note labels the snapshot and protects it from merging;
 * withLive = true also records the running war week.
 */
internal suspend fun saveStarredClans(
    ctx: Context,
    s: Settings,
    note: String?,
    force: Boolean,
    withLive: Boolean
): Boolean {
    val store = Store(ctx)
    val clans = store.loadStars().filter { it.isClan }.take(5)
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
                // war results change slowly: fetch the war log at most every 3 hours (always for scheduled saves)
                val fresh = !force && now - store.lastWarFetch(clan.tag) < 3L * 3_600_000L
                val reused = if (fresh && prev != null) warFromSnapshot(prev) else null
                war = reused ?: try {
                    val w = computeWarData(api.getRaceLog("%23$tag", 5), "#$tag")
                    store.setLastWarFetch(clan.tag, now)
                    w
                } catch (e: Exception) {
                    null
                }
            }
            val live = if (withLive && s.saveWar) {
                try {
                    api.getCurrentRace("%23$tag")
                } catch (e: Exception) {
                    null
                }
            } else null

            var snap = makeSnapshot(clan, war, s, now, live)
            if (note != null) snap = snap.copy(keep = true, note = note)
            // nothing changed since the last save? skip it, so very frequent runs stay tiny
            if (force || prev == null || prev.copy(time = 0L) != snap.copy(time = 0L)) {
                store.addSnapshot(clan.tag, snap, s)
            }
        } catch (e: Exception) {
            failed = true
        }
    }
    return failed
}

/** Periodic background saves (Settings > Background updates). */
class SnapshotWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val store = Store(applicationContext)
        val s = store.loadSettings()
        if (!s.bgEnabled) return Result.success()
        if (store.loadStars().none { it.isClan }) return Result.success()

        val failed = saveStarredClans(applicationContext, s, note = null, force = false, withLive = false)
        val retrying = failed && runAttemptCount < 3
        if (!retrying) Scheduler.chainNext(applicationContext, s)
        return if (retrying) Result.retry() else Result.success()
    }
}

/** Saves just before the weekly war end / donation reset, then schedules itself for the next week. */
class ScheduledSaveWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val event = inputData.getString("event") ?: return Result.success()
        val target = inputData.getLong("target", 0L)
        val store = Store(applicationContext)
        val s = store.loadSettings()
        val enabled = if (event == ScheduledSaves.WAR) s.schedWar else s.schedDonation
        if (!enabled) return Result.success()

        val now = System.currentTimeMillis()
        val late = target > 0L && now > target + 60_000L
        val note = ScheduledSaves.noteFor(event) + if (late) " (late)" else ""
        val failed = saveStarredClans(
            applicationContext, s, note, force = true, withLive = event == ScheduledSaves.WAR
        )
        val retrying = failed && runAttemptCount < 3
        if (!retrying) {
            val after = (if (target > 0L) target else now) + 60_000L
            ScheduledSaves.scheduleNext(applicationContext, s, event, after)
        }
        return if (retrying) Result.retry() else Result.success()
    }
}

object ScheduledSaves {
    const val WAR = "war"
    const val DON = "donation"

    private fun uniqueName(event: String) = "clash_sched_$event"

    fun noteFor(event: String) = if (event == WAR) "War week end" else "Donation reset"

    /**
     * Next weekly moment (UTC) after `after`:
     * the war week ends on Monday 10:00 UTC, donations reset at Sunday midnight GMT = Monday 00:00 UTC.
     */
    fun nextTarget(event: String, after: Long): Long {
        val hour = if (event == WAR) 10 else 0
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        cal.firstDayOfWeek = Calendar.MONDAY
        cal.minimalDaysInFirstWeek = 4
        cal.timeInMillis = after
        cal.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
        cal.set(Calendar.HOUR_OF_DAY, hour)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        if (cal.timeInMillis <= after) cal.add(Calendar.DAY_OF_YEAR, 7)
        return cal.timeInMillis
    }

    private fun request(event: String, s: Settings, after: Long, now: Long): OneTimeWorkRequest {
        val target = nextTarget(event, after)
        val runAt = target - s.schedLeadMin * 60_000L
        return OneTimeWorkRequestBuilder<ScheduledSaveWorker>()
            .setInitialDelay((runAt - now).coerceAtLeast(0L), TimeUnit.MILLISECONDS)
            .setInputData(workDataOf("event" to event, "target" to target))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 5, TimeUnit.MINUTES)
            .build()
    }

    /** replace = true applies changed settings now; false keeps jobs that are already waiting. */
    fun sync(ctx: Context, s: Settings, replace: Boolean) {
        val wm = WorkManager.getInstance(ctx)
        val now = System.currentTimeMillis()
        for ((event, enabled) in listOf(WAR to s.schedWar, DON to s.schedDonation)) {
            if (!enabled) {
                wm.cancelUniqueWork(uniqueName(event))
                continue
            }
            wm.enqueueUniqueWork(
                uniqueName(event),
                if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
                request(event, s, now, now)
            )
        }
    }

    fun scheduleNext(ctx: Context, s: Settings, event: String, after: Long) {
        WorkManager.getInstance(ctx).enqueueUniqueWork(
            uniqueName(event),
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request(event, s, after, System.currentTimeMillis())
        )
    }

    /** When the next save for this event is planned, in the phone's local time. */
    fun nextRunText(event: String, s: Settings): String {
        val at = nextTarget(event, System.currentTimeMillis()) - s.schedLeadMin * 60_000L
        return SimpleDateFormat("EEE d MMM, HH:mm", Locale.getDefault()).format(Date(at))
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
