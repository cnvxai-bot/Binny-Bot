package com.example.data.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

class WorkspaceNotificationHelper(
    private val context: Context
) {
    private val appContext = context.applicationContext

    init {
        ensureChannels()
    }

    fun hasNotificationPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun postApprovalNeededNotification(
        approvalId: String,
        threadId: String,
        botTitle: String,
        toolName: String,
        summary: String
    ) {
        if (!hasNotificationPermission()) return
        ensureChannels()

        val title = appContext.getString(R.string.notif_approval_title, botTitle)
        val body = "$toolName • ${summary.ifBlank { "Waiting for permission" }}"

        val notification = NotificationCompat.Builder(appContext, CHANNEL_APPROVALS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setContentIntent(createThreadPendingIntent(threadId, notificationIdForApproval(approvalId)))
            .build()

        runCatching {
            NotificationManagerCompat.from(appContext)
                .notify(notificationIdForApproval(approvalId), notification)
        }
    }

    fun cancelApprovalNotification(approvalId: String) {
        runCatching {
            NotificationManagerCompat.from(appContext)
                .cancel(notificationIdForApproval(approvalId))
        }
    }

    fun postTaskCompletedNotification(
        threadId: String,
        botTitle: String,
        summary: String
    ) {
        if (!hasNotificationPermission()) return
        ensureChannels()

        val cleanSummary = summary.replace(Regex("\\s+"), " ").trim().take(180)
        val title = appContext.getString(R.string.notif_completion_title, botTitle)
        val body = cleanSummary.ifBlank { appContext.getString(R.string.notif_completion_fallback) }
        val id = 20_000 + (threadId.hashCode() and 0x7FFF)

        val notification = NotificationCompat.Builder(appContext, CHANNEL_COMPLETIONS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(createThreadPendingIntent(threadId, id))
            .build()

        runCatching {
            NotificationManagerCompat.from(appContext).notify(id, notification)
        }
    }

    private fun ensureChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = appContext.getSystemService(NotificationManager::class.java) ?: return

        val approvalChannel = NotificationChannel(
            CHANNEL_APPROVALS,
            appContext.getString(R.string.notif_channel_approvals_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = appContext.getString(R.string.notif_channel_approvals_desc)
            enableVibration(true)
        }

        val completionChannel = NotificationChannel(
            CHANNEL_COMPLETIONS,
            appContext.getString(R.string.notif_channel_completions_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = appContext.getString(R.string.notif_channel_completions_desc)
        }

        manager.createNotificationChannels(listOf(approvalChannel, completionChannel))
    }

    private fun createThreadPendingIntent(threadId: String, requestCode: Int): PendingIntent {
        val intent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_THREAD_ID, threadId)
        }
        return PendingIntent.getActivity(
            appContext,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun notificationIdForApproval(approvalId: String): Int =
        10_000 + (approvalId.hashCode() and 0x7FFF)

    companion object {
        const val CHANNEL_APPROVALS = "opencode_approvals"
        const val CHANNEL_COMPLETIONS = "opencode_completions"
        const val EXTRA_THREAD_ID = "extra_opencode_thread_id"
    }
}
