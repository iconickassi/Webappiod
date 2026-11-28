package com.example.engine.telemetry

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
import com.example.data.local.OmaNotificationEntity
import com.example.data.preferences.SovereignSettings
import com.example.data.repository.SovereignIdeRepository
import java.util.concurrent.atomic.AtomicInteger

data class NotificationDispatchReceipt(
    val persistedId: Long,
    val systemNotificationId: Int?,
    val channelId: String,
    val postedToSystemTray: Boolean
)

/**
 * System-Level Sovereign Agent Notification Service:
 * - Registers dedicated Android NotificationChannels for:
 *     1) Major Autonomous Task Completions (CHANNEL_TASK_COMPLETE)
 *     2) Critical Agent Errors & Integrity Failures (CHANNEL_CRITICAL_ERROR — High Importance)
 *     3) Manual Input & Approval Required (CHANNEL_MANUAL_INPUT — High Importance)
 *     4) OMa Operations, Zero-Trust Security, and 6-Hour Backups
 * - Persists every alert into the local Room Notification Center.
 * - Posts real Android system banners with deep-link PendingIntents back to the exact screen
 *   requiring action (respecting Android 13+ POST_NOTIFICATIONS permission & category toggles).
 */
class SovereignNotificationManager(
    private val context: Context,
    private val repository: SovereignIdeRepository
) {
    private val notificationIdSeq = AtomicInteger(4000)

    init {
        ensureNotificationChannels()
    }

    fun hasSystemNotificationPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun ensureNotificationChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channels = listOf(
            NotificationChannel(
                CHANNEL_TASK_COMPLETE,
                "Agent Major Task Completed",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Device alerts when autonomous agents finish a major task, build, or pipeline."
            },
            NotificationChannel(
                CHANNEL_CRITICAL_ERROR,
                "Agent Critical Errors & Failures",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "High-priority alerts for agent execution errors, blocked policies, or ledger alerts."
                enableVibration(true)
            },
            NotificationChannel(
                CHANNEL_MANUAL_INPUT,
                "Manual Input & Approval Required",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "High-priority alerts when an autonomous agent pauses for your approval, patch review, or manual input."
                enableVibration(true)
            },
            NotificationChannel(
                CHANNEL_OMA_OPS,
                "OMa Operations & Autonomous Actions",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Alerts when OMa executes workspace, integration, or agent actions."
            },
            NotificationChannel(
                CHANNEL_SECURITY,
                "Zero-Trust Security & Audit Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts for Air-Gap policy shifts, ledger checks, and credential vault events."
                enableVibration(true)
            },
            NotificationChannel(
                CHANNEL_BACKUPS,
                "Scheduled 6h Backups & Archives",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Confirmations for compressed ZIP audit exports and Samsung folder backups."
            }
        )
        channels.forEach { manager.createNotificationChannel(it) }
    }

    /**
     * Dispatches a system-level device notification when an autonomous agent completes a major task.
     */
    suspend fun notifyMajorTaskCompleted(
        accountId: Long,
        agentName: String,
        taskTitle: String,
        summary: String,
        actionTarget: String = "OMA",
        settings: SovereignSettings
    ): NotificationDispatchReceipt = emitWithReceipt(
        accountId = accountId,
        category = CATEGORY_TASK_COMPLETE,
        severity = "SUCCESS",
        title = "$agentName · Task Completed: ${taskTitle.take(44)}",
        message = summary,
        actionTarget = actionTarget,
        actionCtaLabel = "View Results",
        settings = settings
    )

    /**
     * Dispatches a high-priority system-level device notification when an agent hits a critical error.
     */
    suspend fun notifyCriticalError(
        accountId: Long,
        agentName: String,
        errorTitle: String,
        errorDetails: String,
        actionTarget: String = "OMA",
        settings: SovereignSettings
    ): NotificationDispatchReceipt = emitWithReceipt(
        accountId = accountId,
        category = CATEGORY_CRITICAL_ERROR,
        severity = "CRITICAL",
        title = "Critical Error · $agentName: ${errorTitle.take(40)}",
        message = errorDetails,
        actionTarget = actionTarget,
        actionCtaLabel = "Inspect Error",
        settings = settings
    )

    /**
     * Dispatches a high-priority system-level device notification when an agent requires manual user input or approval.
     */
    suspend fun notifyManualInputRequired(
        accountId: Long,
        agentName: String,
        promptTitle: String,
        reason: String,
        actionTarget: String = "AI_OPS",
        settings: SovereignSettings
    ): NotificationDispatchReceipt = emitWithReceipt(
        accountId = accountId,
        category = CATEGORY_MANUAL_INPUT,
        severity = "WARNING",
        title = "Input Required · $agentName: ${promptTitle.take(38)}",
        message = reason,
        actionTarget = actionTarget,
        actionCtaLabel = "Review & Respond",
        settings = settings
    )

    suspend fun emit(
        accountId: Long,
        category: String,
        severity: String,
        title: String,
        message: String,
        actionTarget: String,
        settings: SovereignSettings
    ): Long = emitWithReceipt(
        accountId = accountId,
        category = category,
        severity = severity,
        title = title,
        message = message,
        actionTarget = actionTarget,
        actionCtaLabel = null,
        settings = settings
    ).persistedId

    suspend fun emitWithReceipt(
        accountId: Long,
        category: String,
        severity: String,
        title: String,
        message: String,
        actionTarget: String,
        actionCtaLabel: String? = null,
        settings: SovereignSettings
    ): NotificationDispatchReceipt {
        val persistedId = repository.insertNotification(
            OmaNotificationEntity(
                accountId = accountId,
                category = category,
                severity = severity,
                title = title.take(96),
                message = message.take(360),
                actionTarget = actionTarget,
                isRead = false
            )
        )

        val channelId = resolveChannelForCategory(category)
        val categoryEnabled = when (category) {
            CATEGORY_TASK_COMPLETE -> settings.notifyOnTaskComplete
            CATEGORY_CRITICAL_ERROR -> settings.notifyOnCriticalErrors
            CATEGORY_MANUAL_INPUT -> settings.notifyOnManualInput
            "OMA_ACTION", "OPS_PIPELINE", "MODEL_SWITCH" -> settings.notifyOnOmaActions
            "SECURITY" -> settings.notifyOnSecurityAlerts
            "BACKUP" -> settings.notifyOnBackups
            else -> true
        }
        var postedId: Int? = null
        if (settings.notificationsEnabled && categoryEnabled && hasSystemNotificationPermission()) {
            postedId = postSystemNotification(
                channelId = channelId,
                category = category,
                severity = severity,
                title = title,
                message = message,
                actionTarget = actionTarget,
                actionCtaLabel = actionCtaLabel,
                persistedId = persistedId
            )
        }
        return NotificationDispatchReceipt(
            persistedId = persistedId,
            systemNotificationId = postedId,
            channelId = channelId,
            postedToSystemTray = postedId != null
        )
    }

    fun resolveChannelForCategory(category: String): String = when (category) {
        CATEGORY_TASK_COMPLETE -> CHANNEL_TASK_COMPLETE
        CATEGORY_CRITICAL_ERROR -> CHANNEL_CRITICAL_ERROR
        CATEGORY_MANUAL_INPUT -> CHANNEL_MANUAL_INPUT
        "SECURITY" -> CHANNEL_SECURITY
        "BACKUP" -> CHANNEL_BACKUPS
        else -> CHANNEL_OMA_OPS
    }

    private fun postSystemNotification(
        channelId: String,
        category: String,
        severity: String,
        title: String,
        message: String,
        actionTarget: String,
        actionCtaLabel: String?,
        persistedId: Long
    ): Int? {
        val notifId = notificationIdSeq.incrementAndGet()
        val priority = when {
            category == CATEGORY_CRITICAL_ERROR || category == CATEGORY_MANUAL_INPUT -> NotificationCompat.PRIORITY_HIGH
            severity == "CRITICAL" || severity == "WARNING" -> NotificationCompat.PRIORITY_HIGH
            else -> NotificationCompat.PRIORITY_DEFAULT
        }
        val androidCategory = when (category) {
            CATEGORY_CRITICAL_ERROR -> NotificationCompat.CATEGORY_ERROR
            CATEGORY_MANUAL_INPUT -> NotificationCompat.CATEGORY_REMINDER
            else -> NotificationCompat.CATEGORY_STATUS
        }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_NAV_TARGET, actionTarget)
            putExtra(EXTRA_ALERT_CATEGORY, category)
            putExtra(EXTRA_ALERT_ID, persistedId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title.take(80))
            .setContentText(message.take(180))
            .setStyle(NotificationCompat.BigTextStyle().bigText(message.take(360)))
            .setPriority(priority)
            .setCategory(androidCategory)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        if (!actionCtaLabel.isNullOrBlank()) {
            builder.addAction(0, actionCtaLabel, pendingIntent)
        }

        return runCatching {
            if (hasSystemNotificationPermission()) {
                NotificationManagerCompat.from(context).notify(notifId, builder.build())
                notifId
            } else null
        }.getOrNull()
    }

    companion object {
        const val CHANNEL_TASK_COMPLETE = "aegis_agent_task_complete"
        const val CHANNEL_CRITICAL_ERROR = "aegis_agent_critical_error"
        const val CHANNEL_MANUAL_INPUT = "aegis_agent_manual_input"
        const val CHANNEL_OMA_OPS = "aegis_oma_ops"
        const val CHANNEL_SECURITY = "aegis_security"
        const val CHANNEL_BACKUPS = "aegis_backups"

        const val CATEGORY_TASK_COMPLETE = "TASK_COMPLETE"
        const val CATEGORY_CRITICAL_ERROR = "CRITICAL_ERROR"
        const val CATEGORY_MANUAL_INPUT = "MANUAL_INPUT"

        const val EXTRA_NAV_TARGET = "extra_aegis_nav_target"
        const val EXTRA_ALERT_CATEGORY = "extra_aegis_alert_category"
        const val EXTRA_ALERT_ID = "extra_aegis_alert_id"
    }
}
