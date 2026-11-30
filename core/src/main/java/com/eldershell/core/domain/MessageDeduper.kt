package com.eldershell.core.domain

/**
 * 消息去重器（设计文档 F5 / M5）。
 *
 * 通知到达时，5 分钟内同一条（同发送人 + 同内容）只处理一次，
 * 避免同一个通知被无障碍服务与通知监听双重上报导致重复播报。
 */
class MessageDeduper(
    private val dedupeWindowMs: Long = 5 * 60_000L,
) {
    /** 键：sender + "|" + content，值：最近一次处理时间。 */
    private val seen = mutableMapOf<String, Long>()

    /**
     * 判断是否应处理（首次或已超过去重窗口）。
     * @return true 表示应处理（并记录本次时间），false 表示重复跳过。
     */
    fun shouldProcess(sender: String, content: String, nowMs: Long): Boolean {
        val key = "$sender|$content"
        val last = seen[key]
        if (last != null && nowMs - last < dedupeWindowMs) {
            return false
        }
        seen[key] = nowMs
        return true
    }

    /** 清空（例如手动刷新时）。 */
    fun clear() {
        seen.clear()
    }
}
