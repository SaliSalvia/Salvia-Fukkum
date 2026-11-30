package com.salvia.fukkum

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.os.Bundle
import android.provider.Telephony
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.salvia.fukkum.databinding.ActivityMainBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.*

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var selectedDate: Calendar = Calendar.getInstance()
    private var selectedTime: Calendar = Calendar.getInstance()

    private val messageTypes = arrayOf("دریافتی", "ارسالی")
    private val inputModes = arrayOf("فقط شماره", "نام و شماره")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setSupportActionBar(binding.toolbar)
        setupSpinners()
        setupListeners()
        checkDefaultSmsApp()
    }

    private fun setupSpinners() {
        val messageTypeAdapter = ArrayAdapter(
            this,
            android.R.layout.simple_list_item_1,
            messageTypes
        )
        binding.spinnerMessageType.setAdapter(messageTypeAdapter)
        binding.spinnerMessageType.setText(messageTypes[0], false)

        val inputModeAdapter = ArrayAdapter(
            this,
            android.R.layout.simple_list_item_1,
            inputModes
        )
        binding.spinnerInputMode.setAdapter(inputModeAdapter)
        binding.spinnerInputMode.setText(inputModes[0], false)

        binding.spinnerInputMode.setOnItemClickListener { _, _, position, _ ->
            binding.layoutSenderName.visibility = 
                if (position == 1) View.VISIBLE else View.GONE
        }
    }

    private fun setupListeners() {
        binding.btnSelectDate.setOnClickListener {
            DatePickerDialog(
                this,
                { _, year, month, dayOfMonth ->
                    selectedDate.set(year, month, dayOfMonth)
                    binding.btnSelectDate.text = "$year/${month + 1}/$dayOfMonth"
                },
                selectedDate.get(Calendar.YEAR),
                selectedDate.get(Calendar.MONTH),
                selectedDate.get(Calendar.DAY_OF_MONTH)
            ).show()
        }

        binding.btnSelectTime.setOnClickListener {
            TimePickerDialog(
                this,
                { _, hourOfDay, minute ->
                    selectedTime.set(Calendar.HOUR_OF_DAY, hourOfDay)
                    selectedTime.set(Calendar.MINUTE, minute)
                    binding.btnSelectTime.text = String.format("%02d:%02d", hourOfDay, minute)
                },
                selectedTime.get(Calendar.HOUR_OF_DAY),
                selectedTime.get(Calendar.MINUTE),
                true
            ).show()
        }

        binding.btnGenerate.setOnClickListener {
            generateFakeSms()
        }
    }

    private fun checkDefaultSmsApp() {
        val defaultSmsApp = Telephony.Sms.getDefaultSmsPackage(this)
        if (defaultSmsApp != packageName) {
            MaterialAlertDialogBuilder(this)
                .setTitle("توجه")
                .setMessage("برای استفاده از این برنامه، باید آن را به عنوان برنامه پیش‌فرض پیامک تنظیم کنید.")
                .setPositiveButton("تنظیم") { _, _ ->
                    val intent = Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT)
                    intent.putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, packageName)
                    startActivity(intent)
                }
                .setNegativeButton("لغو", null)
                .show()
        }
    }

    private fun generateFakeSms() {
        val senderNumber = binding.editSenderNumber.text.toString().trim()
        val messageBody = binding.editMessageBody.text.toString().trim()

        if (senderNumber.isEmpty()) {
            binding.editSenderNumber.error = "لطفاً شماره را وارد کنید"
            return
        }

        if (messageBody.isEmpty()) {
            binding.editMessageBody.error = "لطفاً متن پیام را وارد کنید"
            return
        }

        val timestamp = Calendar.getInstance().apply {
            set(
                selectedDate.get(Calendar.YEAR),
                selectedDate.get(Calendar.MONTH),
                selectedDate.get(Calendar.DAY_OF_MONTH),
                selectedTime.get(Calendar.HOUR_OF_DAY),
                selectedTime.get(Calendar.MINUTE),
                0
            )
        }.timeInMillis

        val messageType = if (binding.spinnerMessageType.text.toString() == "دریافتی") {
            Telephony.Sms.MESSAGE_TYPE_INBOX
        } else {
            Telephony.Sms.MESSAGE_TYPE_SENT
        }

        val senderName = if (binding.spinnerInputMode.text.toString() == "نام و شماره") {
            binding.editSenderName.text.toString().trim()
        } else {
            null
        }

        lifecycleScope.launch {
            val success = withContext(Dispatchers.IO) {
                SmsDatabaseHelper.insertSms(
                    context = this@MainActivity,
                    address = senderNumber,
                    body = messageBody,
                    timestamp = timestamp,
                    type = messageType,
                    senderName = senderName
                )
            }

            if (success) {
                Toast.makeText(
                    this@MainActivity,
                    "پیامک با موفقیت ایجاد شد",
                    Toast.LENGTH_LONG
                ).show()
                clearFields()
            } else {
                Toast.makeText(
                    this@MainActivity,
                    "خطا در ایجاد پیامک",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun clearFields() {
        binding.editSenderNumber.text?.clear()
        binding.editSenderName.text?.clear()
        binding.editMessageBody.text?.clear()
        binding.btnSelectDate.text = "انتخاب تاریخ"
        binding.btnSelectTime.text = "انتخاب ساعت"
        selectedDate = Calendar.getInstance()
        selectedTime = Calendar.getInstance()
    }
}
