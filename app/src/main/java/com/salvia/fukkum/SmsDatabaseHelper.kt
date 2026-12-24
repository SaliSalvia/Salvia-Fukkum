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
import android.provider.Settings
import android.provider.Telephony
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
import com.salvia.fukkum.data.InsertStrategy
import com.salvia.fukkum.data.PrankSmsLocalDb
import com.salvia.fukkum.data.SmsInsertResult
import com.salvia.fukkum.data.SmsRecord
import com.salvia.fukkum.utils.DeviceCompatHelper

object SmsDatabaseHelper {

    private const val PREFS_NAME = "salvia_fukkum_prefs"
    private const val KEY_PREV_DEFAULT_SMS = "previous_default_sms_pkg"

    fun isDefaultSmsApp(context: Context): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val roleManager = context.getSystemService(RoleManager::class.java)
                roleManager?.isRoleHeld(RoleManager.ROLE_SMS) == true ||
                    Telephony.Sms.getDefaultSmsPackage(context) == context.packageName
            } else {
                Telephony.Sms.getDefaultSmsPackage(context) == context.packageName
            }
        } catch (_: Exception) {
            false
        }
    }

    fun hasReadSmsPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.READ_SMS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun saveOriginalDefaultSmsApp(context: Context) {
        try {
            val current = Telephony.Sms.getDefaultSmsPackage(context)
            if (!current.isNullOrBlank() && current != context.packageName) {
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_PREV_DEFAULT_SMS, current)
                    .apply()
            }
        } catch (_: Exception) {
            // Safe ignore on restricted ROMs
        }
    }

    fun getOriginalDefaultSmsApp(context: Context): String? {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_PREV_DEFAULT_SMS, null)
    }

    fun getCurrentDefaultSmsPackage(context: Context): String? {
        return try {
            Telephony.Sms.getDefaultSmsPackage(context)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Multi-step fallback chain for requesting Default SMS role across Android 8–16 & HyperOS.
     */
    fun getDefaultSmsRequestIntents(context: Context): List<Intent> {
        saveOriginalDefaultSmsApp(context)
        val intents = mutableListOf<Intent>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_SMS)) {
                runCatching { roleManager.createRequestRoleIntent(RoleManager.ROLE_SMS) }
                    .getOrNull()?.let { intents.add(it) }
            }
        }
        intents.add(
            Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT).apply {
                putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, context.packageName)
            }
        )
        intents.add(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
        intents.add(DeviceCompatHelper.appDetailsIntent(context))
        return intents
    }

    fun createRestoreDefaultSmsIntent(context: Context): Intent {
        val prev = getOriginalDefaultSmsApp(context)
        return if (!prev.isNullOrBlank() && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT).apply {
                putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, prev)
            }
        } else {
            Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
        }
    }

    /**
     * Executes a 4-tier Android 15/16 & HyperOS compatible SMS creation pipeline:
     * 1) SYSTEM_FULL    -> Typed Telephony URI with thread_id, date_sent, person, sub_id
     * 2) SYSTEM_GENERIC -> Generic Telephony.Sms.CONTENT_URI without optional columns
     * 3) SYSTEM_MINIMAL -> Minimal core columns (lets TelephonyProvider auto-assign thread_id)
     * 4) LOCAL_FALLBACK -> Saves locally so realistic notification & full-screen preview still work
     */
    fun createAndRecordSms(
        context: Context,
        senderName: String,
        senderNumber: String,
        body: String,
        timestamp: Long,
        type: Int,
        markUnread: Boolean,
        simSlot: Int = 0
    ): SmsInsertResult {
        val effectiveAddress = senderNumber.trim().ifBlank { senderName.trim() }
        val localDb = PrankSmsLocalDb(context)

        var systemSmsId: Long? = null
        var usedStrategy = InsertStrategy.LOCAL_FALLBACK
        var verified = false
        var failureReason = context.getString(R.string.reason_not_default)

        if (isDefaultSmsApp(context)) {
            val attempt = insertWithFallbackChain(
                context = context,
                address = effectiveAddress,
                body = body,
                timestamp = timestamp,
                type = type,
                markUnread = markUnread,
                simSlot = simSlot
            )
            if (attempt != null) {
                systemSmsId = attempt.first
                usedStrategy = attempt.second
                verified = verifySystemSmsExists(context, systemSmsId)
            } else {
                failureReason = context.getString(R.string.reason_os_restricted)
            }
        }

        val record = SmsRecord(
            systemSmsId = systemSmsId,
            senderName = senderName.trim(),
            senderNumber = effectiveAddress,
            body = body,
            timestamp = timestamp,
            type = type,
            isUnread = if (type == Telephony.Sms.MESSAGE_TYPE_INBOX) markUnread else false,
            storedInSystem = systemSmsId != null,
            strategy = usedStrategy,
            simSlot = simSlot
        )
        val localId = localDb.insert(record)

        return if (systemSmsId != null) {
            SmsInsertResult.SystemSuccess(
                systemSmsId = systemSmsId,
                localId = localId,
                strategy = usedStrategy,
                verified = verified
            )
        } else {
            SmsInsertResult.LocalFallback(
                localId = localId,
                reason = failureReason,
                strategy = InsertStrategy.LOCAL_FALLBACK
            )
        }
    }

    /**
     * Tries three progressively simpler ContentResolver insert schemas for max OEM / Android 15–16 compatibility.
     */
    fun insertWithFallbackChain(
        context: Context,
        address: String,
        body: String,
        timestamp: Long,
        type: Int,
        markUnread: Boolean = true,
        simSlot: Int = 0
    ): Pair<Long, InsertStrategy>? {
        val isIncoming = type == Telephony.Sms.MESSAGE_TYPE_INBOX
        val readFlag = if (isIncoming && markUnread) 0 else 1
        val seenFlag = if (isIncoming && markUnread) 0 else 1
        val status = when (type) {
            Telephony.Sms.MESSAGE_TYPE_FAILED -> Telephony.Sms.STATUS_FAILED
            Telephony.Sms.MESSAGE_TYPE_DRAFT -> Telephony.Sms.STATUS_NONE
            else -> Telephony.Sms.STATUS_COMPLETE
        }
        val typedUri = when (type) {
            Telephony.Sms.MESSAGE_TYPE_INBOX -> Telephony.Sms.Inbox.CONTENT_URI
            Telephony.Sms.MESSAGE_TYPE_SENT -> Telephony.Sms.Sent.CONTENT_URI
            Telephony.Sms.MESSAGE_TYPE_DRAFT -> Telephony.Sms.Draft.CONTENT_URI
            else -> Telephony.Sms.CONTENT_URI
        }
        val threadId = getOrCreateThreadId(context, address)
        val subId = resolveSubscriptionId(context, simSlot)

        // Attempt 1: Full typed insert
        val fullValues = ContentValues().apply {
            put(Telephony.Sms.ADDRESS, address)
            put(Telephony.Sms.BODY, body)
            put(Telephony.Sms.DATE, timestamp)
            put(Telephony.Sms.DATE_SENT, timestamp)
            put(Telephony.Sms.TYPE, type)
            put(Telephony.Sms.READ, readFlag)
            put(Telephony.Sms.SEEN, seenFlag)
            put(Telephony.Sms.STATUS, status)
            if (threadId > 0L) put(Telephony.Sms.THREAD_ID, threadId)
            if (subId != null) put(Telephony.Sms.SUBSCRIPTION_ID, subId)
            findContactIdByNumber(context, address)?.takeIf { it > 0L }?.let {
                put(Telephony.Sms.PERSON, it)
            }
        }
        tryInsert(context, typedUri, fullValues)?.let { id ->
            return id to InsertStrategy.SYSTEM_FULL
        }

        // Attempt 2: Generic CONTENT_URI without optional person/date_sent/sub_id (HyperOS/OneUI schema fallback)
        val genericValues = ContentValues().apply {
            put(Telephony.Sms.ADDRESS, address)
            put(Telephony.Sms.BODY, body)
            put(Telephony.Sms.DATE, timestamp)
            put(Telephony.Sms.TYPE, type)
            put(Telephony.Sms.READ, readFlag)
            put(Telephony.Sms.SEEN, seenFlag)
            if (threadId > 0L) put(Telephony.Sms.THREAD_ID, threadId)
        }
        tryInsert(context, Telephony.Sms.CONTENT_URI, genericValues)?.let { id ->
            return id to InsertStrategy.SYSTEM_GENERIC
        }

        // Attempt 3: Minimal core columns (Android 15/16 strict provider auto-assigns thread_id)
        val minimalValues = ContentValues().apply {
            put(Telephony.Sms.ADDRESS, address)
            put(Telephony.Sms.BODY, body)
            put(Telephony.Sms.DATE, timestamp)
            put(Telephony.Sms.TYPE, type)
            put(Telephony.Sms.READ, readFlag)
        }
        tryInsert(context, Telephony.Sms.CONTENT_URI, minimalValues)?.let { id ->
            return id to InsertStrategy.SYSTEM_MINIMAL
        }

        return null
    }

    private fun tryInsert(context: Context, uri: Uri, values: ContentValues): Long? {
        return try {
            val inserted = context.contentResolver.insert(uri, values) ?: return null
            val id = ContentUris.parseId(inserted)
            if (id > 0L) {
                context.contentResolver.notifyChange(Telephony.Sms.CONTENT_URI, null)
                id
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun verifySystemSmsExists(context: Context, systemSmsId: Long): Boolean {
        return try {
            val uri = ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, systemSmsId)
            context.contentResolver.query(
                uri,
                arrayOf(Telephony.Sms._ID),
                null,
                null,
                null
            )?.use { it.moveToFirst() } ?: false
        } catch (_: Exception) {
            false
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

    private fun resolveSubscriptionId(context: Context, simSlot: Int): Int? {
        if (simSlot !in 1..2) return null
        if (ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.READ_PHONE_STATE
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }
        return try {
            val manager = context.getSystemService(SubscriptionManager::class.java) ?: return null
            @Suppress("DEPRECATION")
            val subs = manager.activeSubscriptionInfoList ?: return null
            subs.firstOrNull { it.simSlotIndex == simSlot - 1 }?.subscriptionId
        } catch (_: Exception) {
            null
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
