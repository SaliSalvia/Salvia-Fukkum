package com.salvia.fukkum

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.salvia.fukkum.data.SmsInsertResult

/**
 * Executes a scheduled prank SMS at the requested delay time even if the app is minimized.
 */
class ScheduledSmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val senderName = intent.getStringExtra(EXTRA_SENDER_NAME).orEmpty()
        val senderNumber = intent.getStringExtra(EXTRA_SENDER_NUMBER).orEmpty()
        val body = intent.getStringExtra(EXTRA_BODY).orEmpty()
        val timestamp = intent.getLongExtra(EXTRA_TIMESTAMP, System.currentTimeMillis())
        val type = intent.getIntExtra(EXTRA_TYPE, Telephony.Sms.MESSAGE_TYPE_INBOX)
        val markUnread = intent.getBooleanExtra(EXTRA_MARK_UNREAD, true)
        val showNotif = intent.getBooleanExtra(EXTRA_SHOW_NOTIFICATION, true)
        val soundVibrate = intent.getBooleanExtra(EXTRA_SOUND_VIBRATE, true)

        if (body.isBlank() && senderNumber.isBlank()) return

        val insertResult = SmsDatabaseHelper.createAndRecordSms(
            context = context,
            senderName = senderName,
            senderNumber = senderNumber,
            body = body,
            timestamp = timestamp,
            type = type,
            markUnread = markUnread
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
            val display = senderName.ifBlank { senderNumber }
            SmsNotificationHelper.showIncomingSmsNotification(
                context = context,
                senderDisplay = display,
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

        SmsScheduler.clearPendingState(context)

        // Inform active UI (if open) to refresh history.
        context.sendBroadcast(
            Intent(ACTION_SMS_CREATED).setPackage(context.packageName)
        )
    }

    companion object {
        const val ACTION_SMS_CREATED = "com.salvia.fukkum.ACTION_SMS_CREATED"
        const val EXTRA_SENDER_NAME = "extra_sender_name"
        const val EXTRA_SENDER_NUMBER = "extra_sender_number"
        const val EXTRA_BODY = "extra_body"
        const val EXTRA_TIMESTAMP = "extra_timestamp"
        const val EXTRA_TYPE = "extra_type"
        const val EXTRA_MARK_UNREAD = "extra_mark_unread"
        const val EXTRA_SHOW_NOTIFICATION = "extra_show_notification"
        const val EXTRA_SOUND_VIBRATE = "extra_sound_vibrate"
    }
}
