package com.salvia.fukkum.utils

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class SmsSegmentInfo(
    val length: Int,
    val segments: Int,
    val perSegmentLimit: Int,
    val isUnicode: Boolean
)

object DateTimeUtils {

    fun formatTimestamp(timestamp: Long): String {
        val sdf = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US)
        return sdf.format(Date(timestamp))
    }

    fun formatDateOnly(timestamp: Long): String {
        val sdf = SimpleDateFormat("yyyy/MM/dd", Locale.US)
        return sdf.format(Date(timestamp))
    }

    fun formatTimeOnly(timestamp: Long): String {
        val sdf = SimpleDateFormat("HH:mm", Locale.US)
        return sdf.format(Date(timestamp))
    }

    fun formatBubbleTime(timestamp: Long): String {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply { timeInMillis = timestamp }
        val sameDay = now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)
        return if (sameDay) {
            formatTimeOnly(timestamp)
        } else {
            formatTimestamp(timestamp)
        }
    }

    fun getCurrentTimestamp(): Long = System.currentTimeMillis()

    fun calculateSmsSegments(text: String): SmsSegmentInfo {
        if (text.isEmpty()) {
            return SmsSegmentInfo(0, 1, 160, false)
        }
        val isUnicode = text.any { it.code > 127 }
        val len = text.length
        return if (isUnicode) {
            val segments = if (len <= 70) 1 else (len + 66) / 67
            val limit = if (segments == 1) 70 else 67
            SmsSegmentInfo(len, segments, limit, true)
        } else {
            val segments = if (len <= 160) 1 else (len + 152) / 153
            val limit = if (segments == 1) 160 else 153
            SmsSegmentInfo(len, segments, limit, false)
        }
    }

    fun avatarInitial(label: String): String {
        val cleaned = label.trim()
        if (cleaned.isEmpty()) return "?"
        val first = cleaned.first()
        return if (first.isLetter()) first.uppercaseChar().toString() else "#"
    }
}
