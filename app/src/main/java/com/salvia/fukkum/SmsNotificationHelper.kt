package com.salvia.fukkum

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import com.salvia.fukkum.utils.DateTimeUtils
import kotlin.math.abs

object SmsNotificationHelper {

    const val CHANNEL_ID_HIGH = "salvia_fukkum_sms_channel"
    const val CHANNEL_ID_SILENT = "salvia_fukkum_sms_silent_channel"

    private val AVATAR_COLORS = intArrayOf(
        0xFF1D3781.toInt(),
        0xFF0D9488.toInt(),
        0xFF7C3AED.toInt(),
        0xFFD97706.toInt(),
        0xFFBE185D.toInt(),
        0xFF2563EB.toInt()
    )

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_COMMUNICATION_INSTANT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val highChannel = NotificationChannel(
            CHANNEL_ID_HIGH,
            context.getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notif_channel_desc)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 180, 100, 180)
            setSound(soundUri, audioAttrs)
        }

        val silentChannel = NotificationChannel(
            CHANNEL_ID_SILENT,
            context.getString(R.string.notif_channel_silent_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.notif_channel_desc)
            enableVibration(false)
            setSound(null, null)
        }

        manager.createNotificationChannel(highChannel)
        manager.createNotificationChannel(silentChannel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    fun showIncomingSmsNotification(
        context: Context,
        senderDisplay: String,
        senderAddress: String,
        body: String,
        timestamp: Long,
        playSoundAndVibrate: Boolean,
        localId: Long = -1L,
        systemSmsId: Long = -1L
    ): Boolean {
        ensureChannels(context)
        if (!hasNotificationPermission(context)) {
            if (playSoundAndVibrate) {
                playAlertFeedback(context)
            }
            return false
        }

        val notificationId = ((System.currentTimeMillis() and 0x7FFFFFFF).toInt()).coerceAtLeast(1001)
        val avatarBitmap = createAvatarBitmap(senderDisplay.ifBlank { senderAddress })
        val person = Person.Builder()
            .setName(senderDisplay.ifBlank { senderAddress })
            .setKey(senderAddress)
            .setIcon(IconCompat.createWithBitmap(avatarBitmap))
            .build()

        val messagingStyle = NotificationCompat.MessagingStyle(person)
            .setConversationTitle(
                if (senderDisplay.isNotBlank() && senderDisplay != senderAddress) senderDisplay else null
            )
            .addMessage(body, timestamp, person)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_HISTORY, true)
        }
        val openPending = PendingIntent.getActivity(
            context,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val markReadIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_MARK_READ
            putExtra(NotificationActionReceiver.EXTRA_NOTIF_ID, notificationId)
            putExtra(NotificationActionReceiver.EXTRA_LOCAL_ID, localId)
            putExtra(NotificationActionReceiver.EXTRA_SYSTEM_ID, systemSmsId)
        }
        val markReadPending = PendingIntent.getBroadcast(
            context,
            notificationId + 1,
            markReadIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val channelId = if (playSoundAndVibrate) CHANNEL_ID_HIGH else CHANNEL_ID_SILENT
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_sms_history)
            .setColor(ContextCompat.getColor(context, R.color.brand_primary))
            .setLargeIcon(avatarBitmap)
            .setContentTitle(senderDisplay.ifBlank { senderAddress })
            .setContentText(body)
            .setStyle(messagingStyle)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(
                if (playSoundAndVibrate) NotificationCompat.PRIORITY_HIGH
                else NotificationCompat.PRIORITY_DEFAULT
            )
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setWhen(timestamp)
            .setShowWhen(true)
            .setAutoCancel(true)
            .setContentIntent(openPending)
            .addAction(
                R.drawable.ic_check_double,
                context.getString(R.string.notif_action_mark_read),
                markReadPending
            )

        return try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
            if (playSoundAndVibrate) {
                playAlertFeedback(context, soundOnly = false, vibrateOnly = true)
            }
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun playAlertFeedback(
        context: Context,
        soundOnly: Boolean = false,
        vibrateOnly: Boolean = false
    ) {
        if (!vibrateOnly) {
            try {
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                val ringtone = RingtoneManager.getRingtone(context, uri)
                ringtone?.play()
            } catch (_: Exception) {
                // Ignore if audio unavailable
            }
        }
        if (!soundOnly) {
            try {
                val pattern = longArrayOf(0, 180, 90, 180)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val vm = context.getSystemService(VibratorManager::class.java)
                    vm?.defaultVibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1))
                } else {
                    @Suppress("DEPRECATION")
                    val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                    vibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1))
                }
            } catch (_: Exception) {
                // Ignore if vibrator unavailable
            }
        }
    }

    fun avatarColorFor(seed: String): Int {
        return AVATAR_COLORS[abs(seed.hashCode()) % AVATAR_COLORS.size]
    }

    private fun createAvatarBitmap(label: String): Bitmap {
        val size = 128
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = avatarColorFor(label)
        }
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, bgPaint)

        val initial = DateTimeUtils.avatarInitial(label)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 54f
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
        val bounds = Rect()
        textPaint.getTextBounds(initial, 0, initial.length, bounds)
        val y = size / 2f - bounds.exactCenterY()
        canvas.drawText(initial, size / 2f, y, textPaint)
        return bmp
    }

    const val EXTRA_OPEN_HISTORY = "extra_open_history"
}
