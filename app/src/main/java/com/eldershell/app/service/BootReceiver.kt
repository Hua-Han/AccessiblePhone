package com.eldershell.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.eldershell.app.ElderShellApp
import com.eldershell.app.medication.MedicationAlarmScheduler
import com.eldershell.app.ui.MainActivity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 开机后：① 拉起桌面（自启动）；② 把所有启用中的用药提醒重新安排。
 * 注意：部分国产 ROM 还会限制后台自启动，需用户在系统「自启动管理」里允许本应用。
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

        // 自启动：开机后拉起桌面（非默认桌面机型靠这个让老人一开机就看到本应用）
        runCatching {
            context.startActivity(
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }

        val pendingResult = goAsync()
        ElderShellApp.app.applicationScope.launch {
            try {
                ElderShellApp.app.medicationRepository.medications().first()
                    .filter { it.enabled }
                    .forEach { MedicationAlarmScheduler.schedule(context.applicationContext, it) }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
