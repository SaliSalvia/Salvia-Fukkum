package com.salvia.fukkum

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony

/**
 * Receives real incoming SMS when this app is temporarily set as the Default SMS App,
 * persists them into the system SMS inbox, and displays a notification so no real messages are lost.
 */
class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_DELIVER_ACTION) {
            return
        }

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        val sender = messages.first().displayOriginatingAddress.orEmpty()
        val fullBody = buildString {
            for (msg in messages) {
                append(msg.displayMessageBody.orEmpty())
            }
        }
        val timestamp = messages.first().timestampMillis.takeIf { it > 0 }
            ?: System.currentTimeMillis()

        val result = SmsDatabaseHelper.insertIntoSystemDb(
            context = context,
            address = sender,
            body = fullBody,
            timestamp = timestamp,
            type = Telephony.Sms.MESSAGE_TYPE_INBOX,
            markUnread = true
        )

        SmsNotificationHelper.showIncomingSmsNotification(
            context = context,
            senderDisplay = sender,
            senderAddress = sender,
            body = fullBody,
            timestamp = timestamp,
            playSoundAndVibrate = true,
            systemSmsId = result.getOrDefault(-1L)
        )
    }
}
