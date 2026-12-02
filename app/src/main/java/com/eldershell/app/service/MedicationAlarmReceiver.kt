package com.eldershell.app.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.eldershell.app.ElderShellApp
import com.eldershell.app.R
import com.eldershell.app.medication.MedicationAlarmScheduler
import com.eldershell.app.ui.MedicationReminderActivity
import com.eldershell.core.domain.SpeechPriority

/**
 * 用药闹钟触发：TTS 播报 + 全屏提醒 + 通知兜底。
 * 前台/旧系统可直接弹出全屏页；后台/锁屏走通知（点通知进全屏页）。
 */
class MedicationAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val name = intent.getStringExtra(EXTRA_NAME) ?: "该吃药了"
        val medId = intent.getLongExtra(EXTRA_MED_ID, -1L)
        val minuteOfDay = intent.getIntExtra(EXTRA_MINUTE, -1)

        ElderShellApp.app.speechManager.enqueue("该吃${name}了", SpeechPriority.MEDICATION, "med_$medId")

        // 一次性闹钟不会自己重复，这里排好明天的同一时刻
        if (medId > 0 && minuteOfDay in 0..1439) {
            MedicationAlarmScheduler.scheduleNextDay(
                context,
                medId,
                name,
                intent.getStringExtra(EXTRA_DOSE).orEmpty(),
                minuteOfDay,
            )
        }

        val remind = Intent(context, MedicationReminderActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(EXTRA_NAME, name)
            putExtra(EXTRA_MED_ID, medId)
        }
        try {
            context.startActivity(remind)
        } catch (_: Exception) {
            // 后台启动受限时由通知兜底
        }

        postNotification(context, name, medId)
    }

    private fun postNotification(context: Context, name: String, medId: Long) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "吃药提醒", NotificationManager.IMPORTANCE_HIGH)
            )
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            medId.toInt() * 2000,
            Intent(context, MedicationReminderActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra(EXTRA_NAME, name)
                putExtra(EXTRA_MED_ID, medId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("吃药提醒")
            .setContentText("该吃「$name」了")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()
        nm.notify(medId.toInt(), notification)
    }

    companion object {
        const val EXTRA_MED_ID = "med_id"
        const val EXTRA_NAME = "med_name"
        const val EXTRA_DOSE = "med_dose"
        /** 触发这次闹钟对应的「自午夜起的分钟数」，用于排下一次。 */
        const val EXTRA_MINUTE = "med_minute"
        private const val CHANNEL_ID = "medication"
    }
}
