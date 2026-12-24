package com.salvia.fukkum

import android.app.role.RoleManager
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.provider.Telephony
import androidx.core.content.ContextCompat
import com.salvia.fukkum.data.PrankSmsLocalDb
import com.salvia.fukkum.data.SmsInsertResult
import com.salvia.fukkum.data.SmsRecord

object SmsDatabaseHelper {

    private const val PREFS_NAME = "salvia_fukkum_prefs"
    private const val KEY_PREV_DEFAULT_SMS = "previous_default_sms_pkg"

    fun isDefaultSmsApp(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            roleManager?.isRoleHeld(RoleManager.ROLE_SMS) == true ||
                Telephony.Sms.getDefaultSmsPackage(context) == context.packageName
        } else {
            Telephony.Sms.getDefaultSmsPackage(context) == context.packageName
        }
    }

    fun hasReadSmsPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.READ_SMS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun saveOriginalDefaultSmsApp(context: Context) {
        val current = Telephony.Sms.getDefaultSmsPackage(context)
        if (!current.isNullOrBlank() && current != context.packageName) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_PREV_DEFAULT_SMS, current)
                .apply()
        }
    }

    fun getOriginalDefaultSmsApp(context: Context): String? {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_PREV_DEFAULT_SMS, null)
    }

    fun getCurrentDefaultSmsPackage(context: Context): String? {
        return Telephony.Sms.getDefaultSmsPackage(context)
    }

    fun createRequestDefaultSmsIntent(context: Context): Intent? {
        saveOriginalDefaultSmsApp(context)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_SMS)) {
                roleManager.createRequestRoleIntent(RoleManager.ROLE_SMS)
            } else {
                Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT).apply {
                    putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, context.packageName)
                }
            }
        } else {
            Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT).apply {
                putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, context.packageName)
            }
        }
    }

    fun createRestoreDefaultSmsIntent(context: Context): Intent {
        val prev = getOriginalDefaultSmsApp(context)
        return if (!prev.isNullOrBlank() && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT).apply {
                putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, prev)
            }
        } else {
            Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
        }
    }

    /**
     * Inserts an SMS into the real Android Telephony database when Default SMS role is held,
     * and always saves a record in local history so the user can review/manage created items.
     */
    fun createAndRecordSms(
        context: Context,
        senderName: String,
        senderNumber: String,
        body: String,
        timestamp: Long,
        type: Int,
        markUnread: Boolean
    ): SmsInsertResult {
        val effectiveAddress = senderNumber.trim().ifBlank { senderName.trim() }
        val localDb = PrankSmsLocalDb(context)

        var systemSmsId: Long? = null
        var failureReason: String? = null

        if (isDefaultSmsApp(context)) {
            val sysResult = insertIntoSystemDb(
                context = context,
                address = effectiveAddress,
                body = body,
                timestamp = timestamp,
                type = type,
                markUnread = markUnread
            )
            if (sysResult.isSuccess) {
                systemSmsId = sysResult.getOrNull()
            } else {
                failureReason = sysResult.exceptionOrNull()?.localizedMessage ?: "خطا در نوشتن در صندوق سیستم"
            }
        } else {
            failureReason = "برنامه هنوز پیش‌فرض پیامک نیست."
        }

        val record = SmsRecord(
            systemSmsId = systemSmsId,
            senderName = senderName.trim(),
            senderNumber = effectiveAddress,
            body = body,
            timestamp = timestamp,
            type = type,
            isUnread = if (type == Telephony.Sms.MESSAGE_TYPE_INBOX) markUnread else false,
            storedInSystem = systemSmsId != null
        )
        val localId = localDb.insert(record)

        return if (systemSmsId != null) {
            SmsInsertResult.SystemSuccess(systemSmsId = systemSmsId, localId = localId)
        } else {
            SmsInsertResult.LocalFallback(localId = localId, reason = failureReason.orEmpty())
        }
    }

    /**
     * Direct insert into Android's system SMS ContentProvider.
     */
    fun insertIntoSystemDb(
        context: Context,
        address: String,
        body: String,
        timestamp: Long,
        type: Int,
        markUnread: Boolean = true
    ): Result<Long> {
        return runCatching {
            val isIncoming = type == Telephony.Sms.MESSAGE_TYPE_INBOX
            val readFlag = if (isIncoming && markUnread) 0 else 1
            val seenFlag = if (isIncoming && markUnread) 0 else 1

            val status = when (type) {
                Telephony.Sms.MESSAGE_TYPE_FAILED -> Telephony.Sms.STATUS_FAILED
                Telephony.Sms.MESSAGE_TYPE_DRAFT -> Telephony.Sms.STATUS_NONE
                else -> Telephony.Sms.STATUS_COMPLETE
            }

            val values = ContentValues().apply {
                put(Telephony.Sms.ADDRESS, address)
                put(Telephony.Sms.BODY, body)
                put(Telephony.Sms.DATE, timestamp)
                put(Telephony.Sms.DATE_SENT, timestamp)
                put(Telephony.Sms.TYPE, type)
                put(Telephony.Sms.READ, readFlag)
                put(Telephony.Sms.SEEN, seenFlag)
                put(Telephony.Sms.STATUS, status)

                val threadId = getOrCreateThreadId(context, address)
                if (threadId > 0L) {
                    put(Telephony.Sms.THREAD_ID, threadId)
                }

                // Only write valid numeric contact ID into PERSON column (never a String name).
                val contactId = findContactIdByNumber(context, address)
                if (contactId != null && contactId > 0L) {
                    put(Telephony.Sms.PERSON, contactId)
                }
            }

            val targetUri = when (type) {
                Telephony.Sms.MESSAGE_TYPE_INBOX -> Telephony.Sms.Inbox.CONTENT_URI
                Telephony.Sms.MESSAGE_TYPE_SENT -> Telephony.Sms.Sent.CONTENT_URI
                Telephony.Sms.MESSAGE_TYPE_DRAFT -> Telephony.Sms.Draft.CONTENT_URI
                Telephony.Sms.MESSAGE_TYPE_FAILED -> Telephony.Sms.CONTENT_URI
                else -> Telephony.Sms.CONTENT_URI
            }

            val inserted: Uri = context.contentResolver.insert(targetUri, values)
                ?: error("پاسخ خالی از سرویس پیامک سیستم")

            context.contentResolver.notifyChange(Telephony.Sms.CONTENT_URI, null)
            ContentUris.parseId(inserted)
        }
    }

    fun deleteSystemSms(context: Context, systemSmsId: Long): Boolean {
        return try {
            val uri = ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, systemSmsId)
            val rows = context.contentResolver.delete(uri, null, null)
            if (rows > 0) {
                context.contentResolver.notifyChange(Telephony.Sms.CONTENT_URI, null)
            }
            rows > 0
        } catch (_: Exception) {
            false
        }
    }

    fun markSystemSmsRead(context: Context, systemSmsId: Long): Boolean {
        return try {
            val uri = ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, systemSmsId)
            val values = ContentValues().apply {
                put(Telephony.Sms.READ, 1)
                put(Telephony.Sms.SEEN, 1)
            }
            val rows = context.contentResolver.update(uri, values, null, null)
            if (rows > 0) {
                context.contentResolver.notifyChange(Telephony.Sms.CONTENT_URI, null)
            }
            rows > 0
        } catch (_: Exception) {
            false
        }
    }

    private fun getOrCreateThreadId(context: Context, address: String): Long {
        return try {
            Telephony.Threads.getOrCreateThreadId(context, address)
        } catch (_: Exception) {
            try {
                val uri = Uri.parse("content://mms-sms/threadID")
                    .buildUpon()
                    .appendQueryParameter("recipient", address)
                    .build()
                context.contentResolver.query(uri, arrayOf("_id"), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getLong(0) else 0L
                } ?: 0L
            } catch (_: Exception) {
                0L
            }
        }
    }

    private fun findContactIdByNumber(context: Context, address: String): Long? {
        if (ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.READ_CONTACTS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }
        return try {
            val uri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(address)
            )
            context.contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup._ID),
                null,
                null,
                null
            )?.use { c ->
                if (c.moveToFirst()) c.getLong(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }
}
