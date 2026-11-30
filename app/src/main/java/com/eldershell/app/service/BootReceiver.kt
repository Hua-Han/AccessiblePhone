package com.eldershell.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.eldershell.app.ElderShellApp
import com.eldershell.app.medication.MedicationAlarmScheduler
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 开机后把所有启用中的用药提醒重新安排（闹钟在重启后会被系统清空）。
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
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
