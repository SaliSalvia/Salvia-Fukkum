package com.salvia.fukkum.ui

import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.salvia.fukkum.R
import com.salvia.fukkum.SmsNotificationHelper
import com.salvia.fukkum.data.SmsRecord
import com.salvia.fukkum.databinding.ItemSmsHistoryBinding
import com.salvia.fukkum.utils.DateTimeUtils

class SmsHistoryAdapter(
    private val onItemClick: (SmsRecord) -> Unit
) : ListAdapter<SmsRecord, SmsHistoryAdapter.SmsViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SmsViewHolder {
        val binding = ItemSmsHistoryBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return SmsViewHolder(binding, onItemClick)
    }

    override fun onBindViewHolder(holder: SmsViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class SmsViewHolder(
        private val binding: ItemSmsHistoryBinding,
        private val onItemClick: (SmsRecord) -> Unit
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(record: SmsRecord) {
            val ctx = binding.root.context
            val title = record.displayTitle

            binding.txtItemAvatar.text = DateTimeUtils.avatarInitial(title)
            val avatarBg = (binding.txtItemAvatar.background?.mutate() as? GradientDrawable)
                ?: GradientDrawable().apply { shape = GradientDrawable.OVAL }
            avatarBg.setColor(SmsNotificationHelper.avatarColorFor(title))
            binding.txtItemAvatar.background = avatarBg

            binding.txtItemSender.text = if (
                record.senderName.isNotBlank() &&
                record.senderNumber.isNotBlank() &&
                record.senderName != record.senderNumber
            ) {
                "${record.senderName} (${record.senderNumber})"
            } else {
                title
            }
            binding.txtItemBody.text = record.body
            binding.txtItemTime.text = DateTimeUtils.formatBubbleTime(record.timestamp)
            binding.txtItemType.text = "${record.typeLabel(ctx)} • ${ctx.getString(record.strategy.labelRes())}"

            if (record.storedInSystem) {
                binding.txtItemSourceBadge.text = ctx.getString(R.string.badge_system)
                binding.txtItemSourceBadge.setTextColor(
                    ContextCompat.getColor(ctx, R.color.status_success)
                )
                binding.txtItemSourceBadge.backgroundTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(ctx, R.color.status_success_bg)
                )
            } else {
                binding.txtItemSourceBadge.text = ctx.getString(R.string.badge_local)
                binding.txtItemSourceBadge.setTextColor(
                    ContextCompat.getColor(ctx, R.color.status_warning)
                )
                binding.txtItemSourceBadge.backgroundTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(ctx, R.color.status_warning_bg)
                )
            }

            binding.dotUnread.visibility = if (record.isUnread) View.VISIBLE else View.GONE
            binding.root.setOnClickListener { onItemClick(record) }
        }
    }

    private object DiffCallback : DiffUtil.ItemCallback<SmsRecord>() {
        override fun areItemsTheSame(oldItem: SmsRecord, newItem: SmsRecord): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: SmsRecord, newItem: SmsRecord): Boolean {
            return oldItem == newItem
        }
    }
}
