package com.eldershell.app.ui

import android.app.TimePickerDialog
import android.os.Bundle
import android.text.format.DateFormat
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.eldershell.app.ElderShellApp
import com.eldershell.app.R
import com.eldershell.app.databinding.ActivityMedicationBinding
import com.eldershell.app.medication.MedicationAlarmScheduler
import com.eldershell.core.domain.DeepSeekPromptBuilder
import com.eldershell.core.domain.Medication
import com.eldershell.core.domain.TimePreset
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * 吃药提醒：上半部分列出现有的提醒（可删除），下半部分添加新的一条。
 *
 * 时间不再只有早/中/晚/睡前四个预设，可以点「选其他时间」用系统时间选择器
 * 选任意时刻（比如 10:30），预设和自定义可以混着选，一条提醒支持多个时间点。
 */
class MedicationActivity : BaseActivity() {

    private lateinit var binding: ActivityMedicationBinding
    private val repo get() = ElderShellApp.app.medicationRepository

    /** 当前表单里已选的时间点（自午夜起的分钟数），自动去重并升序。 */
    private val selectedTimes = sortedSetOf<Int>()

    private val presetButtons: List<Pair<Button, TimePreset>> by lazy {
        listOf(
            binding.timeMorning to TimePreset.MORNING,
            binding.timeNoon to TimePreset.NOON,
            binding.timeEvening to TimePreset.EVENING,
            binding.timeBedtime to TimePreset.BEDTIME,
        )
    }

    private var currentMeds: List<Medication> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMedicationBinding.inflate(layoutInflater)
        setContentView(binding.root)

        presetButtons.forEach { (btn, preset) ->
            btn.text = preset.label
            btn.setOnClickListener { togglePreset(preset.minuteOfDay) }
        }
        binding.medPickTime.setOnClickListener { pickCustomTime() }
        binding.medClearTimes.setOnClickListener {
            selectedTimes.clear()
            renderTimes()
        }
        binding.medSave.setOnClickListener { save() }
        binding.medBack.setOnClickListener { finish() }

        renderTimes()
        observeMeds()
    }

    // ------------------------------------------------------------------ 现有限醒列表

    private fun observeMeds() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                repo.medications().collect { list ->
                    currentMeds = list
                    renderList(list)
                }
            }
        }
    }

    private fun renderList(list: List<Medication>) {
        binding.medEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
        binding.medList.removeAllViews()

        list.forEach { med ->
            val row = LayoutInflater.from(this).inflate(R.layout.item_medication_row, binding.medList, false)
            row.findViewById<TextView>(R.id.med_row_text).text = describe(med)
            row.contentDescription = "${describe(med)}，点删除可以删掉"
            row.findViewById<Button>(R.id.med_row_delete).setOnClickListener {
                confirmDelete(med)
            }
            binding.medList.addView(row)
        }
    }

    /** 一条提醒的说明文字：药名 + 剂量 + 所有时间点。 */
    private fun describe(med: Medication): String {
        val times = med.sortedTimes.joinToString("、") { DeepSeekPromptBuilder.spokenMinuteOfDay(it) }
        val dose = med.dose.takeIf { it.isNotBlank() }?.let { "，一次$it" }.orEmpty()
        return "${med.name}$dose\n$times"
    }

    private fun confirmDelete(med: Medication) {
        val dialog = AlertDialog.Builder(this)
            .setTitle("删掉这条提醒？")
            .setMessage("「${med.name}」以后不再提醒了。")
            .setPositiveButton("删掉") { _, _ -> deleteMedication(med) }
            .setNegativeButton("留着", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.textSize = 22f
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE)?.textSize = 22f
            dialog.findViewById<TextView>(android.R.id.message)?.textSize = 20f
        }
        dialog.show()
    }

    private fun deleteMedication(med: Medication) {
        ElderShellApp.app.applicationScope.launch {
            repo.remove(med.id)
            // 按药的真实时间点取消，自定义时间也要一起撤掉
            MedicationAlarmScheduler.cancel(applicationContext, med)
        }
        Toast.makeText(this, "已删掉「${med.name}」", Toast.LENGTH_SHORT).show()
    }

    // ------------------------------------------------------------------ 时间选择

    private fun togglePreset(minuteOfDay: Int) {
        if (!selectedTimes.add(minuteOfDay)) {
            selectedTimes.remove(minuteOfDay)
        }
        renderTimes()
    }

    /** 任意时间：用系统时间选择器，10:30 这种也能选。 */
    private fun pickCustomTime() {
        val now = Calendar.getInstance()
        val dialog = TimePickerDialog(
            this,
            { _, hour, minute ->
                selectedTimes.add(hour * 60 + minute)
                renderTimes()
            },
            now.get(Calendar.HOUR_OF_DAY),
            now.get(Calendar.MINUTE),
            DateFormat.is24HourFormat(this),
        )
        dialog.setTitle("选吃药时间")
        dialog.show()
    }

    /** 把选中状态同步到预设按钮、汇总文字和「清空」按钮。 */
    private fun renderTimes() {
        presetButtons.forEach { (btn, preset) ->
            btn.isSelected = selectedTimes.contains(preset.minuteOfDay)
        }

        if (selectedTimes.isEmpty()) {
            binding.medTimesSummary.text = "还没选吃药时间"
            binding.medClearTimes.visibility = View.GONE
        } else {
            val text = selectedTimes.joinToString("、") {
                DeepSeekPromptBuilder.spokenMinuteOfDay(it)
            }
            binding.medTimesSummary.text = "已选：$text"
            binding.medClearTimes.visibility = View.VISIBLE
        }
    }

    // ------------------------------------------------------------------ 保存

    private fun save() {
        val name = binding.medName.text?.toString()?.trim().orEmpty()
        if (name.isEmpty()) {
            Toast.makeText(this, "请先填写药名", Toast.LENGTH_LONG).show()
            return
        }
        if (selectedTimes.isEmpty()) {
            Toast.makeText(this, "请至少选一个吃药时间", Toast.LENGTH_LONG).show()
            return
        }

        // 同名同时间的重复提醒没有意义，直接挡掉，免得闹钟叠在一起响
        val duplicated = currentMeds.any {
            it.name == name && it.times.toSet() == selectedTimes.toSet()
        }
        if (duplicated) {
            Toast.makeText(this, "这条提醒已经设过了", Toast.LENGTH_LONG).show()
            return
        }

        val dose = binding.medDose.text?.toString()?.trim().orEmpty().ifEmpty { "按医嘱" }
        val med = Medication(
            id = 0L,
            name = name,
            dose = dose,
            times = selectedTimes.toList(),
            note = null,
            enabled = true,
        )

        ElderShellApp.app.applicationScope.launch {
            val saved = repo.add(med)
            MedicationAlarmScheduler.schedule(applicationContext, saved)
        }

        Toast.makeText(this, "已保存吃药提醒", Toast.LENGTH_LONG).show()
        binding.medName.text?.clear()
        binding.medDose.text?.clear()
        selectedTimes.clear()
        renderTimes()
    }
}
