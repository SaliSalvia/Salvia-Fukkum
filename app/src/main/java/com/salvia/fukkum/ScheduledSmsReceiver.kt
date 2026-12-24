package com.salvia.fukkum

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.salvia.fukkum.data.SmsInsertResult

/**
 * Executes a scheduled prank SMS at the requested delay time even if the app is minimized.
 * Guarded by an idempotent token so dual AlarmManager + Handler scheduling never duplicates.
 */
class ScheduledSmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        executeIfTokenActive(
            context = context,
            token = intent.getStringExtra(EXTRA_TOKEN),
            senderName = intent.getStringExtra(EXTRA_SENDER_NAME).orEmpty(),
            senderNumber = intent.getStringExtra(EXTRA_SENDER_NUMBER).orEmpty(),
            body = intent.getStringExtra(EXTRA_BODY).orEmpty(),
            timestamp = intent.getLongExtra(EXTRA_TIMESTAMP, System.currentTimeMillis()),
            type = intent.getIntExtra(EXTRA_TYPE, Telephony.Sms.MESSAGE_TYPE_INBOX),
            markUnread = intent.getBooleanExtra(EXTRA_MARK_UNREAD, true),
            showNotif = intent.getBooleanExtra(EXTRA_SHOW_NOTIFICATION, true),
            soundVibrate = intent.getBooleanExtra(EXTRA_SOUND_VIBRATE, true),
            simSlot = intent.getIntExtra(EXTRA_SIM_SLOT, 0)
        )
    }

    companion object {
        const val ACTION_SMS_CREATED = "com.salvia.fukkum.ACTION_SMS_CREATED"
        const val EXTRA_TOKEN = "extra_token"
        const val EXTRA_SENDER_NAME = "extra_sender_name"
        const val EXTRA_SENDER_NUMBER = "extra_sender_number"
        const val EXTRA_BODY = "extra_body"
        const val EXTRA_TIMESTAMP = "extra_timestamp"
        const val EXTRA_TYPE = "extra_type"
        const val EXTRA_MARK_UNREAD = "extra_mark_unread"
        const val EXTRA_SHOW_NOTIFICATION = "extra_show_notification"
        const val EXTRA_SOUND_VIBRATE = "extra_sound_vibrate"
        const val EXTRA_SIM_SLOT = "extra_sim_slot"

        fun executeIfTokenActive(
            context: Context,
            token: String?,
            senderName: String,
            senderNumber: String,
            body: String,
            timestamp: Long,
            type: Int,
            markUnread: Boolean,
            showNotif: Boolean,
            soundVibrate: Boolean,
            simSlot: Int
        ) {
            if (!SmsScheduler.consumeTokenIfActive(context, token)) return
            if (body.isBlank() && senderNumber.isBlank()) return

            val insertResult = SmsDatabaseHelper.createAndRecordSms(
                context = context,
                senderName = senderName,
                senderNumber = senderNumber,
                body = body,
                timestamp = timestamp,
                type = type,
                markUnread = markUnread,
                simSlot = simSlot
            )

            val localId = when (insertResult) {
                is SmsInsertResult.SystemSuccess -> insertResult.localId
                is SmsInsertResult.LocalFallback -> insertResult.localId
            }
            val sysId = when (insertResult) {
                is SmsInsertResult.SystemSuccess -> insertResult.systemSmsId
                is SmsInsertResult.LocalFallback -> -1L
            }

            if (showNotif && type == Telephony.Sms.MESSAGE_TYPE_INBOX) {
                SmsNotificationHelper.showIncomingSmsNotification(
                    context = context,
                    senderDisplay = senderName.ifBlank { senderNumber },
                    senderAddress = senderNumber.ifBlank { senderName },
                    body = body,
                    timestamp = timestamp,
                    playSoundAndVibrate = soundVibrate,
                    localId = localId,
                    systemSmsId = sysId
                )
            } else if (soundVibrate) {
                SmsNotificationHelper.playAlertFeedback(context)
            }

            context.sendBroadcast(
                Intent(ACTION_SMS_CREATED).setPackage(context.packageName)
            )
        }
    }
}
