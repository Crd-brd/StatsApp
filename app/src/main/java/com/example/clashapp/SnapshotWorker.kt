package com.example.clashapp

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.ForegroundInfo
import androidx.work.OutOfQuotaPolicy
import kotlinx.coroutines.delay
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

/**
 * Saves a profile snapshot of each starred player (max 5). Returns true if something failed.
 * Battles are saved as results only, and only the ones not saved before.
 */
internal suspend fun saveStarredPlayers(ctx: Context, s: Settings, note: String?, force: Boolean): Boolean {
    if (!s.savePlayers) return false
    val store = Store(ctx)
    val players = store.loadStars().filter { !it.isClan }.take(5)
    if (players.isEmpty()) return false
    val api = Api.service
    val warCache = HashMap<String, WarData>()
    var failed = false
    for (st in players) {
        try {
            val tag = st.tag.removePrefix("#")
            val now = System.currentTimeMillis()
            val p = api.getPlayer("%23$tag")

            val saved = store.lastBattleSaved(p.tag)
            val results = if (s.psBattles) {
                try {
                    battleResultsOf(myBattles(api.getBattleLog("%23$tag"), p.tag)).filter { it.time > saved }
                } catch (e: Exception) {
                    emptyList()
                }
            } else emptyList()

            var warFame: Int? = null
            var warDecks: Int? = null
            val clanTag = p.clan?.tag
            if (s.psWar && clanTag != null) {
                val clean = clanTag.removePrefix("#")
                var war = warCache[clean]
                if (war == null) {
                    war = try {
                        computeWarData(api.getRaceLog("%23$clean", 5), clanTag)
                    } catch (e: Exception) {
                        null
                    }
                    if (war != null) warCache[clean] = war
                }
                val mine = war?.stats?.get(p.tag)
                warFame = mine?.fame
                warDecks = mine?.decks
            }

            var snap = makeProfileSnapshot(p, warFame, warDecks, results, s, now)
            if (note != null) snap = snap.copy(keep = true, note = note)
            val prev = store.lastProfileSnapshot(p.tag)
            val unchanged = prev != null &&
                prev.copy(time = 0L, note = null, keep = null, merged = null) ==
                snap.copy(time = 0L, note = null, keep = null, merged = null)
            if (force || !unchanged) {
                store.addProfileSnapshot(p.tag, snap, s)
                if (results.isNotEmpty()) store.setLastBattleSaved(p.tag, results.maxOf { it.time })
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
        val stars = store.loadStars()
        val hasClans = stars.any { it.isClan }
        val hasPlayers = s.savePlayers && stars.any { !it.isClan }
        if (!hasClans && !hasPlayers) return Result.success()

        val failedClans = if (hasClans) {
            saveStarredClans(applicationContext, s, note = null, force = false, withLive = false)
        } else false
        val failed = saveStarredPlayers(applicationContext, s, note = null, force = false) || failedClans
        val retrying = failed && runAttemptCount < 3
        if (!retrying) Scheduler.chainNext(applicationContext, s)
        return if (retrying) Result.retry() else Result.success()
    }
}

/** Runs a foreground data save after the periodic wake-up alarm fires. */
class BackgroundWakeWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun getForegroundInfo(): ForegroundInfo {
        val n = SyncNotification.build(applicationContext)
        return if (Build.VERSION.SDK_INT >= 29) {
            ForegroundInfo(SyncNotification.ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(SyncNotification.ID, n)
        }
    }

    override suspend fun doWork(): Result {
        val store = Store(applicationContext)
        val s = store.loadSettings()
        if (!s.bgEnabled || !s.schedNotify) return Result.success()

        val stars = store.loadStars()
        val hasClans = stars.any { it.isClan }
        val hasPlayers = s.savePlayers && stars.any { !it.isClan }
        if (!hasClans && !hasPlayers) return Result.success()

        val begun = System.currentTimeMillis()
        SyncNotification.show(applicationContext)
        val failed = try {
            val failedClans = if (hasClans) {
                saveStarredClans(applicationContext, s, note = null, force = false, withLive = false)
            } else false
            saveStarredPlayers(applicationContext, s, note = null, force = false) || failedClans
        } finally {
            val left = 3_000L - (System.currentTimeMillis() - begun)
            if (left > 0) delay(left)
            SyncNotification.hide(applicationContext)
        }
        return if (failed && runAttemptCount < 3) Result.retry() else Result.success()
    }
}

/** Alarm cadence is deliberately independent of the user's actual background-save interval. */
object BackgroundWakeScheduler {
    private const val REQUEST_CODE = 2001
    private const val WORK_NAME = "clash_background_wake_save"

    fun notificationIntervalMillis(intervalMinutes: Int): Long = when {
        intervalMinutes <= 180 -> 3L * 60L * 60L * 1000L
        intervalMinutes <= 720 -> 12L * 60L * 60L * 1000L
        else -> 24L * 60L * 60L * 1000L
    }

    private fun pendingIntent(ctx: Context): PendingIntent =
        PendingIntent.getBroadcast(
            ctx,
            REQUEST_CODE,
            Intent(ctx, BackgroundWakeReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    fun sync(ctx: Context, s: Settings, replace: Boolean) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if (!s.bgEnabled || !s.schedNotify) {
            am.cancel(pendingIntent(ctx))
            WorkManager.getInstance(ctx).cancelUniqueWork(WORK_NAME)
            return
        }
        val alarm = pendingIntent(ctx)
        if (!replace && PendingIntent.getBroadcast(
                ctx,
                REQUEST_CODE,
                Intent(ctx, BackgroundWakeReceiver::class.java),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            ) != null
        ) return
        if (replace) am.cancel(alarm)
        val triggerAt = System.currentTimeMillis() + notificationIntervalMillis(s.bgIntervalMinutes)
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, alarm)
    }

    /** Called by the receiver: re-arm first, then queue the actual save as foreground work. */
    fun onAlarm(ctx: Context) {
        val s = Store(ctx).loadSettings()
        if (!s.bgEnabled || !s.schedNotify) return
        sync(ctx, s, replace = true)
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (s.bgWifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<BackgroundWakeWorker>()
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 5, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(ctx).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, request)
    }
}

/** The short "Updating clan data" notification shown while a scheduled save runs (optional). */
object SyncNotification {
    private const val CHANNEL = "sync"
    const val ID = 4711

    private fun ensureChannel(ctx: Context) {
        val channel = NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_LOW)
            .setName("Data updates")
            .setDescription("Shown for a few seconds while StatsApp saves clan data in the background")
            .build()
        NotificationManagerCompat.from(ctx).createNotificationChannel(channel)
    }

    fun build(ctx: Context): Notification {
        ensureChannel(ctx)
        return NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_sync)
            .setContentTitle("StatsApp")
            .setContentText("Updating clan data\u2026")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(0, 0, true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    @SuppressLint("MissingPermission")
    fun show(ctx: Context) {
        val manager = NotificationManagerCompat.from(ctx)
        if (manager.areNotificationsEnabled()) manager.notify(ID, build(ctx))
    }

    fun hide(ctx: Context) {
        NotificationManagerCompat.from(ctx).cancel(ID)
    }
}

/** Saves just before the weekly war end / donation reset, then plans the next week. */
class ScheduledSaveWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    // older Android versions run high priority work as a foreground task and need this
    override suspend fun getForegroundInfo(): ForegroundInfo {
        val n = SyncNotification.build(applicationContext)
        return if (Build.VERSION.SDK_INT >= 29) {
            ForegroundInfo(SyncNotification.ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(SyncNotification.ID, n)
        }
    }

    override suspend fun doWork(): Result {
        val event = inputData.getString("event") ?: return Result.success()
        val target = inputData.getLong("target", 0L)
        val viaAlarm = inputData.getBoolean("alarm", false)
        val store = Store(applicationContext)
        val s = store.loadSettings()
        val enabled = when (event) {
            ScheduledSaves.WAR -> s.schedWar
            ScheduledSaves.DON -> s.schedDonation
            else -> true
        }
        if (!enabled) return Result.success()

        val now = System.currentTimeMillis()
        // the alarm and the backup job may both come: the first one saves, the second one only plans ahead
        val alreadyDone = target > 0L && store.scheduledDone(event) >= target
        var failed = false
        if (!alreadyDone) {
            val stars = store.loadStars()
            val hasClans = stars.any { it.isClan }
            val hasTargets = hasClans || (s.savePlayers && stars.any { !it.isClan })
            val showNote = s.schedNotify && hasTargets
            val late = target > 0L && now > target + 60_000L
            val note = ScheduledSaves.noteFor(event) + if (late) " (late)" else ""
            val begun = System.currentTimeMillis()
            if (showNote) SyncNotification.show(applicationContext)
            try {
                val failedClans = if (hasClans) {
                    saveStarredClans(
                        applicationContext, s, note, force = true, withLive = event == ScheduledSaves.WAR
                    )
                } else false
                failed = saveStarredPlayers(applicationContext, s, note, force = true) || failedClans
            } finally {
                if (showNote) {
                    val left = 3_000L - (System.currentTimeMillis() - begun)   // keep it visible for a moment
                    if (left > 0) delay(left)
                    SyncNotification.hide(applicationContext)
                }
            }
            if (!failed && target > 0L) store.setScheduledDone(event, target)
        }

        val retrying = failed && runAttemptCount < 3
        if (!retrying && event != ScheduledSaves.TEST) {
            val after = (if (target > 0L) target else now) + 60_000L
            if (!viaAlarm) ScheduledSaves.scheduleNext(applicationContext, s, event, after)
            ScheduledSaves.armAlarm(applicationContext, s, event, after)
        }
        return if (retrying) Result.retry() else Result.success()
    }
}

object ScheduledSaves {
    const val WAR = "war"
    const val DON = "donation"
    const val TEST = "test"                // the "Test a save now" button in Settings

    private fun uniqueName(event: String) = "clash_sched_$event"

    fun noteFor(event: String) = when (event) {
        WAR -> "War week end"
        DON -> "Donation reset"
        else -> "Test save"
    }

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
        armAlarms(ctx, s)
    }

    fun scheduleNext(ctx: Context, s: Settings, event: String, after: Long) {
        WorkManager.getInstance(ctx).enqueueUniqueWork(
            uniqueName(event),
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request(event, s, after, System.currentTimeMillis())
        )
    }

    // ---- wake-up alarms (only used when the "short notification" option is on) ----

    private fun alarmIntent(ctx: Context, event: String, target: Long): PendingIntent {
        val intent = Intent(ctx, SchedAlarmReceiver::class.java)
            .putExtra("event", event)
            .putExtra("target", target)
        return PendingIntent.getBroadcast(
            ctx,
            if (event == WAR) 1001 else 1002,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /**
     * An alarm that may fire even while the phone is idle. It needs no special permission; Android can
     * move it by a few minutes, which is why the save starts a few minutes before the real moment.
     */
    fun armAlarm(ctx: Context, s: Settings, event: String, after: Long) {
        val enabled = if (event == WAR) s.schedWar else s.schedDonation
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if (!s.schedNotify || !enabled) {
            am.cancel(alarmIntent(ctx, event, 0L))
            return
        }
        val target = nextTarget(event, after)
        val runAt = target - s.schedLeadMin * 60_000L
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, runAt, alarmIntent(ctx, event, target))
    }

    fun armAlarms(ctx: Context, s: Settings) {
        val now = System.currentTimeMillis()
        armAlarm(ctx, s, WAR, now)
        armAlarm(ctx, s, DON, now)
    }

    /** Starts the save right now as high priority work (called when the alarm fires). */
    fun runNow(ctx: Context, event: String, target: Long) {
        val req = OneTimeWorkRequestBuilder<ScheduledSaveWorker>()
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setInputData(workDataOf("event" to event, "target" to target, "alarm" to true))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(ctx).enqueueUniqueWork("clash_sched_run_$event", ExistingWorkPolicy.KEEP, req)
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
