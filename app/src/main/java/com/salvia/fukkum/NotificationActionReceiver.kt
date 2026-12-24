package com.salvia.fukkum

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.salvia.fukkum.data.PrankSmsLocalDb

class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_MARK_READ) return

        val notifId = intent.getIntExtra(EXTRA_NOTIF_ID, -1)
        val localId = intent.getLongExtra(EXTRA_LOCAL_ID, -1L)
        val systemId = intent.getLongExtra(EXTRA_SYSTEM_ID, -1L)

        if (localId > 0L) {
            PrankSmsLocalDb(context).markRead(localId)
        }
        if (systemId > 0L && SmsDatabaseHelper.isDefaultSmsApp(context)) {
            SmsDatabaseHelper.markSystemSmsRead(context, systemId)
        }
        if (notifId > 0) {
            NotificationManagerCompat.from(context).cancel(notifId)
        }
        context.sendBroadcast(
            Intent(ScheduledSmsReceiver.ACTION_SMS_CREATED).setPackage(context.packageName)
        )
    }

    companion object {
        const val ACTION_MARK_READ = "com.salvia.fukkum.ACTION_MARK_READ"
        const val EXTRA_NOTIF_ID = "extra_notif_id"
        const val EXTRA_LOCAL_ID = "extra_local_id"
        const val EXTRA_SYSTEM_ID = "extra_system_id"
    }
}
