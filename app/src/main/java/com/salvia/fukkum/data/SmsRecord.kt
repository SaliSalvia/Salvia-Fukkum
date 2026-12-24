package com.salvia.fukkum.data

import android.provider.Telephony

data class SmsRecord(
    val id: Long = 0L,
    val systemSmsId: Long? = null,
    val senderName: String = "",
    val senderNumber: String,
    val body: String,
    val timestamp: Long,
    val type: Int = Telephony.Sms.MESSAGE_TYPE_INBOX,
    val isUnread: Boolean = true,
    val storedInSystem: Boolean = false
) {
    val displayTitle: String
        get() = when {
            senderName.isNotBlank() && senderNumber.isNotBlank() && senderName != senderNumber ->
                senderName
            senderName.isNotBlank() -> senderName
            else -> senderNumber
        }

    val effectiveAddress: String
        get() = when {
            senderNumber.isNotBlank() -> senderNumber
            else -> senderName
        }

    val typeLabel: String
        get() = when (type) {
            Telephony.Sms.MESSAGE_TYPE_INBOX -> "دریافتی"
            Telephony.Sms.MESSAGE_TYPE_SENT -> "ارسالی"
            Telephony.Sms.MESSAGE_TYPE_DRAFT -> "پیش‌نویس"
            Telephony.Sms.MESSAGE_TYPE_FAILED -> "ناموفق"
            else -> "پیامک"
        }
}

sealed class SmsInsertResult {
    data class SystemSuccess(val systemSmsId: Long, val localId: Long) : SmsInsertResult()
    data class LocalFallback(val localId: Long, val reason: String) : SmsInsertResult()
}

data class SmsTemplate(
    val chipLabel: String,
    val senderName: String,
    val senderNumber: String,
    val body: String,
    val type: Int = Telephony.Sms.MESSAGE_TYPE_INBOX
)

object PrankTemplates {
    val items: List<SmsTemplate> = listOf(
        SmsTemplate(
            chipLabel = "دعوت به پیتزا",
            senderName = "شورای دوستان",
            senderNumber = "09120001122",
            body = "تبریک! قرعه‌کشی انجام شد و امشب پیتزای کل جمع مهمون توئه! تا ۳۰ دقیقه دیگه آدرس رو می‌فرستیم."
        ),
        SmsTemplate(
            chipLabel = "پیام از فضا",
            senderName = "ایستگاه مریخ",
            senderNumber = "MARS-42",
            body = "سیگنال شما توسط ایستگاه فضایی مریخ دریافت شد. لطفاً برای تحویل بسته‌ی ناشناس آماده باشید!"
        ),
        SmsTemplate(
            chipLabel = "سوپرایز دوستانه",
            senderName = "رفیق صمیمی",
            senderNumber = "09350004455",
            body = "فوری! یه خبر خیلی خنده‌دار دارم که فقط خودت باید بشنوی. همین الان بهم زنگ بزن!"
        ),
        SmsTemplate(
            chipLabel = "پیام گربه",
            senderName = "گربه خونه",
            senderNumber = "MEOW-99",
            body = "میو! ظرف غذام خالی شده. اگر تا ساعت ۸ برنگردی، کنترل تلویزیون رو قایم می‌کنم!"
        ),
        SmsTemplate(
            chipLabel = "بلیت فیلم طنز",
            senderName = "سینما کمدی",
            senderNumber = "CINEMA",
            body = "یادآوری شوخی: رزرو ۲ صندلی ردیف آخر برای تماشای کمدی امشب ثبت شد. پاپ‌کورن یادت نره!"
        )
    )
}
