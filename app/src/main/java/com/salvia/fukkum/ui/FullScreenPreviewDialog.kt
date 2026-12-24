package com.salvia.fukkum.ui

import android.app.Dialog
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.provider.Telephony
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import androidx.core.content.ContextCompat
import com.salvia.fukkum.R
import com.salvia.fukkum.SmsNotificationHelper
import com.salvia.fukkum.databinding.DialogFullscreenSmsBinding
import com.salvia.fukkum.utils.DateTimeUtils

object FullScreenPreviewDialog {

    fun show(
        context: Context,
        senderName: String,
        senderNumber: String,
        body: String,
        timestamp: Long,
        type: Int
    ) {
        val dialog = Dialog(context, android.R.style.Theme_DeviceDefault_NoActionBar)
        val binding = DialogFullscreenSmsBinding.inflate(LayoutInflater.from(context))
        dialog.setContentView(binding.root)
        dialog.window?.setLayout(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT
        )

        val title = senderName.ifBlank {
            senderNumber.ifBlank { context.getString(R.string.preview_default_name) }
        }
        val subtitle = when {
            senderName.isNotBlank() && senderNumber.isNotBlank() && senderName != senderNumber ->
                senderNumber
            else -> context.getString(R.string.fullscreen_title)
        }

        binding.txtFsSenderName.text = title
        binding.txtFsSenderNumber.text = subtitle
        binding.txtFsAvatar.text = DateTimeUtils.avatarInitial(title)
        val avatarBg = (binding.txtFsAvatar.background?.mutate() as? GradientDrawable)
            ?: GradientDrawable().apply { shape = GradientDrawable.OVAL }
        avatarBg.setColor(SmsNotificationHelper.avatarColorFor(title))
        binding.txtFsAvatar.background = avatarBg

        binding.txtFsDateChip.text = DateTimeUtils.formatTimestamp(timestamp)
        binding.txtFsBody.text = body.ifBlank { context.getString(R.string.preview_default_body) }

        val timeText = DateTimeUtils.formatTimeOnly(timestamp)
        when (type) {
            Telephony.Sms.MESSAGE_TYPE_SENT -> {
                binding.fsBubbleAlign.gravity = Gravity.END
                binding.fsBubbleBox.setBackgroundResource(R.drawable.bg_bubble_sent)
                binding.txtFsBody.setTextColor(ContextCompat.getColor(context, R.color.bubble_sent_text))
                binding.txtFsMeta.setTextColor(ContextCompat.getColor(context, R.color.brand_primary_container))
                binding.txtFsMeta.text = "$timeText • ${context.getString(R.string.fullscreen_delivered)}"
                binding.imgFsTicks.visibility = View.VISIBLE
            }
            Telephony.Sms.MESSAGE_TYPE_DRAFT -> {
                binding.fsBubbleAlign.gravity = Gravity.END
                binding.fsBubbleBox.setBackgroundResource(R.drawable.bg_bubble_draft)
                binding.txtFsBody.setTextColor(ContextCompat.getColor(context, R.color.bubble_draft_text))
                binding.txtFsMeta.setTextColor(ContextCompat.getColor(context, R.color.status_warning))
                binding.txtFsMeta.text = "$timeText • ${context.getString(R.string.fullscreen_draft)}"
                binding.imgFsTicks.visibility = View.GONE
            }
            Telephony.Sms.MESSAGE_TYPE_FAILED -> {
                binding.fsBubbleAlign.gravity = Gravity.END
                binding.fsBubbleBox.setBackgroundResource(R.drawable.bg_bubble_failed)
                binding.txtFsBody.setTextColor(ContextCompat.getColor(context, R.color.bubble_failed_text))
                binding.txtFsMeta.setTextColor(ContextCompat.getColor(context, R.color.status_error))
                binding.txtFsMeta.text = "$timeText • ${context.getString(R.string.fullscreen_failed)}"
                binding.imgFsTicks.visibility = View.GONE
            }
            else -> {
                binding.fsBubbleAlign.gravity = Gravity.START
                binding.fsBubbleBox.setBackgroundResource(R.drawable.bg_bubble_inbox)
                binding.txtFsBody.setTextColor(ContextCompat.getColor(context, R.color.bubble_inbox_text))
                binding.txtFsMeta.setTextColor(ContextCompat.getColor(context, R.color.text_tertiary))
                binding.txtFsMeta.text = timeText
                binding.imgFsTicks.visibility = View.GONE
            }
        }

        binding.btnFsBack.setOnClickListener { dialog.dismiss() }
        binding.btnFsClose.setOnClickListener { dialog.dismiss() }
        dialog.show()
    }
}
