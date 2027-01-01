package com.example.clashapp

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Fires at the planned time of a scheduled save and starts the (high priority) save. */
class SchedAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val event = intent.getStringExtra("event") ?: return
        val target = intent.getLongExtra("target", 0L)
        val s = Store(context).loadSettings()
        val enabled = if (event == ScheduledSaves.WAR) s.schedWar else s.schedDonation
        if (event == ScheduledSaves.TEST || !s.schedNotify || !enabled) return
        ScheduledSaves.runNow(context, event, target)
    }
}

/** Fires the periodic automatic-update wake-up and starts its data save. */
class BackgroundWakeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        BackgroundWakeScheduler.onAlarm(context)
    }
}

/** Sets the planned alarms again after a restart or an app update. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val settings = Store(context).loadSettings()
        ScheduledSaves.sync(context, settings, replace = false)
        BackgroundWakeScheduler.sync(context, settings, replace = false)
    }
}
