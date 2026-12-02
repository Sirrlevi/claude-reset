package com.sirrlevi.claudereset.scheduler

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.sirrlevi.claudereset.core.AutoPilotPrefs

object ResetScheduler {
    private const val REQUEST_CODE = 8417

    private fun pendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, ResetAlarmReceiver::class.java)
            .setAction("com.sirrlevi.claudereset.RESET_ALARM")
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun schedule(context: Context, resetAtMillis: Long, detail: String): Boolean {
        if (resetAtMillis <= 0L) return false
        AutoPilotPrefs.setReset(context, resetAtMillis, detail)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val operation = pendingIntent(context)
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && alarmManager.canScheduleExactAlarms()) {
                alarmManager.setAlarmClock(
                    AlarmManager.AlarmClockInfo(
                        resetAtMillis,
                        PendingIntent.getActivity(
                            context,
                            REQUEST_CODE + 1,
                            Intent(context, com.sirrlevi.claudereset.MainActivity::class.java),
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                    ),
                    operation
                )
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, resetAtMillis, operation)
            }
            true
        } catch (_: SecurityException) {
            try {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, resetAtMillis, operation)
                false
            } catch (_: Exception) {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    fun cancel(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(pendingIntent(context))
    }

    fun rescheduleSaved(context: Context) {
        val at = AutoPilotPrefs.resetAt(context)
        if (AutoPilotPrefs.enabled(context) && at > System.currentTimeMillis()) {
            schedule(context, at, AutoPilotPrefs.resetDetail(context))
        } else if (AutoPilotPrefs.enabled(context) && at > 0L) {
            ResetAlarmReceiver.triggerNow(context)
        }
    }
}
