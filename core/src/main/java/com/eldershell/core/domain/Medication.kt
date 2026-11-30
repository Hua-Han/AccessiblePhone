package com.eldershell.core.domain

/**
 * 用药提醒（设计文档第 8 章 Medication 表）。
 *
 * [times] 为一天内的多个时间点，用「自午夜起的分钟数」表示（0..1439），
 * 便于排序与调度，避免直接存字符串时间带来的比较问题。
 */
data class Medication(
    val id: Long,
    val name: String,
    val dose: String,
    val times: List<Int>,
    val note: String?,
    val enabled: Boolean,
) {
    init {
        require(name.isNotBlank()) { "药名不能为空" }
        require(dose.isNotBlank()) { "剂量不能为空" }
        require(times.isNotEmpty()) { "至少需要一个服药时间" }
        require(times.all { it in 0..1439 }) { "服药时间必须为 0..1439 分钟" }
    }

    /** 返回按时间升序排列的时间点（副本，不改变原集合顺序假设）。 */
    val sortedTimes: List<Int>
        get() = times.sorted()

    /** 把分钟数格式化为 HH:mm 显示文本。 */
    fun timeLabel(minuteOfDay: Int): String {
        require(minuteOfDay in 0..1439)
        val h = minuteOfDay / 60
        val m = minuteOfDay % 60
        return "%02d:%02d".format(h, m)
    }
}
