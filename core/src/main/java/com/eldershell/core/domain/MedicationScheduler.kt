package com.eldershell.core.domain

/**
 * 用药时间点快捷选项（设计文档 P08 大字表单）。
 * 「早上/中午/晚上/睡前」映射为分钟数。
 */
enum class TimePreset(val label: String, val minuteOfDay: Int) {
    MORNING("早上", 8 * 60),
    NOON("中午", 12 * 60),
    EVENING("晚上", 18 * 60),
    BEDTIME("睡前", 21 * 60),
}

/**
 * 用药提醒调度（设计文档 F6 / G4）。
 *
 * 纯逻辑，负责：
 * - 判断某个时间点是否已到（需要提醒）；
 * - 「稍后 10 分钟」重排；
 * - 连续未确认的计数与「停止打扰」判定。
 */
class MedicationScheduler(
    private val snoozeMinutes: Int = 10,
    private val maxMissedBeforeStop: Int = 3,
) {
    /**
     * 在 [nowMinuteOfDay] 时刻，找出 [med] 中「已到且未吃」的时间点。
     * 返回应触发提醒的时间点（分钟），按升序取最早一个；没有则返回 null。
     *
     * @param takenMinutes 已经记录「已吃」的时间点集合
     */
    fun nextDue(med: Medication, nowMinuteOfDay: Int, takenMinutes: Set<Int>): Int? {
        if (!med.enabled) return null
        return med.sortedTimes
            .filter { it <= nowMinuteOfDay && it !in takenMinutes }
            .minOrNull()
    }

    /** 「稍后 10 分钟」：返回重排后的提醒时间（分钟）。 */
    fun snooze(nowMinuteOfDay: Int): Int {
        val target = nowMinuteOfDay + snoozeMinutes
        // 跨天时回到当天 0 点后继续（简化：对 1440 取模）
        return target % 1440
    }

    /**
     * 记录一次「未确认」，返回是否应停止打扰。
     * 连续 [maxMissedBeforeStop] 次未确认后返回 true。
     */
    fun shouldStopReminding(missedCount: Int): Boolean = missedCount >= maxMissedBeforeStop
}
