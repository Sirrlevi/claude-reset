package com.sirrlevi.claudereset.scheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.sirrlevi.claudereset.automation.NotificationHelper
import com.sirrlevi.claudereset.core.AutoPilotPrefs

class ResetAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        triggerNow(context)
    }

    companion object {
        fun triggerNow(context: Context) {
            if (!AutoPilotPrefs.enabled(context)) return
            AutoPilotPrefs.setPending(context, true)
            AutoPilotPrefs.setStage(context, "PENDING")
            NotificationHelper.show(
                context,
                "Claude reset time reached",
                "AutoPilot is ready to resume your saved prompt. Android may require Claude to be opened or the device unlocked before it can interact with the conversation."
            )

            // A best-effort launch. Android may block background activity starts;
            // the notification's Open Claude action is the supported fallback.
            try {
                val launch = context.packageManager.getLaunchIntentForPackage("com.anthropic.claude")
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    context.startActivity(launch)
                }
            } catch (_: Exception) {
                // Keep the pending task; the user can resume from the notification.
            }
        }
    }
}
