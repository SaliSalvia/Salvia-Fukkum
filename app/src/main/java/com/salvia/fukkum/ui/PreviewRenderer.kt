package com.salvia.fukkum.ui

import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.provider.Telephony
import android.view.Gravity
import android.view.View
import androidx.core.content.ContextCompat
import com.salvia.fukkum.R
import com.salvia.fukkum.SmsNotificationHelper
import com.salvia.fukkum.databinding.ViewTabCreateBinding
import com.salvia.fukkum.utils.DateTimeUtils

object PreviewRenderer {

    fun render(
        binding: ViewTabCreateBinding,
        senderName: String,
        senderNumber: String,
        body: String,
        timestamp: Long,
        type: Int
    ) {
        val ctx = binding.root.context
        val displayTitle = senderName.ifBlank {
            senderNumber.ifBlank { ctx.getString(R.string.preview_default_name) }
        }
        val displaySubtitle = when {
            senderName.isNotBlank() && senderNumber.isNotBlank() && senderName != senderNumber ->
                senderNumber
            else -> if (type == Telephony.Sms.MESSAGE_TYPE_INBOX) {
                ctx.getString(R.string.preview_sub_inbox)
            } else {
                ctx.getString(R.string.preview_sub_other)
            }
        }

        binding.txtPreviewSenderName.text = displayTitle
        binding.txtPreviewSenderNumber.text = displaySubtitle
        binding.txtPreviewAvatar.text = DateTimeUtils.avatarInitial(displayTitle)
        val avatarBg = (binding.txtPreviewAvatar.background?.mutate() as? GradientDrawable)
            ?: GradientDrawable().apply { shape = GradientDrawable.OVAL }
        avatarBg.setColor(SmsNotificationHelper.avatarColorFor(displayTitle))
        binding.txtPreviewAvatar.background = avatarBg

        binding.txtPreviewBody.text = body.ifBlank {
            ctx.getString(R.string.preview_default_body)
        }
        binding.txtPreviewTime.text = DateTimeUtils.formatBubbleTime(timestamp)

        when (type) {
            Telephony.Sms.MESSAGE_TYPE_SENT -> {
                binding.previewBubbleAlignment.gravity = Gravity.END
                binding.previewBubbleBox.setBackgroundResource(R.drawable.bg_bubble_sent)
                binding.txtPreviewBody.setTextColor(
                    ContextCompat.getColor(ctx, R.color.bubble_sent_text)
                )
                binding.txtPreviewTime.setTextColor(
                    ContextCompat.getColor(ctx, R.color.brand_primary_container)
                )
                binding.imgPreviewTicks.visibility = View.VISIBLE
                binding.txtPreviewBadge.text = ctx.getString(R.string.type_sent)
                binding.txtPreviewBadge.setTextColor(
                    ContextCompat.getColor(ctx, R.color.brand_primary)
                )
                binding.txtPreviewBadge.backgroundTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(ctx, R.color.brand_primary_container)
                )
            }
            Telephony.Sms.MESSAGE_TYPE_DRAFT -> {
                binding.previewBubbleAlignment.gravity = Gravity.END
                binding.previewBubbleBox.setBackgroundResource(R.drawable.bg_bubble_draft)
                binding.txtPreviewBody.setTextColor(
                    ContextCompat.getColor(ctx, R.color.bubble_draft_text)
                )
                binding.txtPreviewTime.setTextColor(
                    ContextCompat.getColor(ctx, R.color.status_warning)
                )
                binding.imgPreviewTicks.visibility = View.GONE
                binding.txtPreviewBadge.text = ctx.getString(R.string.type_draft)
                binding.txtPreviewBadge.setTextColor(
                    ContextCompat.getColor(ctx, R.color.status_warning)
                )
                binding.txtPreviewBadge.backgroundTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(ctx, R.color.status_warning_bg)
                )
            }
            Telephony.Sms.MESSAGE_TYPE_FAILED -> {
                binding.previewBubbleAlignment.gravity = Gravity.END
                binding.previewBubbleBox.setBackgroundResource(R.drawable.bg_bubble_failed)
                binding.txtPreviewBody.setTextColor(
                    ContextCompat.getColor(ctx, R.color.bubble_failed_text)
                )
                binding.txtPreviewTime.setTextColor(
                    ContextCompat.getColor(ctx, R.color.status_error)
                )
                binding.imgPreviewTicks.visibility = View.GONE
                binding.txtPreviewBadge.text = ctx.getString(R.string.type_failed)
                binding.txtPreviewBadge.setTextColor(
                    ContextCompat.getColor(ctx, R.color.status_error)
                )
                binding.txtPreviewBadge.backgroundTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(ctx, R.color.status_error_bg)
                )
            }
            else -> {
                binding.previewBubbleAlignment.gravity = Gravity.START
                binding.previewBubbleBox.setBackgroundResource(R.drawable.bg_bubble_inbox)
                binding.txtPreviewBody.setTextColor(
                    ContextCompat.getColor(ctx, R.color.bubble_inbox_text)
                )
                binding.txtPreviewTime.setTextColor(
                    ContextCompat.getColor(ctx, R.color.text_tertiary)
                )
                binding.imgPreviewTicks.visibility = View.GONE
                binding.txtPreviewBadge.text = ctx.getString(R.string.type_inbox)
                binding.txtPreviewBadge.setTextColor(
                    ContextCompat.getColor(ctx, R.color.status_success)
                )
                binding.txtPreviewBadge.backgroundTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(ctx, R.color.status_success_bg)
                )
            }
        }
    }
}
