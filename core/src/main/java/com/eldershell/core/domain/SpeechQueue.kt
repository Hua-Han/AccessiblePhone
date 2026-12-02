package com.eldershell.core.domain

/**
 * 语音播报优先级（设计文档第 2.6 节）。
 * 来电 > 用药 > 拦截确认 > 防诈骗 > AI 回答 > 新消息 > 操作反馈。
 */
enum class SpeechPriority(val rank: Int) {
    INCOMING_CALL(0),
    MEDICATION(1),
    INTERCEPT_CONFIRM(2),
    ANTI_FRAUD(3),
    AI_ANSWER(4),
    NEW_MESSAGE(5),
    FEEDBACK(6),
}

/**
 * 一条待播报的语音。
 */
data class SpeechItem(
    val id: String,
    val text: String,
    val priority: SpeechPriority,
    /** 去重窗口内（毫秒）相同 [dedupeKey] 只播报一次。 */
    val dedupeKey: String? = null,
    /** 产生时间，由调用方传入，便于测试。 */
    val createdAtMs: Long,
    /**
     * 这条语音是谁发起的（页面类名之类）。
     *
     * 有归属的播报，在发起它的页面退出时会一起停掉——
     * 长辈离开「问 AI」或「看消息」后，不该还在背景里念上一条回答。
     * 系统级播报（吃药闹钟、来电、防诈）留空，不随页面退出被清掉。
     */
    val owner: String? = null,
)

/**
 * 语音播报队列（设计文档第 2.6 节）。
 *
 * 规则：
 * - 单一队列，一次只念一句，不并发；
 * - 按优先级排序，高优先级插到前面；
 * - 同优先级先进先出；
 * - 去重：相同 [dedupeKey] 在 [dedupeWindowMs] 内只保留一条；
 * - 队列满时丢弃最低优先级的队尾项（保留高优先级）。
 *
 * 纯逻辑，不真正发声；[consume] 返回下一条应播报的内容，由平台层执行 TTS。
 */
class SpeechQueue(
    private val maxSize: Int = 16,
    private val dedupeWindowMs: Long = 5 * 60 * 1000L,
) {
    private val items = mutableListOf<SpeechItem>()
    private val recent = mutableMapOf<String, Long>()

    /** 加入一条语音。 */
    fun enqueue(item: SpeechItem): Boolean {
        // 去重
        val key = item.dedupeKey
        if (key != null) {
            val last = recent[key]
            if (last != null && item.createdAtMs - last < dedupeWindowMs) {
                return false
            }
            recent[key] = item.createdAtMs
        }

        items.add(item)
        // 按优先级稳定排序
        items.sortBy { it.priority.rank }

        // 超出容量：丢弃队尾（最低优先级、最旧）
        while (items.size > maxSize) {
            items.removeAt(items.lastIndex)
        }
        return true
    }

    /** 取出下一条应播报的语音（不移除，直到 [ack] 确认播报完成）。 */
    fun peek(): SpeechItem? = items.firstOrNull()

    /** 确认队首已播报完成，移除它。 */
    fun ack(): SpeechItem? = if (items.isEmpty()) null else items.removeAt(0)

    /** 当前队列大小。 */
    fun size(): Int = items.size

    /** 是否为空。 */
    fun isEmpty(): Boolean = items.isEmpty()

    /** 清空队列（例如 TalkBack 接管时）。 */
    fun clear() {
        items.clear()
    }

    /**
     * 移除某个页面发起的待播报项（页面退出时用）。
     *
     * 只动带该 [owner] 的条目，系统级播报（owner 为空）和其他页面的不受影响。
     * @return 实际移除的条数。
     */
    fun removeByOwner(owner: String): Int {
        val before = items.size
        items.removeAll { it.owner == owner }
        return before - items.size
    }

    /** 按优先级列出当前队列（供测试与调试）。 */
    fun snapshot(): List<SpeechItem> = items.toList()
}
