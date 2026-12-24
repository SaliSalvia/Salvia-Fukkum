package com.salvia.fukkum.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class PrankSmsLocalDb(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_SMS (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_SYSTEM_ID INTEGER,
                $COL_SENDER_NAME TEXT NOT NULL DEFAULT '',
                $COL_SENDER_NUMBER TEXT NOT NULL DEFAULT '',
                $COL_BODY TEXT NOT NULL,
                $COL_TIMESTAMP INTEGER NOT NULL,
                $COL_TYPE INTEGER NOT NULL,
                $COL_UNREAD INTEGER NOT NULL DEFAULT 1,
                $COL_IN_SYSTEM INTEGER NOT NULL DEFAULT 0,
                $COL_STRATEGY TEXT NOT NULL DEFAULT 'local_fallback',
                $COL_SIM_SLOT INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            runCatching {
                db.execSQL("ALTER TABLE $TABLE_SMS ADD COLUMN $COL_STRATEGY TEXT NOT NULL DEFAULT 'local_fallback'")
            }
            runCatching {
                db.execSQL("ALTER TABLE $TABLE_SMS ADD COLUMN $COL_SIM_SLOT INTEGER NOT NULL DEFAULT 0")
            }
        }
    }

    fun insert(record: SmsRecord): Long {
        val values = ContentValues().apply {
            if (record.systemSmsId != null) put(COL_SYSTEM_ID, record.systemSmsId)
            put(COL_SENDER_NAME, record.senderName)
            put(COL_SENDER_NUMBER, record.senderNumber)
            put(COL_BODY, record.body)
            put(COL_TIMESTAMP, record.timestamp)
            put(COL_TYPE, record.type)
            put(COL_UNREAD, if (record.isUnread) 1 else 0)
            put(COL_IN_SYSTEM, if (record.storedInSystem) 1 else 0)
            put(COL_STRATEGY, record.strategy.code)
            put(COL_SIM_SLOT, record.simSlot)
        }
        return writableDatabase.insert(TABLE_SMS, null, values)
    }

    fun getAll(): List<SmsRecord> {
        val list = mutableListOf<SmsRecord>()
        readableDatabase.query(
            TABLE_SMS,
            null,
            null,
            null,
            null,
            null,
            "$COL_TIMESTAMP DESC, $COL_ID DESC"
        ).use { c ->
            val idIdx = c.getColumnIndexOrThrow(COL_ID)
            val sysIdx = c.getColumnIndexOrThrow(COL_SYSTEM_ID)
            val nameIdx = c.getColumnIndexOrThrow(COL_SENDER_NAME)
            val numIdx = c.getColumnIndexOrThrow(COL_SENDER_NUMBER)
            val bodyIdx = c.getColumnIndexOrThrow(COL_BODY)
            val timeIdx = c.getColumnIndexOrThrow(COL_TIMESTAMP)
            val typeIdx = c.getColumnIndexOrThrow(COL_TYPE)
            val unreadIdx = c.getColumnIndexOrThrow(COL_UNREAD)
            val inSysIdx = c.getColumnIndexOrThrow(COL_IN_SYSTEM)
            val strategyIdx = c.getColumnIndex(COL_STRATEGY)
            val simIdx = c.getColumnIndex(COL_SIM_SLOT)

            while (c.moveToNext()) {
                val strategyCode = if (strategyIdx >= 0) c.getString(strategyIdx) else null
                val simSlot = if (simIdx >= 0) c.getInt(simIdx) else 0
                list.add(
                    SmsRecord(
                        id = c.getLong(idIdx),
                        systemSmsId = if (c.isNull(sysIdx)) null else c.getLong(sysIdx),
                        senderName = c.getString(nameIdx).orEmpty(),
                        senderNumber = c.getString(numIdx).orEmpty(),
                        body = c.getString(bodyIdx).orEmpty(),
                        timestamp = c.getLong(timeIdx),
                        type = c.getInt(typeIdx),
                        isUnread = c.getInt(unreadIdx) == 1,
                        storedInSystem = c.getInt(inSysIdx) == 1,
                        strategy = InsertStrategy.fromCode(strategyCode),
                        simSlot = simSlot
                    )
                )
            }
        }
        return list
    }

    fun markRead(localId: Long) {
        val values = ContentValues().apply { put(COL_UNREAD, 0) }
        writableDatabase.update(TABLE_SMS, values, "$COL_ID = ?", arrayOf(localId.toString()))
    }

    fun deleteById(localId: Long): Int {
        return writableDatabase.delete(TABLE_SMS, "$COL_ID = ?", arrayOf(localId.toString()))
    }

    companion object {
        private const val DB_NAME = "salvia_fukkum_local.db"
        private const val DB_VERSION = 2
        private const val TABLE_SMS = "prank_sms"
        private const val COL_ID = "_id"
        private const val COL_SYSTEM_ID = "system_sms_id"
        private const val COL_SENDER_NAME = "sender_name"
        private const val COL_SENDER_NUMBER = "sender_number"
        private const val COL_BODY = "body"
        private const val COL_TIMESTAMP = "timestamp"
        private const val COL_TYPE = "type"
        private const val COL_UNREAD = "is_unread"
        private const val COL_IN_SYSTEM = "in_system"
        private const val COL_STRATEGY = "strategy"
        private const val COL_SIM_SLOT = "sim_slot"
    }
}
