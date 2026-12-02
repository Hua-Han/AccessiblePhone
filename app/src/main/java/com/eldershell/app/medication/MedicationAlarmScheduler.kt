package com.eldershell.app.medication

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.eldershell.app.service.MedicationAlarmReceiver
import com.eldershell.core.domain.Medication
import com.eldershell.core.domain.TimePreset
import java.util.Calendar

/**
 * 用药闹钟调度：把 core 的 Medication.times 落到 AlarmManager。
 * 精确闹钟不可用时（Android 12+ 被拒 / 14+ 默认拒）降级为 10 分钟窗口的非精确闹钟。
 */
object MedicationAlarmScheduler {

    /** 为一个药的所有时间点各安排一个闹钟。 */
    fun schedule(context: Context, med: Medication) {
        med.times.forEach { minuteOfDay ->
            setAlarm(context, med.id, minuteOfDay, med.name, med.dose, nextTriggerMillis(minuteOfDay))
        }
    }

    /**
     * 闹钟响过之后排下一天。
     *
     * AlarmManager 的一次性闹钟不会自己重复，不补这一下，
     * 提醒只会响一次，第二天就再也不响了。
     */
    fun scheduleNextDay(context: Context, medId: Long, name: String, dose: String, minuteOfDay: Int) {
        setAlarm(context, medId, minuteOfDay, name, dose, nextDayTriggerMillis(minuteOfDay))
    }

    /** 一次性「稍后 10 分钟」闹钟。 */
    fun scheduleOneOff(context: Context, medId: Long, name: String, dose: String, delayMs: Long) {
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = pendingIntent(context, medId, ONE_OFF_MINUTE, name, dose)
        am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + delayMs, pi)
    }

    /**
     * 取消一个药的全部闹钟。
     *
     * 按这个药真实的时间点逐个取消——以前只取消固定的早/中/晚/睡前，
     * 自定义时间（比如 10:30）的闹钟根本取消不掉，删了药还会响。
     */
    fun cancel(context: Context, med: Medication) {
        val am = context.getSystemService(AlarmManager::class.java)
        // 预设点也一并清一遍，兼容老版本存下来的闹钟
        val minutes = (med.times + TimePreset.entries.map { it.minuteOfDay } + ONE_OFF_MINUTE).distinct()
        minutes.forEach { minute ->
            am.cancel(pendingIntent(context, med.id, minute, med.name, med.dose))
        }
    }

    private fun setAlarm(
        context: Context,
        medId: Long,
        minuteOfDay: Int,
        name: String,
        dose: String,
        triggerAtMillis: Long,
    ) {
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = pendingIntent(context, medId, minuteOfDay, name, dose)
        if (canExact(context)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        } else {
            am.setWindow(AlarmManager.RTC_WAKEUP, triggerAtMillis, 10 * 60_000L, pi)
        }
    }

    private fun pendingIntent(context: Context, medId: Long, minuteOfDay: Int, name: String, dose: String): PendingIntent {
        val intent = Intent(context, MedicationAlarmReceiver::class.java).apply {
            putExtra(MedicationAlarmReceiver.EXTRA_MED_ID, medId)
            putExtra(MedicationAlarmReceiver.EXTRA_NAME, name)
            putExtra(MedicationAlarmReceiver.EXTRA_DOSE, dose)
            // 响过之后要靠它排下一天，所以必须带上
            putExtra(MedicationAlarmReceiver.EXTRA_MINUTE, minuteOfDay)
        }
        val requestCode = medId.toInt() * 2000 + (minuteOfDay + 1)
        return PendingIntent.getBroadcast(
            context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun nextTriggerMillis(minuteOfDay: Int): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, minuteOfDay / 60)
        cal.set(Calendar.MINUTE, minuteOfDay % 60)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        if (cal.timeInMillis <= System.currentTimeMillis()) cal.add(Calendar.DAY_OF_YEAR, 1)
        return cal.timeInMillis
    }

    /** 明天的这个时刻（刚响过的那次之后的下一次）。 */
    private fun nextDayTriggerMillis(minuteOfDay: Int): Long {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, 1)
        cal.set(Calendar.HOUR_OF_DAY, minuteOfDay / 60)
        cal.set(Calendar.MINUTE, minuteOfDay % 60)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    private fun canExact(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = context.getSystemService(AlarmManager::class.java)
        return am.canScheduleExactAlarms()
    }

    private const val ONE_OFF_MINUTE = -1
}
