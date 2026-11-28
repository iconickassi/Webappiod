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

/**
 * Sovereign Local Notification System:
 * - Persists every operational, security, backup, and OMa alert into the local Room Notification Center.
 * - Posts real Android system notifications (respecting Android 13+ POST_NOTIFICATIONS runtime permission
 *   and user category toggles) with zero external push/cloud dependencies.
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

    suspend fun emit(
        accountId: Long,
        category: String,
        severity: String,
        title: String,
        message: String,
        actionTarget: String,
        settings: SovereignSettings
    ): Long {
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

        val categoryEnabled = when (category) {
            "OMA_ACTION", "OPS_PIPELINE", "MODEL_SWITCH" -> settings.notifyOnOmaActions
            "SECURITY" -> settings.notifyOnSecurityAlerts
            "BACKUP" -> settings.notifyOnBackups
            else -> true
        }
        if (settings.notificationsEnabled && categoryEnabled && hasSystemNotificationPermission()) {
            postSystemNotification(category, severity, title, message)
        }
        return persistedId
    }

    private fun postSystemNotification(
        category: String,
        severity: String,
        title: String,
        message: String
    ) {
        val channelId = when (category) {
            "SECURITY" -> CHANNEL_SECURITY
            "BACKUP" -> CHANNEL_BACKUPS
            else -> CHANNEL_OMA_OPS
        }
        val priority = when (severity) {
            "CRITICAL", "WARNING" -> NotificationCompat.PRIORITY_HIGH
            else -> NotificationCompat.PRIORITY_DEFAULT
        }
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title.take(80))
            .setContentText(message.take(180))
            .setStyle(NotificationCompat.BigTextStyle().bigText(message.take(360)))
            .setPriority(priority)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        runCatching {
            if (hasSystemNotificationPermission()) {
                NotificationManagerCompat.from(context).notify(
                    notificationIdSeq.incrementAndGet(),
                    builder.build()
                )
            }
        }
    }

    companion object {
        const val CHANNEL_OMA_OPS = "aegis_oma_ops"
        const val CHANNEL_SECURITY = "aegis_security"
        const val CHANNEL_BACKUPS = "aegis_backups"
    }
}
