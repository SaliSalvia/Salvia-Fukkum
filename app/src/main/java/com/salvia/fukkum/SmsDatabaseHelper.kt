package com.salvia.fukkum

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.Telephony

object SmsDatabaseHelper {

    fun insertSms(
        context: Context,
        address: String,
        body: String,
        timestamp: Long,
        type: Int,
        senderName: String? = null
    ): Boolean {
        return try {
            val values = ContentValues().apply {
                put(Telephony.Sms.ADDRESS, address)
                put(Telephony.Sms.BODY, body)
                put(Telephony.Sms.DATE, timestamp)
                put(Telephony.Sms.TYPE, type)
                put(Telephony.Sms.READ, 0)
                put(Telephony.Sms.SEEN, 0)
                put(Telephony.Sms.STATUS, Telephony.Sms.STATUS_COMPLETE)
                
                val threadId = getOrCreateThreadId(context, address)
                put(Telephony.Sms.THREAD_ID, threadId)
                
                senderName?.let {
                    put(Telephony.Sms.PERSON, it)
                }
            }

            val uri: Uri? = context.contentResolver.insert(
                Telephony.Sms.CONTENT_URI,
                values
            )

            uri != null
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    private fun getOrCreateThreadId(context: Context, address: String): Long {
        return try {
            val uri = Uri.parse("content://mms-sms/threadID?recipient=$address")
            val cursor = context.contentResolver.query(uri, null, null, null, null)
            
            cursor?.use {
                if (it.moveToFirst()) {
                    it.getLong(0)
                } else {
                    0L
                }
            } ?: 0L
        } catch (e: Exception) {
            0L
        }
    }
}
