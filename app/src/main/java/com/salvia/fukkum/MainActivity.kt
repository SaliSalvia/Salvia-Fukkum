package com.salvia.fukkum

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.ColorStateList
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Telephony
import android.view.View
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.salvia.fukkum.data.PrankSmsLocalDb
import com.salvia.fukkum.data.PrankTemplates
import com.salvia.fukkum.data.SmsInsertResult
import com.salvia.fukkum.data.SmsRecord
import com.salvia.fukkum.databinding.ActivityMainBinding
import com.salvia.fukkum.ui.FullScreenPreviewDialog
import com.salvia.fukkum.ui.GuideTabController
import com.salvia.fukkum.ui.PreviewRenderer
import com.salvia.fukkum.ui.SmsHistoryAdapter
import com.salvia.fukkum.utils.DateTimeUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var historyAdapter: SmsHistoryAdapter
    private lateinit var localDb: PrankSmsLocalDb
    private lateinit var guideController: GuideTabController

    private var selectedDateTime: Calendar = Calendar.getInstance()
    private var selectedType: Int = Telephony.Sms.MESSAGE_TYPE_INBOX
    private var selectedDelaySeconds: Int = 0
    private var selectedSimSlot: Int = 0
    private var allHistoryItems: List<SmsRecord> = emptyList()

    private val countdownHandler = Handler(Looper.getMainLooper())
    private val countdownRunnable = object : Runnable {
        override fun run() {
            updateScheduleBanner()
            if (SmsScheduler.getScheduledTriggerTime(this@MainActivity) > 0L) {
                countdownHandler.postDelayed(this, 1000L)
            }
        }
    }

    private val smsCreatedReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            loadHistory()
            updateScheduleBanner()
        }
    }

    private val defaultSmsRoleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        refreshStatus()
    }

    private val readSmsPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        refreshStatus()
        loadHistory()
    }

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        refreshStatus()
        if (granted) {
            Toast.makeText(this, getString(R.string.msg_notif_enabled), Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        localDb = PrankSmsLocalDb(this)
        SmsNotificationHelper.ensureChannels(this)

        applyWindowInsets()
        setupBackNavigation()
        setupNavigation()
        setupComposer()
        setupHistory()
        setupGuide()
        updateLivePreview()
        updateSegmentCounter("")
        updateDateTimeLabels()
        refreshStatus()
        loadHistory()

        if (intent?.getBooleanExtra(SmsNotificationHelper.EXTRA_OPEN_HISTORY, false) == true) {
            binding.bottomNav.selectedItemId = R.id.nav_history
        }
    }

    override fun onResume() {
        super.onResume()
        ContextCompat.registerReceiver(
            this,
            smsCreatedReceiver,
            IntentFilter(ScheduledSmsReceiver.ACTION_SMS_CREATED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        refreshStatus()
        loadHistory()
        countdownHandler.removeCallbacks(countdownRunnable)
        countdownHandler.post(countdownRunnable)
    }

    override fun onPause() {
        super.onPause()
        countdownHandler.removeCallbacks(countdownRunnable)
        try {
            unregisterReceiver(smsCreatedReceiver)
        } catch (_: Exception) {
            // Safe ignore
        }
    }

    private fun applyWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.rootContainer) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.updatePadding(top = bars.top)
            binding.bottomNav.updatePadding(bottom = bars.bottom)
            insets
        }
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (binding.bottomNav.selectedItemId != R.id.nav_create) {
                    binding.bottomNav.selectedItemId = R.id.nav_create
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })
    }

    private fun setupNavigation() {
        binding.bottomNav.setOnItemSelectedListener { item ->
            binding.tabCreate.root.visibility =
                if (item.itemId == R.id.nav_create) View.VISIBLE else View.GONE
            binding.tabHistory.root.visibility =
                if (item.itemId == R.id.nav_history) View.VISIBLE else View.GONE
            binding.tabGuide.root.visibility =
                if (item.itemId == R.id.nav_guide) View.VISIBLE else View.GONE
            if (item.itemId == R.id.nav_history) {
                loadHistory()
            } else if (item.itemId == R.id.nav_guide) {
                refreshStatus()
            }
            true
        }
    }

    private fun setupComposer() {
        val c = binding.tabCreate

        PrankTemplates.items.forEach { tpl ->
            val chip = Chip(this).apply {
                text = getString(tpl.chipLabelRes)
                isClickable = true
                isCheckable = false
                setOnClickListener {
                    c.chipModeBoth.isChecked = true
                    c.editSenderName.setText(getString(tpl.senderNameRes))
                    c.editSenderNumber.setText(tpl.senderNumber)
                    c.editMessageBody.setText(getString(tpl.bodyRes))
                    c.toggleMessageType.check(R.id.btnTypeInbox)
                    updateLivePreview()
                }
            }
            c.chipGroupTemplates.addView(chip)
        }

        c.btnRoleAction.setOnClickListener {
            if (SmsDatabaseHelper.isDefaultSmsApp(this)) {
                launchRestoreDefaultSms()
            } else {
                launchRequestDefaultSms()
            }
        }

        c.btnFullScreenPreview.setOnClickListener {
            val (name, number) = currentSenderPair()
            FullScreenPreviewDialog.show(
                context = this,
                senderName = name,
                senderNumber = number,
                body = c.editMessageBody.text?.toString().orEmpty(),
                timestamp = selectedDateTime.timeInMillis,
                type = selectedType
            )
        }

        c.toggleMessageType.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            selectedType = when (checkedId) {
                R.id.btnTypeSent -> Telephony.Sms.MESSAGE_TYPE_SENT
                R.id.btnTypeDraft -> Telephony.Sms.MESSAGE_TYPE_DRAFT
                R.id.btnTypeFailed -> Telephony.Sms.MESSAGE_TYPE_FAILED
                else -> Telephony.Sms.MESSAGE_TYPE_INBOX
            }
            val isInbox = selectedType == Telephony.Sms.MESSAGE_TYPE_INBOX
            c.switchMarkUnread.visibility = if (isInbox) View.VISIBLE else View.GONE
            c.switchNotification.visibility = if (isInbox) View.VISIBLE else View.GONE
            updateLivePreview()
        }

        c.chipGroupSenderMode.setOnCheckedStateChangeListener { _, checkedIds ->
            val id = checkedIds.firstOrNull() ?: R.id.chipModeBoth
            c.layoutSenderName.visibility = if (id == R.id.chipModeNumber) View.GONE else View.VISIBLE
            c.layoutSenderNumber.visibility = if (id == R.id.chipModeName) View.GONE else View.VISIBLE
            updateLivePreview()
        }

        c.chipGroupSimSlot.setOnCheckedStateChangeListener { _, checkedIds ->
            selectedSimSlot = when (checkedIds.firstOrNull()) {
                R.id.chipSim1 -> 1
                R.id.chipSim2 -> 2
                else -> 0
            }
        }

        c.editSenderName.doAfterTextChanged { updateLivePreview() }
        c.editSenderNumber.doAfterTextChanged { updateLivePreview() }
        c.editMessageBody.doAfterTextChanged { text ->
            updateSegmentCounter(text?.toString().orEmpty())
            updateLivePreview()
        }

        c.chipTimeNow.setOnClickListener { applyTimeOffsetMinutes(0) }
        c.chipTime5m.setOnClickListener { applyTimeOffsetMinutes(-5) }
        c.chipTime1h.setOnClickListener { applyTimeOffsetMinutes(-60) }
        c.chipTimeYesterday.setOnClickListener { applyTimeOffsetMinutes(-24 * 60) }

        c.btnSelectDate.setOnClickListener {
            DatePickerDialog(
                this,
                { _, year, month, day ->
                    selectedDateTime.set(Calendar.YEAR, year)
                    selectedDateTime.set(Calendar.MONTH, month)
                    selectedDateTime.set(Calendar.DAY_OF_MONTH, day)
                    updateDateTimeLabels()
                    updateLivePreview()
                },
                selectedDateTime.get(Calendar.YEAR),
                selectedDateTime.get(Calendar.MONTH),
                selectedDateTime.get(Calendar.DAY_OF_MONTH)
            ).show()
        }

        c.btnSelectTime.setOnClickListener {
            TimePickerDialog(
                this,
                { _, hour, minute ->
                    selectedDateTime.set(Calendar.HOUR_OF_DAY, hour)
                    selectedDateTime.set(Calendar.MINUTE, minute)
                    selectedDateTime.set(Calendar.SECOND, 0)
                    updateDateTimeLabels()
                    updateLivePreview()
                },
                selectedDateTime.get(Calendar.HOUR_OF_DAY),
                selectedDateTime.get(Calendar.MINUTE),
                true
            ).show()
        }

        c.chipGroupDelay.setOnCheckedStateChangeListener { _, checkedIds ->
            selectedDelaySeconds = when (checkedIds.firstOrNull()) {
                R.id.chipDelay5 -> 5
                R.id.chipDelay10 -> 10
                R.id.chipDelay30 -> 30
                R.id.chipDelay60 -> 60
                else -> 0
            }
            c.btnGenerate.text = if (selectedDelaySeconds > 0) {
                getString(R.string.btn_schedule_sms, selectedDelaySeconds)
            } else {
                getString(R.string.btn_generate_now)
            }
        }

        c.btnCancelSchedule.setOnClickListener {
            SmsScheduler.cancel(this)
            updateScheduleBanner()
            Toast.makeText(this, getString(R.string.toast_schedule_cancelled), Toast.LENGTH_SHORT).show()
        }

        c.btnGenerate.setOnClickListener { handleGenerateSms() }
    }

    private fun setupHistory() {
        historyAdapter = SmsHistoryAdapter { record -> showHistoryActionDialog(record) }
        binding.tabHistory.recyclerHistory.apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = historyAdapter
        }
        binding.tabHistory.chipGroupHistoryFilter.setOnCheckedStateChangeListener { _, _ ->
            applyHistoryFilter()
        }
        binding.tabHistory.btnRefreshHistory.setOnClickListener { loadHistory() }
        binding.tabHistory.btnEmptyGoCreate.setOnClickListener {
            binding.bottomNav.selectedItemId = R.id.nav_create
        }
    }

    private fun setupGuide() {
        guideController = GuideTabController(
            context = this,
            binding = binding.tabGuide,
            onRequestDefaultSms = { launchRequestDefaultSms() },
            onRestoreDefaultSms = { launchRestoreDefaultSms() },
            onRequestReadSms = { readSmsPermissionLauncher.launch(Manifest.permission.READ_SMS) },
            onRequestNotif = { requestNotifPermission() }
        )
        guideController.bind()
    }

    private fun requestNotifPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            Toast.makeText(this, getString(R.string.msg_notif_already_on), Toast.LENGTH_SHORT).show()
        }
    }

    private fun handleGenerateSms() {
        val c = binding.tabCreate
        val (senderName, senderNumber) = currentSenderPair()
        val body = c.editMessageBody.text?.toString().orEmpty().trim()
        val modeId = c.chipGroupSenderMode.checkedChipId

        if (senderName.isBlank() && senderNumber.isBlank()) {
            val target = if (modeId == R.id.chipModeName) c.layoutSenderName else c.layoutSenderNumber
            target.error = getString(R.string.error_sender_required)
            return
        }
        c.layoutSenderName.error = null
        c.layoutSenderNumber.error = null

        if (body.isBlank()) {
            c.layoutMessageBody.error = getString(R.string.error_body_required)
            return
        }
        c.layoutMessageBody.error = null

        val showNotif = c.switchNotification.isChecked && selectedType == Telephony.Sms.MESSAGE_TYPE_INBOX
        val soundVibrate = c.switchSoundVibrate.isChecked
        val markUnread = c.switchMarkUnread.isChecked
        val timestamp = selectedDateTime.timeInMillis

        if (showNotif && !SmsNotificationHelper.hasNotificationPermission(this) &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        ) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        if (selectedDelaySeconds > 0) {
            SmsScheduler.schedule(
                context = this,
                delaySeconds = selectedDelaySeconds,
                senderName = senderName,
                senderNumber = senderNumber,
                body = body,
                timestamp = System.currentTimeMillis() + selectedDelaySeconds * 1000L,
                type = selectedType,
                markUnread = markUnread,
                showNotification = showNotif,
                soundVibrate = soundVibrate,
                simSlot = selectedSimSlot
            )
            updateScheduleBanner()
            countdownHandler.removeCallbacks(countdownRunnable)
            countdownHandler.post(countdownRunnable)
            Toast.makeText(
                this,
                getString(R.string.toast_scheduled, selectedDelaySeconds),
                Toast.LENGTH_LONG
            ).show()
            return
        }

        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                SmsDatabaseHelper.createAndRecordSms(
                    context = this@MainActivity,
                    senderName = senderName,
                    senderNumber = senderNumber,
                    body = body,
                    timestamp = timestamp,
                    type = selectedType,
                    markUnread = markUnread,
                    simSlot = selectedSimSlot
                )
            }

            val (localId, sysId) = when (result) {
                is SmsInsertResult.SystemSuccess -> {
                    val strategyName = getString(result.strategy.labelRes())
                    Toast.makeText(
                        this@MainActivity,
                        getString(R.string.msg_inserted_system_verified, strategyName),
                        Toast.LENGTH_LONG
                    ).show()
                    result.localId to result.systemSmsId
                }
                is SmsInsertResult.LocalFallback -> {
                    Toast.makeText(
                        this@MainActivity,
                        getString(R.string.msg_inserted_local, result.reason),
                        Toast.LENGTH_LONG
                    ).show()
                    result.localId to -1L
                }
            }

            if (showNotif) {
                SmsNotificationHelper.showIncomingSmsNotification(
                    context = this@MainActivity,
                    senderDisplay = senderName.ifBlank { senderNumber },
                    senderAddress = senderNumber.ifBlank { senderName },
                    body = body,
                    timestamp = timestamp,
                    playSoundAndVibrate = soundVibrate,
                    localId = localId,
                    systemSmsId = sysId
                )
            } else if (soundVibrate) {
                SmsNotificationHelper.playAlertFeedback(this@MainActivity)
            }

            loadHistory()
        }
    }

    private fun showHistoryActionDialog(record: SmsRecord) {
        val strategyText = getString(record.strategy.labelRes())
        val message = buildString {
            append("${record.effectiveAddress} • ${record.typeLabel(this@MainActivity)}\n")
            append("${DateTimeUtils.formatTimestamp(record.timestamp)} • $strategyText\n\n")
            append(record.body)
        }

        MaterialAlertDialogBuilder(this)
            .setTitle(record.displayTitle)
            .setMessage(message)
            .setPositiveButton(getString(R.string.action_fullscreen)) { _, _ ->
                FullScreenPreviewDialog.show(
                    context = this,
                    senderName = record.senderName,
                    senderNumber = record.senderNumber,
                    body = record.body,
                    timestamp = record.timestamp,
                    type = record.type
                )
            }
            .setNeutralButton(getString(R.string.action_notify_again)) { _, _ ->
                SmsNotificationHelper.showIncomingSmsNotification(
                    context = this,
                    senderDisplay = record.displayTitle,
                    senderAddress = record.effectiveAddress,
                    body = record.body,
                    timestamp = System.currentTimeMillis(),
                    playSoundAndVibrate = true,
                    localId = record.id,
                    systemSmsId = record.systemSmsId ?: -1L
                )
            }
            .setNegativeButton(getString(R.string.action_delete)) { _, _ ->
                deleteRecord(record)
            }
            .show()
    }

    private fun deleteRecord(record: SmsRecord) {
        lifecycleScope.launch {
            var sysDeleteOk = true
            withContext(Dispatchers.IO) {
                if (record.storedInSystem && record.systemSmsId != null) {
                    sysDeleteOk = SmsDatabaseHelper.deleteSystemSms(this@MainActivity, record.systemSmsId)
                }
                localDb.deleteById(record.id)
            }
            val msgRes = if (sysDeleteOk) R.string.msg_deleted_ok else R.string.msg_deleted_system_fail
            Toast.makeText(this@MainActivity, getString(msgRes), Toast.LENGTH_SHORT).show()
            loadHistory()
        }
    }

    private fun loadHistory() {
        lifecycleScope.launch {
            allHistoryItems = withContext(Dispatchers.IO) { localDb.getAll() }
            applyHistoryFilter()
        }
    }

    private fun applyHistoryFilter() {
        val checked = binding.tabHistory.chipGroupHistoryFilter.checkedChipId
        val filtered = when (checked) {
            R.id.chipFilterSystem -> allHistoryItems.filter { it.storedInSystem }
            R.id.chipFilterLocal -> allHistoryItems.filter { !it.storedInSystem }
            R.id.chipFilterInbox -> allHistoryItems.filter { it.type == Telephony.Sms.MESSAGE_TYPE_INBOX }
            R.id.chipFilterSent -> allHistoryItems.filter { it.type == Telephony.Sms.MESSAGE_TYPE_SENT }
            else -> allHistoryItems
        }
        historyAdapter.submitList(filtered)
        val empty = filtered.isEmpty()
        binding.tabHistory.layoutHistoryEmpty.visibility = if (empty) View.VISIBLE else View.GONE
        binding.tabHistory.recyclerHistory.visibility = if (empty) View.GONE else View.VISIBLE
    }

    private fun currentSenderPair(): Pair<String, String> {
        val c = binding.tabCreate
        val modeId = c.chipGroupSenderMode.checkedChipId
        val name = if (modeId == R.id.chipModeNumber) "" else c.editSenderName.text?.toString().orEmpty().trim()
        val number = if (modeId == R.id.chipModeName) "" else c.editSenderNumber.text?.toString().orEmpty().trim()
        return name to number
    }

    private fun updateSegmentCounter(text: String) {
        val info = DateTimeUtils.calculateSmsSegments(text)
        val enc = getString(if (info.isUnicode) R.string.encoding_unicode else R.string.encoding_gsm)
        binding.tabCreate.txtSegmentCounter.text = getString(
            R.string.segment_counter_format,
            info.length,
            info.perSegmentLimit,
            info.segments,
            enc
        )
    }

    private fun applyTimeOffsetMinutes(offsetMinutes: Int) {
        selectedDateTime = Calendar.getInstance().apply {
            add(Calendar.MINUTE, offsetMinutes)
            set(Calendar.SECOND, 0)
        }
        updateDateTimeLabels()
        updateLivePreview()
    }

    private fun updateDateTimeLabels() {
        val millis = selectedDateTime.timeInMillis
        binding.tabCreate.btnSelectDate.text = DateTimeUtils.formatDateOnly(millis)
        binding.tabCreate.btnSelectTime.text = DateTimeUtils.formatTimeOnly(millis)
    }

    private fun updateLivePreview() {
        val (name, number) = currentSenderPair()
        PreviewRenderer.render(
            binding = binding.tabCreate,
            senderName = name,
            senderNumber = number,
            body = binding.tabCreate.editMessageBody.text?.toString().orEmpty(),
            timestamp = selectedDateTime.timeInMillis,
            type = selectedType
        )
    }

    private fun updateScheduleBanner() {
        val triggerAt = SmsScheduler.getScheduledTriggerTime(this)
        val remainingSec = ((triggerAt - System.currentTimeMillis()) / 1000L).toInt()
        if (triggerAt > 0L && remainingSec >= 0) {
            binding.tabCreate.cardScheduledBanner.visibility = View.VISIBLE
            binding.tabCreate.txtScheduledCountdown.text = getString(R.string.scheduled_countdown, remainingSec)
        } else {
            binding.tabCreate.cardScheduledBanner.visibility = View.GONE
        }
    }

    private fun refreshStatus() {
        val isDefault = SmsDatabaseHelper.isDefaultSmsApp(this)
        val modeColor = ContextCompat.getColor(this, if (isDefault) R.color.status_success else R.color.status_warning)
        val modeBg = ContextCompat.getColor(this, if (isDefault) R.color.status_success_bg else R.color.status_warning_bg)

        binding.txtHeaderModePill.text = getString(if (isDefault) R.string.mode_real else R.string.mode_sim)
        binding.txtHeaderModePill.setTextColor(modeColor)
        binding.txtHeaderModePill.backgroundTintList = ColorStateList.valueOf(modeBg)

        val c = binding.tabCreate
        c.cardRoleStatus.setCardBackgroundColor(modeBg)
        c.cardRoleStatus.strokeColor = modeColor
        c.imgRoleIcon.setImageResource(if (isDefault) R.drawable.ic_verified else R.drawable.ic_warning)
        c.imgRoleIcon.imageTintList = ColorStateList.valueOf(modeColor)
        c.txtRoleTitle.text = getString(
            if (isDefault) R.string.status_default_active_title else R.string.status_default_inactive_title
        )
        c.txtRoleDesc.text = getString(
            if (isDefault) R.string.status_default_active_desc else R.string.status_default_inactive_desc
        )
        c.btnRoleAction.text = getString(
            if (isDefault) R.string.btn_restore_default else R.string.btn_set_default
        )

        guideController.refreshStatus()
    }

    private fun launchRequestDefaultSms() {
        val candidates = SmsDatabaseHelper.getDefaultSmsRequestIntents(this)
        for (intent in candidates) {
            try {
                defaultSmsRoleLauncher.launch(intent)
                return
            } catch (_: Exception) {
                // Try next fallback intent
            }
        }
        Toast.makeText(this, getString(R.string.msg_default_role_unavailable), Toast.LENGTH_LONG).show()
    }

    private fun launchRestoreDefaultSms() {
        try {
            defaultSmsRoleLauncher.launch(SmsDatabaseHelper.createRestoreDefaultSmsIntent(this))
        } catch (_: Exception) {
            Toast.makeText(this, getString(R.string.msg_restore_manual), Toast.LENGTH_LONG).show()
        }
    }
}
