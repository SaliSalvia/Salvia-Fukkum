package com.salvia.fukkum.ui

import android.content.Context
import android.widget.Toast
import com.salvia.fukkum.R
import com.salvia.fukkum.SmsDatabaseHelper
import com.salvia.fukkum.SmsNotificationHelper
import com.salvia.fukkum.databinding.ViewTabGuideBinding
import com.salvia.fukkum.utils.DeviceCompatHelper
import com.salvia.fukkum.utils.LocaleHelper

class GuideTabController(
    private val context: Context,
    private val binding: ViewTabGuideBinding,
    private val onRequestDefaultSms: () -> Unit,
    private val onRestoreDefaultSms: () -> Unit,
    private val onRequestReadSms: () -> Unit,
    private val onRequestNotif: () -> Unit
) {
    private var suppressLanguageCallback = false

    fun bind() {
        syncLanguageSelection()

        binding.chipGroupLanguage.setOnCheckedStateChangeListener { _, checkedIds ->
            if (suppressLanguageCallback) return@setOnCheckedStateChangeListener
            val tag = when (checkedIds.firstOrNull()) {
                R.id.chipLangEn -> LocaleHelper.TAG_ENGLISH
                R.id.chipLangFa -> LocaleHelper.TAG_PERSIAN
                else -> LocaleHelper.TAG_SYSTEM
            }
            if (tag != LocaleHelper.currentLanguageTag()) {
                LocaleHelper.applyLanguage(tag)
            }
        }

        val diag = DeviceCompatHelper.diagnose()
        binding.txtDeviceSummary.text = diag.summaryLine
        binding.txtDeviceNote.text = if (diag.isHyperOs || diag.isXiaomiFamily || diag.isAndroid15OrNewer) {
            context.getString(R.string.guide_device_hyperos_note)
        } else {
            context.getString(R.string.guide_device_standard_note)
        }

        binding.btnHyperOsAutostart.setOnClickListener {
            showSettingsToast(DeviceCompatHelper.openAutostartSettings(context))
        }
        binding.btnHyperOsPerms.setOnClickListener {
            showSettingsToast(DeviceCompatHelper.openPopupAndLockscreenPermissions(context))
        }
        binding.btnBatterySettings.setOnClickListener {
            showSettingsToast(DeviceCompatHelper.openBatterySettings(context))
        }
        binding.btnDefaultAppsSettings.setOnClickListener {
            showSettingsToast(DeviceCompatHelper.openDefaultAppsSettings(context))
        }

        binding.btnGuideRole.setOnClickListener {
            if (SmsDatabaseHelper.isDefaultSmsApp(context)) {
                onRestoreDefaultSms()
            } else {
                onRequestDefaultSms()
            }
        }
        binding.btnGuideReadSms.setOnClickListener { onRequestReadSms() }
        binding.btnGuideNotif.setOnClickListener { onRequestNotif() }
        binding.btnGuideRestoreDefault.setOnClickListener { onRestoreDefaultSms() }

        binding.btnTestNotification.setOnClickListener {
            if (!SmsNotificationHelper.hasNotificationPermission(context)) {
                onRequestNotif()
                return@setOnClickListener
            }
            SmsNotificationHelper.showIncomingSmsNotification(
                context = context,
                senderDisplay = context.getString(R.string.preview_default_name),
                senderAddress = "09120001122",
                body = context.getString(R.string.test_notif_body),
                timestamp = System.currentTimeMillis(),
                playSoundAndVibrate = true
            )
            Toast.makeText(context, context.getString(R.string.msg_notification_sent), Toast.LENGTH_SHORT).show()
        }
    }

    fun refreshStatus() {
        syncLanguageSelection()

        val isDefault = SmsDatabaseHelper.isDefaultSmsApp(context)
        val hasRead = SmsDatabaseHelper.hasReadSmsPermission(context)
        val hasNotif = SmsNotificationHelper.hasNotificationPermission(context)

        val currentPkg = SmsDatabaseHelper.getCurrentDefaultSmsPackage(context)
        binding.txtGuideRoleDesc.text = if (!currentPkg.isNullOrBlank()) {
            context.getString(R.string.guide_role_current_pkg, currentPkg)
        } else {
            context.getString(R.string.guide_role_sms_desc)
        }
        binding.btnGuideRole.text = if (isDefault) {
            context.getString(R.string.status_active_check)
        } else {
            context.getString(R.string.btn_set_default)
        }
        binding.btnGuideReadSms.text = if (hasRead) {
            context.getString(R.string.status_active_check)
        } else {
            context.getString(R.string.btn_grant)
        }
        binding.btnGuideReadSms.isEnabled = !hasRead

        binding.btnGuideNotif.text = if (hasNotif) {
            context.getString(R.string.status_active_check)
        } else {
            context.getString(R.string.btn_set_default)
        }
        binding.btnGuideNotif.isEnabled = !hasNotif
    }

    private fun syncLanguageSelection() {
        suppressLanguageCallback = true
        val targetId = when (LocaleHelper.currentLanguageTag()) {
            LocaleHelper.TAG_ENGLISH -> R.id.chipLangEn
            LocaleHelper.TAG_PERSIAN -> R.id.chipLangFa
            else -> R.id.chipLangSystem
        }
        binding.chipGroupLanguage.check(targetId)
        suppressLanguageCallback = false
    }

    private fun showSettingsToast(opened: Boolean) {
        val msgRes = if (opened) R.string.msg_settings_opened else R.string.msg_settings_unavailable
        Toast.makeText(context, context.getString(msgRes), Toast.LENGTH_SHORT).show()
    }
}
