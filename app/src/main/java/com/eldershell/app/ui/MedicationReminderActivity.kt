package com.eldershell.app.ui

import android.os.Bundle
import com.eldershell.app.ElderShellApp
import com.eldershell.app.databinding.ActivityMedicationReminderBinding
import com.eldershell.app.medication.MedicationAlarmScheduler
import com.eldershell.app.service.MedicationAlarmReceiver
import com.eldershell.core.domain.SpeechPriority

/**
 * 用药到点全屏提醒：大字药名 + 「我吃了 / 稍后 10 分钟」。
 */
class MedicationReminderActivity : BaseActivity() {

    private lateinit var binding: ActivityMedicationReminderBinding
    private var medId: Long = -1L
    private var medName: String = "该吃药了"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMedicationReminderBinding.inflate(layoutInflater)
        setContentView(binding.root)

        medId = intent.getLongExtra(MedicationAlarmReceiver.EXTRA_MED_ID, -1L)
        medName = intent.getStringExtra(MedicationAlarmReceiver.EXTRA_NAME) ?: "该吃药了"
        binding.reminderName.text = medName

        binding.reminderTaken.setOnClickListener { onTaken() }
        binding.reminderSnooze.setOnClickListener { onSnooze() }
    }

    private fun onTaken() {
        ElderShellApp.app.speechManager.enqueue("好的，记下了", SpeechPriority.FEEDBACK)
        finish()
    }

    private fun onSnooze() {
        MedicationAlarmScheduler.scheduleOneOff(applicationContext, medId, medName, "", 10 * 60_000L)
        finish()
    }
}
