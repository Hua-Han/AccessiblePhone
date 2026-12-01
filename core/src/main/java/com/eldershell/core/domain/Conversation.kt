package com.eldershell.core.domain

/**
 * 会话上下文（设计补充：AI 助手要能「接着上面的话往下聊」）。
 *
 * 长辈的说话习惯是接着上一句问：
 * 「我血压高」「那要吃什么药」「一天吃几次」——
 * 后两句都不带主语，只靠上文才能听懂。所以每次提问必须把前几轮一起发给模型。
 *
 * 本类只管「留哪些轮次」，不碰网络、不碰 UI，纯内存可变对象，可直接单测。
 *
 * 两道截断，防止聊久了把请求撑爆：
 * 1. 最多留 [maxTurns] 轮（默认 8 轮）；
 * 2. 总字数超过 [maxChars] 时从最老的开始丢（至少保留 1 轮，保证还有上下文）。
 */
class Conversation(
    private val maxTurns: Int = DEFAULT_MAX_TURNS,
    private val maxChars: Int = DEFAULT_MAX_CHARS,
) {

    private val turns = ArrayDeque<ChatTurn>()

    /** 当前保留的轮数。 */
    val size: Int get() = turns.size

    fun isEmpty(): Boolean = turns.isEmpty()

    fun isNotEmpty(): Boolean = turns.isNotEmpty()

    /** 要发给模型的上文，按时间正序（老的在前）。 */
    fun history(): List<ChatTurn> = turns.toList()

    /**
     * 追加一轮问答。
     *
     * 空内容直接忽略——长辈只按了「问一问」没输入时不占位，
     * 免得占掉本来就不多的上下文额度。
     */
    fun append(userText: String, assistantText: String) {
        val u = userText.trim()
        val a = assistantText.trim()
        if (u.isEmpty() || a.isEmpty()) return
        turns.addLast(ChatTurn(u, a))
        trim()
    }

    /** 换话题：全部清掉，下次提问就当第一次说话。 */
    fun clear() = turns.clear()

    private fun trim() {
        while (turns.size > maxTurns) {
            turns.removeFirst()
        }
        while (turns.size > 1 && charCount() > maxChars) {
            turns.removeFirst()
        }
    }

    private fun charCount(): Int =
        turns.sumOf { it.userText.length + it.assistantText.length }

    companion object {
        const val DEFAULT_MAX_TURNS = 8
        const val DEFAULT_MAX_CHARS = 4000
    }
}

/** 一轮完整问答：[userText] 是长辈原话，[assistantText] 是当时给小安的回答。 */
data class ChatTurn(
    val userText: String,
    val assistantText: String,
)
