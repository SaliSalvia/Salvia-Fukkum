package com.salvia.fukkum

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import java.util.UUID

/**
 * Dual-mechanism scheduler (AlarmManager + in-process fallback Handler)
 * with an atomic token so delayed prank SMS fire reliably on HyperOS & Android 15/16
 * and NEVER duplicate.
 */
object SmsScheduler {

    private const val REQUEST_CODE = 4201
    private const val PREFS_NAME = "salvia_fukkum_prefs"
    private const val KEY_TRIGGER_AT = "scheduled_trigger_at"
    private const val KEY_ACTIVE_TOKEN = "scheduled_active_token"

    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingRunnable: Runnable? = null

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
        soundVibrate: Boolean,
        simSlot: Int
    ): Long {
        cancel(context)

        val appCtx = context.applicationContext
        val token = UUID.randomUUID().toString()
        val triggerAt = System.currentTimeMillis() + (delaySeconds * 1000L)

        appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_TRIGGER_AT, triggerAt)
            .putString(KEY_ACTIVE_TOKEN, token)
            .apply()

        val intent = Intent(appCtx, ScheduledSmsReceiver::class.java).apply {
            putExtra(ScheduledSmsReceiver.EXTRA_TOKEN, token)
            putExtra(ScheduledSmsReceiver.EXTRA_SENDER_NAME, senderName)
            putExtra(ScheduledSmsReceiver.EXTRA_SENDER_NUMBER, senderNumber)
            putExtra(ScheduledSmsReceiver.EXTRA_BODY, body)
            putExtra(ScheduledSmsReceiver.EXTRA_TIMESTAMP, timestamp)
            putExtra(ScheduledSmsReceiver.EXTRA_TYPE, type)
            putExtra(ScheduledSmsReceiver.EXTRA_MARK_UNREAD, markUnread)
            putExtra(ScheduledSmsReceiver.EXTRA_SHOW_NOTIFICATION, showNotification)
            putExtra(ScheduledSmsReceiver.EXTRA_SOUND_VIBRATE, soundVibrate)
            putExtra(ScheduledSmsReceiver.EXTRA_SIM_SLOT, simSlot)
        }

        val pending = PendingIntent.getBroadcast(
            appCtx,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val alarmManager = appCtx.getSystemService(AlarmManager::class.java)
        try {
            alarmManager?.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
        } catch (_: Exception) {
            // In-process handler below acts as fallback
        }

        // HyperOS / Android 15-16 fallback while app process stays alive
        val runnable = Runnable {
            ScheduledSmsReceiver.executeIfTokenActive(
                context = appCtx,
                token = token,
                senderName = senderName,
                senderNumber = senderNumber,
                body = body,
                timestamp = timestamp,
                type = type,
                markUnread = markUnread,
                showNotif = showNotification,
                soundVibrate = soundVibrate,
                simSlot = simSlot
            )
        }
        pendingRunnable = runnable
        mainHandler.postDelayed(runnable, (delaySeconds * 1000L) + 150L)

        return triggerAt
    }

    fun consumeTokenIfActive(context: Context, token: String?): Boolean {
        if (token.isNullOrBlank()) return false
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        synchronized(this) {
            val active = prefs.getString(KEY_ACTIVE_TOKEN, null)
            if (active != token) return false
            prefs.edit().remove(KEY_TRIGGER_AT).remove(KEY_ACTIVE_TOKEN).apply()
            pendingRunnable?.let { mainHandler.removeCallbacks(it) }
            pendingRunnable = null
            return true
        }
    }

    fun cancel(context: Context) {
        pendingRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingRunnable = null
        val pending = PendingIntent.getBroadcast(
            context.applicationContext,
            REQUEST_CODE,
            Intent(context.applicationContext, ScheduledSmsReceiver::class.java),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pending != null) {
            context.applicationContext.getSystemService(AlarmManager::class.java)?.cancel(pending)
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
            .remove(KEY_ACTIVE_TOKEN)
            .apply()
    }
}
