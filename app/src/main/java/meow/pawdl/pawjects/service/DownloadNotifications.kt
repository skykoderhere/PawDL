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
    const val PAUSED_NOTIFICATION_ID = 1002
    const val EXTRA_OPEN_TAB = "extra_open_tab"

    fun buildProgressNotification(
        context: Context,
        taskId: String,
        title: String,
        percent: Int,
        speedText: String?,
        etaText: String?,
        activeCount: Int = 1,
        showPauseAction: Boolean = false
    ): Notification {
        val openPending = buildQueueOpenPendingIntent(context)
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
            if (activeCount > 1) add("$activeCount active")
            if (percent >= 0) add("$percent%") else add("Preparing…")
            if (!speedText.isNullOrBlank()) add(speedText)
            if (!etaText.isNullOrBlank()) add("ETA $etaText")
        }
        val contentText = detailParts.joinToString(" · ")

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title.ifBlank { context.getString(R.string.app_name) })
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(openPending)
            .setProgress(100, if (percent >= 0) percent else 0, percent < 0)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)

        if (showPauseAction) {
            val pauseIntent = Intent(context, DownloadService::class.java).apply {
                action = DownloadService.ACTION_PAUSE_TASK
                putExtra(DownloadService.EXTRA_TASK_ID, taskId)
            }
            val pausePending = PendingIntent.getService(
                context,
                taskId.hashCode() xor 0x1111,
                pauseIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(
                android.R.drawable.ic_media_pause,
                context.getString(R.string.notification_action_pause),
                pausePending
            )
        }

        builder.addAction(
            android.R.drawable.ic_menu_close_clear_cancel,
            context.getString(R.string.notification_action_cancel),
            cancelPending
        )

        return builder.build()
    }

    fun buildPausedNotification(
        context: Context,
        taskId: String?,
        title: String,
        percent: Int = -1,
        detailText: String? = null
    ): Notification {
        val openPending = buildQueueOpenPendingIntent(context)
        val contentText = detailText?.takeIf { it.isNotBlank() }
            ?: context.getString(R.string.notification_paused_text)

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title.ifBlank { context.getString(R.string.app_name) })
            .setContentText(contentText)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(openPending)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_STATUS)

        if (percent in 0..100) {
            builder.setProgress(100, percent, false)
        }

        if (!taskId.isNullOrBlank()) {
            val resumeIntent = Intent(context, DownloadService::class.java).apply {
                action = DownloadService.ACTION_RESUME_TASK
                putExtra(DownloadService.EXTRA_TASK_ID, taskId)
            }
            val resumePending = PendingIntent.getService(
                context,
                taskId.hashCode() xor 0x2222,
                resumeIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(
                android.R.drawable.ic_media_play,
                context.getString(R.string.notification_action_resume),
                resumePending
            )
        }

        return builder.build()
    }

    private fun buildQueueOpenPendingIntent(context: Context): PendingIntent {
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_TAB, "queue")
        }
        return PendingIntent.getActivity(
            context,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
