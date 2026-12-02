package com.sirrlevi.claudereset.automation

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.sirrlevi.claudereset.MainActivity
import com.sirrlevi.claudereset.R

object NotificationHelper {
    private const val CHANNEL_ID = "claude_autopilot_status"
    private const val NOTIFICATION_ID = 8418

    fun show(context: Context, title: String, message: String) {
        createChannel(context)
        val openApp = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openApp)

        val claudeIntent = context.packageManager.getLaunchIntentForPackage("com.anthropic.claude")
        if (claudeIntent != null) {
            val openClaude = PendingIntent.getActivity(
                context,
                NOTIFICATION_ID + 1,
                claudeIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(android.R.drawable.ic_media_play, "Open Claude", openClaude)
        }

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build())
        } catch (_: SecurityException) {
            // Notification permission is optional; the in-app status remains available.
        }
    }

    private fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Claude AutoPilot",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Session reset and automation status"
            }
            manager.createNotificationChannel(channel)
        }
    }
}
