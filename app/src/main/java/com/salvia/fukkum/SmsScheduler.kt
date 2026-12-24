package com.salvia.fukkum

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

object SmsScheduler {

    private const val REQUEST_CODE = 4201
    private const val PREFS_NAME = "salvia_fukkum_prefs"
    private const val KEY_TRIGGER_AT = "scheduled_trigger_at"

    fun schedule(
        context: Context,
        delaySeconds: Int,
        senderName: String,
        senderNumber: String,
        body: String,
        timestamp: Long,
        type: Int,
        markUnread: Boolean,
        showNotification: Boolean,
        soundVibrate: Boolean
    ): Long {
        val triggerAt = System.currentTimeMillis() + (delaySeconds * 1000L)
        val intent = buildIntent(
            context = context,
            senderName = senderName,
            senderNumber = senderNumber,
            body = body,
            timestamp = timestamp,
            type = type,
            markUnread = markUnread,
            showNotification = showNotification,
            soundVibrate = soundVibrate
        )
        val pending = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val alarmManager = context.getSystemService(AlarmManager::class.java)
        alarmManager?.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAt,
            pending
        )

        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_TRIGGER_AT, triggerAt)
            .apply()

        return triggerAt
    }

    fun cancel(context: Context) {
        val pending = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            Intent(context, ScheduledSmsReceiver::class.java),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pending != null) {
            val alarmManager = context.getSystemService(AlarmManager::class.java)
            alarmManager?.cancel(pending)
            pending.cancel()
        }
        clearPendingState(context)
    }

    fun getScheduledTriggerTime(context: Context): Long {
        val t = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong(KEY_TRIGGER_AT, 0L)
        return if (t > System.currentTimeMillis()) t else 0L
    }

    fun clearPendingState(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_TRIGGER_AT)
            .apply()
    }

    private fun buildIntent(
        context: Context,
        senderName: String,
        senderNumber: String,
        body: String,
        timestamp: Long,
        type: Int,
        markUnread: Boolean,
        showNotification: Boolean,
        soundVibrate: Boolean
    ): Intent {
        return Intent(context, ScheduledSmsReceiver::class.java).apply {
            putExtra(ScheduledSmsReceiver.EXTRA_SENDER_NAME, senderName)
            putExtra(ScheduledSmsReceiver.EXTRA_SENDER_NUMBER, senderNumber)
            putExtra(ScheduledSmsReceiver.EXTRA_BODY, body)
            putExtra(ScheduledSmsReceiver.EXTRA_TIMESTAMP, timestamp)
            putExtra(ScheduledSmsReceiver.EXTRA_TYPE, type)
            putExtra(ScheduledSmsReceiver.EXTRA_MARK_UNREAD, markUnread)
            putExtra(ScheduledSmsReceiver.EXTRA_SHOW_NOTIFICATION, showNotification)
            putExtra(ScheduledSmsReceiver.EXTRA_SOUND_VIBRATE, soundVibrate)
        }
    }
}
