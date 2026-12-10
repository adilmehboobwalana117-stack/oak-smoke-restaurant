package com.example.services

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

object LocalNotificationHelper {
    private const val CHANNEL_UPDATES_ID = "oak_smoke_updates"
    private const val CHANNEL_UPDATES_NAME = "Oak & Smoke Live Updates"

    private const val CHANNEL_ORDER_READY_SOUND_ID = "oak_smoke_order_ready_sound"
    private const val CHANNEL_ORDER_READY_SOUND_NAME = "Order Ready & Rider Sound Alerts"

    private const val CHANNEL_ORDER_ALARM_ID = "oak_smoke_incoming_order_alarm"
    private const val CHANNEL_ORDER_ALARM_NAME = "Incoming Order Ringing Alarm"

    private const val CHANNEL_LIVE_MONITOR_ID = "oak_smoke_live_alert_service"
    private const val CHANNEL_LIVE_MONITOR_NAME = "Oak & Smoke Always-On Alert Sync"

    private val VIBRATION_PATTERN = longArrayOf(0L, 400L, 180L, 400L, 180L, 450L)

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val notifSoundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val alarmSoundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: notifSoundUri

            val audioAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val updatesChannel = NotificationChannel(
                CHANNEL_UPDATES_ID,
                CHANNEL_UPDATES_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Mandatory real-time order updates, table confirmations, app updates, and customer alerts."
                setSound(notifSoundUri, audioAttrs)
                enableVibration(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }

            val readySoundChannel = NotificationChannel(
                CHANNEL_ORDER_READY_SOUND_ID,
                CHANNEL_ORDER_READY_SOUND_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Loud sound & vibration alerts sent to Riders, Staff, and Customers for order status & pickup."
                val alertAttrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                setSound(notifSoundUri, alertAttrs)
                enableVibration(true)
                vibrationPattern = VIBRATION_PATTERN
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }

            val alarmChannel = NotificationChannel(
                CHANNEL_ORDER_ALARM_ID,
                CHANNEL_ORDER_ALARM_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Urgent ringing alerts for incoming restaurant orders and rider dispatch even when minimized."
                val alarmAttrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                setSound(alarmSoundUri, alarmAttrs)
                enableVibration(true)
                vibrationPattern = VIBRATION_PATTERN
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }

            val liveMonitorChannel = NotificationChannel(
                CHANNEL_LIVE_MONITOR_ID,
                CHANNEL_LIVE_MONITOR_NAME,
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps real-time order and delivery alerts active even when Oak & Smoke is minimized."
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
            }

            manager.createNotificationChannel(updatesChannel)
            manager.createNotificationChannel(readySoundChannel)
            manager.createNotificationChannel(alarmChannel)
            manager.createNotificationChannel(liveMonitorChannel)
        }
    }

    fun createLaunchAppPendingIntent(context: Context, requestCode: Int = 1001): PendingIntent {
        val intent = Intent(context.applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        return PendingIntent.getActivity(context.applicationContext, requestCode, intent, flags)
    }

    fun buildForegroundMonitorNotification(context: Context, roleLabel: String): Notification {
        ensureChannel(context)
        return NotificationCompat.Builder(context, CHANNEL_LIVE_MONITOR_ID)
            .setSmallIcon(R.drawable.ic_notification_flame)
            .setContentTitle("Oak & Smoke Live Alerts ($roleLabel)")
            .setContentText("Always-on order & delivery ring alerts active in background.")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(createLaunchAppPendingIntent(context, 4200))
            .build()
    }

    fun playAlertSound(context: Context, isOrderReady: Boolean = true) {
        try {
            val uri = RingtoneManager.getDefaultUri(
                if (isOrderReady) RingtoneManager.TYPE_NOTIFICATION else RingtoneManager.TYPE_NOTIFICATION
            ) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            val ringtone = RingtoneManager.getRingtone(context.applicationContext, uri)
            if (ringtone != null) {
                ringtone.play()
                if (isOrderReady) {
                    Handler(Looper.getMainLooper()).postDelayed({
                        try {
                            if (ringtone.isPlaying) ringtone.stop()
                        } catch (_: Exception) {
                        }
                    }, 3000L)
                }
                return
            }
        } catch (_: Exception) {
            // Fall through to ToneGenerator fallback
        }
        try {
            val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 95)
            tone.startTone(
                if (isOrderReady) ToneGenerator.TONE_PROP_BEEP2 else ToneGenerator.TONE_PROP_BEEP,
                450
            )
            Handler(Looper.getMainLooper()).postDelayed({
                try {
                    tone.release()
                } catch (_: Exception) {
                }
            }, 600L)
        } catch (_: Exception) {
            // Device audio unavailable
        }
    }

    fun showNotification(
        context: Context,
        id: Int,
        title: String,
        message: String,
        withSoundAlert: Boolean = false
    ) {
        ensureChannel(context)

        if (withSoundAlert) {
            playAlertSound(context, isOrderReady = true)
        }

        if (!hasNotificationPermission(context)) return

        val channelId = if (withSoundAlert) CHANNEL_ORDER_READY_SOUND_ID else CHANNEL_UPDATES_ID
        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification_flame)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(if (withSoundAlert) NotificationCompat.CATEGORY_EVENT else NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(createLaunchAppPendingIntent(context, id))
            .setAutoCancel(true)
            .setSound(soundUri)

        if (withSoundAlert) {
            builder.setVibrate(VIBRATION_PATTERN)
        }

        try {
            NotificationManagerCompat.from(context).notify(id, builder.build())
        } catch (_: SecurityException) {
            // Permission not granted
        }
    }

    /**
     * Urgent incoming order / rider dispatch notification that rings continuously
     * and posts a high-priority heads-up notification even when the app is minimized.
     */
    fun showUrgentOrderNotification(
        context: Context,
        id: Int,
        title: String,
        message: String,
        ringContinuousAlarm: Boolean = true,
        alarmDurationSeconds: Int = IncomingOrderAlarmController.DEFAULT_ALARM_DURATION_SECONDS
    ) {
        ensureChannel(context)

        if (ringContinuousAlarm) {
            IncomingOrderAlarmController.startContinuousAlarm(context, alarmDurationSeconds)
        }

        if (!hasNotificationPermission(context)) return

        val alarmSoundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val builder = NotificationCompat.Builder(context, CHANNEL_ORDER_ALARM_ID)
            .setSmallIcon(R.drawable.ic_notification_flame)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(createLaunchAppPendingIntent(context, id))
            .setAutoCancel(true)
            .setSound(alarmSoundUri)
            .setVibrate(VIBRATION_PATTERN)

        try {
            NotificationManagerCompat.from(context).notify(id, builder.build())
        } catch (_: SecurityException) {
            // Permission not granted
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }
}
