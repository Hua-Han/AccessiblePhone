package com.eldershell.app.ui

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.eldershell.app.databinding.ActivityMedicationBinding
import com.eldershell.core.domain.MedicationScheduler
import com.eldershell.core.domain.TimePreset

/**
 * 用药提醒（设计文档 P08 / F6）。
 *
 * 大字表单录入药名和时间；到点全屏大字 + 语音 +「我吃了 / 稍后再说」。
 * V1 先做录入界面 + 调度逻辑接入，到点弹窗用系统通知/全屏 Activity。
 */
class MedicationActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMedicationBinding
    private val scheduler = MedicationScheduler()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMedicationBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // 时间快捷选项
        binding.timeMorning.text = TimePreset.MORNING.label
        binding.timeNoon.text = TimePreset.NOON.label
        binding.timeEvening.text = TimePreset.EVENING.label
        binding.timeBedtime.text = TimePreset.BEDTIME.label

        binding.medBack.setOnClickListener { finish() }
    }
}
