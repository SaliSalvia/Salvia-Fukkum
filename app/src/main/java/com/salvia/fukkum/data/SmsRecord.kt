package com.salvia.fukkum.data

import android.content.Context
import android.provider.Telephony
import androidx.annotation.StringRes
import com.salvia.fukkum.R

enum class InsertStrategy(val code: String) {
    SYSTEM_FULL("system_full"),
    SYSTEM_GENERIC("system_generic"),
    SYSTEM_MINIMAL("system_minimal"),
    LOCAL_FALLBACK("local_fallback");

    @StringRes
    fun labelRes(): Int = when (this) {
        SYSTEM_FULL -> R.string.strategy_system_full
        SYSTEM_GENERIC -> R.string.strategy_system_generic
        SYSTEM_MINIMAL -> R.string.strategy_system_minimal
        LOCAL_FALLBACK -> R.string.strategy_local_fallback
    }

    companion object {
        fun fromCode(code: String?): InsertStrategy {
            return entries.firstOrNull { it.code == code } ?: LOCAL_FALLBACK
        }
    }
}

data class SmsRecord(
    val id: Long = 0L,
    val systemSmsId: Long? = null,
    val senderName: String = "",
    val senderNumber: String,
    val body: String,
    val timestamp: Long,
    val type: Int = Telephony.Sms.MESSAGE_TYPE_INBOX,
    val isUnread: Boolean = true,
    val storedInSystem: Boolean = false,
    val strategy: InsertStrategy = InsertStrategy.LOCAL_FALLBACK,
    val simSlot: Int = 0
) {
    val displayTitle: String
        get() = when {
            senderName.isNotBlank() && senderNumber.isNotBlank() && senderName != senderNumber ->
                senderName
            senderName.isNotBlank() -> senderName
            else -> senderNumber
        }

    val effectiveAddress: String
        get() = senderNumber.ifBlank { senderName }

    fun typeLabel(context: Context): String = when (type) {
        Telephony.Sms.MESSAGE_TYPE_INBOX -> context.getString(R.string.type_inbox)
        Telephony.Sms.MESSAGE_TYPE_SENT -> context.getString(R.string.type_sent)
        Telephony.Sms.MESSAGE_TYPE_DRAFT -> context.getString(R.string.type_draft)
        Telephony.Sms.MESSAGE_TYPE_FAILED -> context.getString(R.string.type_failed)
        else -> context.getString(R.string.fullscreen_title)
    }
}

sealed class SmsInsertResult {
    data class SystemSuccess(
        val systemSmsId: Long,
        val localId: Long,
        val strategy: InsertStrategy,
        val verified: Boolean
    ) : SmsInsertResult()

    data class LocalFallback(
        val localId: Long,
        val reason: String,
        val strategy: InsertStrategy = InsertStrategy.LOCAL_FALLBACK
    ) : SmsInsertResult()
}

data class SmsTemplate(
    @StringRes val chipLabelRes: Int,
    @StringRes val senderNameRes: Int,
    val senderNumber: String,
    @StringRes val bodyRes: Int,
    val type: Int = Telephony.Sms.MESSAGE_TYPE_INBOX
)

object PrankTemplates {
    val items: List<SmsTemplate> = listOf(
        SmsTemplate(
            chipLabelRes = R.string.tpl_pizza_label,
            senderNameRes = R.string.tpl_pizza_name,
            senderNumber = "09120001122",
            bodyRes = R.string.tpl_pizza_body
        ),
        SmsTemplate(
            chipLabelRes = R.string.tpl_mars_label,
            senderNameRes = R.string.tpl_mars_name,
            senderNumber = "MARS-42",
            bodyRes = R.string.tpl_mars_body
        ),
        SmsTemplate(
            chipLabelRes = R.string.tpl_surprise_label,
            senderNameRes = R.string.tpl_surprise_name,
            senderNumber = "09350004455",
            bodyRes = R.string.tpl_surprise_body
        ),
        SmsTemplate(
            chipLabelRes = R.string.tpl_cat_label,
            senderNameRes = R.string.tpl_cat_name,
            senderNumber = "MEOW-99",
            bodyRes = R.string.tpl_cat_body
        ),
        SmsTemplate(
            chipLabelRes = R.string.tpl_movie_label,
            senderNameRes = R.string.tpl_movie_name,
            senderNumber = "COMEDY",
            bodyRes = R.string.tpl_movie_body
        )
    )
}
