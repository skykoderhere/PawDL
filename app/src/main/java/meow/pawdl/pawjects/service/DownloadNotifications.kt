package meow.pawdl.pawjects.service

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import meow.pawdl.pawjects.MainActivity
import meow.pawdl.pawjects.R

object DownloadNotifications {
    const val CHANNEL_ID = "pawdl_downloads"
    const val FOREGROUND_ID = 1001

    fun buildProgressNotification(
        context: Context,
        taskId: String,
        title: String,
        percent: Int,
        speedText: String?,
        etaText: String?
    ): Notification {
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_TAB, "queue")
        }
        val openPending = PendingIntent.getActivity(
            context,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val cancelIntent = Intent(context, DownloadService::class.java).apply {
            action = DownloadService.ACTION_CANCEL_TASK
            putExtra(DownloadService.EXTRA_TASK_ID, taskId)
        }
        val cancelPending = PendingIntent.getService(
            context,
            taskId.hashCode(),
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val detailParts = buildList {
            if (percent >= 0) add("$percent%") else add("Preparing…")
            if (!speedText.isNullOrBlank()) add(speedText)
            if (!etaText.isNullOrBlank()) add("ETA $etaText")
        }
        val contentText = detailParts.joinToString(" · ")

        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title.ifBlank { context.getString(R.string.app_name) })
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(openPending)
            .setProgress(100, if (percent >= 0) percent else 0, percent < 0)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                context.getString(R.string.notification_action_cancel),
                cancelPending
            )
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .build()
    }

    const val EXTRA_OPEN_TAB = "extra_open_tab"
}
