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

    private var selectedDateTime: Calendar = Calendar.getInstance()
    private var selectedType: Int = Telephony.Sms.MESSAGE_TYPE_INBOX
    private var selectedDelaySeconds: Int = 0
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
        refreshRoleAndPermissionStatus()
    }

    private val readSmsPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        refreshRoleAndPermissionStatus()
        loadHistory()
    }

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        refreshRoleAndPermissionStatus()
        if (granted) {
            Toast.makeText(this, "اجازه نمایش اعلان‌ها فعال شد.", Toast.LENGTH_SHORT).show()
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
        setupNavigation()
        setupComposer()
        setupHistory()
        setupGuide()
        updateLivePreview()
        updateDateTimeLabels()
        refreshRoleAndPermissionStatus()
        loadHistory()

        if (intent?.getBooleanExtra(SmsNotificationHelper.EXTRA_OPEN_HISTORY, false) == true) {
            binding.bottomNav.selectedItemId = R.id.nav_history
        }
    }

    override fun onResume() {
        super.onResume()
        val filter = IntentFilter(ScheduledSmsReceiver.ACTION_SMS_CREATED)
        ContextCompat.registerReceiver(
            this,
            smsCreatedReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        refreshRoleAndPermissionStatus()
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
            // Receiver already unregistered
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
                refreshRoleAndPermissionStatus()
            }
            true
        }
    }

    private fun setupComposer() {
        val c = binding.tabCreate

        // Populate fun prank template chips
        PrankTemplates.items.forEach { tpl ->
            val chip = Chip(this).apply {
                text = tpl.chipLabel
                isClickable = true
                isCheckable = false
                setOnClickListener {
                    c.chipModeBoth.isChecked = true
                    c.editSenderName.setText(tpl.senderName)
                    c.editSenderNumber.setText(tpl.senderNumber)
                    c.editMessageBody.setText(tpl.body)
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
            c.layoutSenderName.visibility =
                if (id == R.id.chipModeNumber) View.GONE else View.VISIBLE
            c.layoutSenderNumber.visibility =
                if (id == R.id.chipModeName) View.GONE else View.VISIBLE
            updateLivePreview()
        }

        c.editSenderName.doAfterTextChanged { updateLivePreview() }
        c.editSenderNumber.doAfterTextChanged { updateLivePreview() }
        c.editMessageBody.doAfterTextChanged { text ->
            val info = DateTimeUtils.calculateSmsSegments(text?.toString().orEmpty())
            val enc = if (info.isUnicode) "فارسی/یونیکد" else "انگلیسی"
            c.txtSegmentCounter.text =
                "${info.length} / ${info.perSegmentLimit} • ${info.segments} پیامک ($enc)"
            updateLivePreview()
        }

        // Quick time presets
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
                getString(R.string.btn_schedule_sms) + " (${selectedDelaySeconds}s)"
            } else {
                getString(R.string.btn_generate_now)
            }
        }

        c.btnCancelSchedule.setOnClickListener {
            SmsScheduler.cancel(this)
            updateScheduleBanner()
            Toast.makeText(this, "زمان‌بندی لغو شد.", Toast.LENGTH_SHORT).show()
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
        val g = binding.tabGuide
        g.btnGuideRole.setOnClickListener {
            if (SmsDatabaseHelper.isDefaultSmsApp(this)) {
                launchRestoreDefaultSms()
            } else {
                launchRequestDefaultSms()
            }
        }
        g.btnGuideReadSms.setOnClickListener {
            readSmsPermissionLauncher.launch(Manifest.permission.READ_SMS)
        }
        g.btnGuideNotif.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                Toast.makeText(this, "اعلان‌ها روی این نسخه اندروید فعال هستند.", Toast.LENGTH_SHORT).show()
            }
        }
        g.btnTestNotification.setOnClickListener {
            if (!SmsNotificationHelper.hasNotificationPermission(this) &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
            ) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return@setOnClickListener
            }
            SmsNotificationHelper.showIncomingSmsNotification(
                context = this,
                senderDisplay = "دوست صمیمی",
                senderAddress = "09120001122",
                body = "تست موفق! اعلان واقعی پیامک دقیقاً همین‌طوری نمایش داده می‌شه.",
                timestamp = System.currentTimeMillis(),
                playSoundAndVibrate = true
            )
            Toast.makeText(this, getString(R.string.msg_notification_sent), Toast.LENGTH_SHORT).show()
        }
        g.btnGuideRestoreDefault.setOnClickListener { launchRestoreDefaultSms() }
    }

    private fun handleGenerateSms() {
        val c = binding.tabCreate
        val modeId = c.chipGroupSenderMode.checkedChipId
        val senderName = if (modeId == R.id.chipModeNumber) "" else c.editSenderName.text?.toString().orEmpty().trim()
        val senderNumber = if (modeId == R.id.chipModeName) "" else c.editSenderNumber.text?.toString().orEmpty().trim()
        val body = c.editMessageBody.text?.toString().orEmpty().trim()

        if (senderName.isBlank() && senderNumber.isBlank()) {
            val target = if (modeId == R.id.chipModeName) c.layoutSenderName else c.layoutSenderNumber
            target.error = getString(R.string.error_sender_required)
            return
        } else {
            c.layoutSenderName.error = null
            c.layoutSenderNumber.error = null
        }

        if (body.isBlank()) {
            c.layoutMessageBody.error = getString(R.string.error_body_required)
            return
        } else {
            c.layoutMessageBody.error = null
        }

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
                soundVibrate = soundVibrate
            )
            updateScheduleBanner()
            countdownHandler.removeCallbacks(countdownRunnable)
            countdownHandler.post(countdownRunnable)
            Toast.makeText(
                this,
                "پیامک برای $selectedDelaySeconds ثانیه دیگر زمان‌بندی شد. می‌توانید برنامه را ببندید!",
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
                    markUnread = markUnread
                )
            }

            val (localId, sysId) = when (result) {
                is SmsInsertResult.SystemSuccess -> {
                    Toast.makeText(
                        this@MainActivity,
                        getString(R.string.msg_inserted_system),
                        Toast.LENGTH_LONG
                    ).show()
                    result.localId to result.systemSmsId
                }
                is SmsInsertResult.LocalFallback -> {
                    Toast.makeText(
                        this@MainActivity,
                        getString(R.string.msg_inserted_local),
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
        val statusLabel = if (record.storedInSystem) {
            getString(R.string.badge_system)
        } else {
            getString(R.string.badge_local)
        }
        val subtitle = buildString {
            append("${record.effectiveAddress} • ${record.typeLabel}\n")
            append("${DateTimeUtils.formatTimestamp(record.timestamp)} • $statusLabel\n\n")
            append(record.body)
        }

        MaterialAlertDialogBuilder(this)
            .setTitle(record.displayTitle)
            .setMessage(subtitle)
            .setPositiveButton(getString(R.string.action_notify_again)) { _, _ ->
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
            .setNeutralButton(getString(R.string.action_reuse)) { _, _ ->
                val c = binding.tabCreate
                c.chipModeBoth.isChecked = true
                c.editSenderName.setText(record.senderName)
                c.editSenderNumber.setText(record.senderNumber)
                c.editMessageBody.setText(record.body)
                val toggleId = when (record.type) {
                    Telephony.Sms.MESSAGE_TYPE_SENT -> R.id.btnTypeSent
                    Telephony.Sms.MESSAGE_TYPE_DRAFT -> R.id.btnTypeDraft
                    Telephony.Sms.MESSAGE_TYPE_FAILED -> R.id.btnTypeFailed
                    else -> R.id.btnTypeInbox
                }
                c.toggleMessageType.check(toggleId)
                binding.bottomNav.selectedItemId = R.id.nav_create
                updateLivePreview()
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
                    sysDeleteOk = SmsDatabaseHelper.deleteSystemSms(
                        this@MainActivity,
                        record.systemSmsId
                    )
                }
                localDb.deleteById(record.id)
            }
            val msg = if (sysDeleteOk) {
                getString(R.string.msg_deleted_ok)
            } else {
                getString(R.string.msg_deleted_system_fail)
            }
            Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
            loadHistory()
        }
    }

    private fun loadHistory() {
        lifecycleScope.launch {
            val items = withContext(Dispatchers.IO) { localDb.getAll() }
            allHistoryItems = items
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
        val isEmpty = filtered.isEmpty()
        binding.tabHistory.layoutHistoryEmpty.visibility = if (isEmpty) View.VISIBLE else View.GONE
        binding.tabHistory.recyclerHistory.visibility = if (isEmpty) View.GONE else View.VISIBLE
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
        val c = binding.tabCreate
        val modeId = c.chipGroupSenderMode.checkedChipId
        val name = if (modeId == R.id.chipModeNumber) "" else c.editSenderName.text?.toString().orEmpty()
        val number = if (modeId == R.id.chipModeName) "" else c.editSenderNumber.text?.toString().orEmpty()
        val body = c.editMessageBody.text?.toString().orEmpty()
        PreviewRenderer.render(
            binding = c,
            senderName = name,
            senderNumber = number,
            body = body,
            timestamp = selectedDateTime.timeInMillis,
            type = selectedType
        )
    }

    private fun updateScheduleBanner() {
        val triggerAt = SmsScheduler.getScheduledTriggerTime(this)
        val remainingSec = ((triggerAt - System.currentTimeMillis()) / 1000L).toInt()
        if (triggerAt > 0L && remainingSec >= 0) {
            binding.tabCreate.cardScheduledBanner.visibility = View.VISIBLE
            binding.tabCreate.txtScheduledCountdown.text =
                "پیامک زمان‌بندی‌شده تا $remainingSec ثانیه دیگر ارسال می‌شود…"
        } else {
            binding.tabCreate.cardScheduledBanner.visibility = View.GONE
        }
    }

    private fun refreshRoleAndPermissionStatus() {
        val isDefault = SmsDatabaseHelper.isDefaultSmsApp(this)
        val hasRead = SmsDatabaseHelper.hasReadSmsPermission(this)
        val hasNotif = SmsNotificationHelper.hasNotificationPermission(this)

        // Header Pill
        if (isDefault) {
            binding.txtHeaderModePill.text = "حالت واقعی"
            binding.txtHeaderModePill.setTextColor(ContextCompat.getColor(this, R.color.status_success))
            binding.txtHeaderModePill.backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(this, R.color.status_success_bg)
            )
        } else {
            binding.txtHeaderModePill.text = "شبیه‌ساز"
            binding.txtHeaderModePill.setTextColor(ContextCompat.getColor(this, R.color.status_warning))
            binding.txtHeaderModePill.backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(this, R.color.status_warning_bg)
            )
        }

        // Composer Status Banner
        val c = binding.tabCreate
        if (isDefault) {
            c.cardRoleStatus.setCardBackgroundColor(ContextCompat.getColor(this, R.color.status_success_bg))
            c.cardRoleStatus.strokeColor = ContextCompat.getColor(this, R.color.status_success)
            c.imgRoleIcon.setImageResource(R.drawable.ic_verified)
            c.imgRoleIcon.imageTintList = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.status_success))
            c.txtRoleTitle.text = getString(R.string.status_default_active_title)
            c.txtRoleDesc.text = getString(R.string.status_default_active_desc)
            c.btnRoleAction.text = getString(R.string.btn_restore_default)
        } else {
            c.cardRoleStatus.setCardBackgroundColor(ContextCompat.getColor(this, R.color.status_warning_bg))
            c.cardRoleStatus.strokeColor = ContextCompat.getColor(this, R.color.status_warning)
            c.imgRoleIcon.setImageResource(R.drawable.ic_warning)
            c.imgRoleIcon.imageTintList = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.status_warning))
            c.txtRoleTitle.text = getString(R.string.status_default_inactive_title)
            c.txtRoleDesc.text = getString(R.string.status_default_inactive_desc)
            c.btnRoleAction.text = getString(R.string.btn_set_default)
        }

        // Guide checklist
        val g = binding.tabGuide
        val currentPkg = SmsDatabaseHelper.getCurrentDefaultSmsPackage(this)
        g.txtGuideRoleDesc.text = if (!currentPkg.isNullOrBlank()) {
            "پیش‌فرض فعلی: $currentPkg"
        } else {
            getString(R.string.guide_role_sms_desc)
        }
        g.btnGuideRole.text = if (isDefault) "فعال ✓" else getString(R.string.btn_set_default)
        g.btnGuideRole.isEnabled = true

        g.btnGuideReadSms.text = if (hasRead) "فعال ✓" else "اعطای دسترسی"
        g.btnGuideReadSms.isEnabled = !hasRead

        g.btnGuideNotif.text = if (hasNotif) "فعال ✓" else "فعال‌سازی"
        g.btnGuideNotif.isEnabled = !hasNotif
    }

    private fun launchRequestDefaultSms() {
        val intent = SmsDatabaseHelper.createRequestDefaultSmsIntent(this)
        if (intent != null) {
            try {
                defaultSmsRoleLauncher.launch(intent)
            } catch (_: Exception) {
                Toast.makeText(
                    this,
                    "تغییر برنامه پیش‌فرض پیامک روی این دستگاه در دسترس نیست؛ می‌توانید از حالت شبیه‌ساز و اعلان واقعی استفاده کنید.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun launchRestoreDefaultSms() {
        try {
            defaultSmsRoleLauncher.launch(SmsDatabaseHelper.createRestoreDefaultSmsIntent(this))
        } catch (_: Exception) {
            Toast.makeText(this, "لطفاً از تنظیمات اندروید برنامه پیامک قبلی را انتخاب کنید.", Toast.LENGTH_LONG).show()
        }
    }
}
