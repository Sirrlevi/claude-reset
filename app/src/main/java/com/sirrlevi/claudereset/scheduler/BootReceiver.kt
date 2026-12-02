package com.sirrlevi.claudereset.scheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.sirrlevi.claudereset.automation.NotificationHelper
import com.sirrlevi.claudereset.core.AutoPilotPrefs

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> {
                ResetScheduler.rescheduleSaved(context)
                if (AutoPilotPrefs.pending(context)) {
                    NotificationHelper.show(
                        context,
                        "Claude AutoPilot resumed",
                        "A Claude prompt is still pending. Open Claude to continue the verified resume flow."
                    )
                }
            }
        }
    }
}
