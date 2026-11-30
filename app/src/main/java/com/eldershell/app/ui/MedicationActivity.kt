package com.eldershell.app.ui

import android.os.Bundle
import android.widget.Button
import android.widget.Toast
import com.eldershell.app.ElderShellApp
import com.eldershell.app.databinding.ActivityMedicationBinding
import com.eldershell.app.medication.MedicationAlarmScheduler
import com.eldershell.core.domain.Medication
import com.eldershell.core.domain.TimePreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 用药提醒录入页：药名 + 剂量 + 多选时间，保存到 DataStore。
 * 到点闹钟/全屏提醒在后续里程碑接入 AlarmManager。
 */
class MedicationActivity : BaseActivity() {

    private lateinit var binding: ActivityMedicationBinding
    private val repo get() = ElderShellApp.app.medicationRepository

    private val timeButtons: List<Pair<Button, TimePreset>> by lazy {
        listOf(
            binding.timeMorning to TimePreset.MORNING,
            binding.timeNoon to TimePreset.NOON,
            binding.timeEvening to TimePreset.EVENING,
            binding.timeBedtime to TimePreset.BEDTIME,
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMedicationBinding.inflate(layoutInflater)
        setContentView(binding.root)

        timeButtons.forEach { (btn, preset) ->
            btn.text = preset.label
            btn.setOnClickListener { btn.isSelected = !btn.isSelected }
        }
        binding.medSave.setOnClickListener { save() }
        binding.medBack.setOnClickListener { finish() }
    }

    private fun save() {
        val name = binding.medName.text?.toString()?.trim().orEmpty()
        if (name.isEmpty()) {
            Toast.makeText(this, "请先填写药名", Toast.LENGTH_LONG).show()
            return
        }
        val times = timeButtons.filter { it.first.isSelected }.map { it.second.minuteOfDay }
        if (times.isEmpty()) {
            Toast.makeText(this, "请至少选一个吃药时间", Toast.LENGTH_LONG).show()
            return
        }
        val dose = binding.medDose.text?.toString()?.trim().orEmpty().ifEmpty { "按医嘱" }

        val med = Medication(id = 0L, name = name, dose = dose, times = times, note = null, enabled = true)

        ElderShellApp.app.applicationScope.launch {
            val saved = repo.add(med)
            MedicationAlarmScheduler.schedule(applicationContext, saved)
            withContext(Dispatchers.Main) {
                Toast.makeText(this@MedicationActivity, "已保存吃药提醒", Toast.LENGTH_LONG).show()
                finish()
            }
        }
    }
}
