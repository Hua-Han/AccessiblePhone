package com.eldershell.core.domain

/**
 * 云端大模型辅助（设计文档 F3 / M4，V1 接入点）。
 *
 * 核心思路：把「意图理解 + 闲聊问答」交给云端大模型，
 * 但领域层只依赖抽象接口 [CloudAssistantClient]，不依赖任何网络库，
 * 具体 HTTP 实现在 app 层，保证 core 纯 JVM、可单元测试。
 *
 * 云端不可用（无 Key / 断网 / 超时 / 失败）时，调用方降级到
 * [AssistantIntentParser.parseLocalFallback] 本地关键词兜底。
 */

/**
 * 云端返回的一条意图解析结果。
 *
 * 与 [AssistantAction] 的关系：这是「模型原始输出」的结构化表示，
 * 由调用方再映射回 [AssistantAction]（或直接作为问答文本展示）。
 */
data class CloudIntentResult(
    /** 意图类别（answer / local_action / outgoing_action），与 IntentType 对应。 */
    val intentType: String?,
    /** 动作名，如「打电话」「设吃药提醒」「找软件」。 */
    val action: String?,
    /** 目标人。 */
    val target: String?,
    /** 时间表述。 */
    val timeText: String?,
    /** 药名。 */
    val medication: String?,
    /** 查找的软件/功能名。 */
    val searchTarget: String?,
    /** 纯问答时的答案文本。 */
    val answerText: String?,
) {
    /** 映射回领域动作 [AssistantAction]。 */
    fun toAction(): AssistantAction? {
        val type = when (intentType?.trim()?.lowercase()) {
            "answer", "问答" -> IntentType.ANSWER
            "local_action", "local", "本机动作" -> IntentType.LOCAL_ACTION
            "outgoing_action", "outgoing", "对外动作" -> IntentType.OUTGOING_ACTION
            else -> return null
        }
        return AssistantAction(
            type = type,
            action = action?.trim().orEmpty(),
            target = target?.trim()?.takeIf { it.isNotEmpty() },
            timeText = timeText?.trim()?.takeIf { it.isNotEmpty() },
            medication = medication?.trim()?.takeIf { it.isNotEmpty() },
            searchTarget = searchTarget?.trim()?.takeIf { it.isNotEmpty() },
            answerText = answerText?.trim()?.takeIf { it.isNotEmpty() },
        )
    }
}

/**
 * 云端大模型客户端抽象。
 *
 * 实现方（app 层）负责：构造请求、鉴权、发 HTTP、解析 JSON。
 * 本接口把「一句话」交给模型，返回结构化意图结果。
 *
 * @throws CloudAssistantException 当请求失败（网络/鉴权/超限）时抛出，
 *         调用方捕获后降级到本地兜底。
 */
interface CloudAssistantClient {
    /**
     * 让云端模型理解一句话，返回结构化意图结果。
     *
     * @param history 前几轮对话（老的在前），用于消解「它 / 这个 / 那还要吗」这类指代。
     *                为空表示这是新话题的第一次提问。
     * @param text 长辈说出的整句（已转写）。
     * @param context 本机事实上下文（如已设的吃药提醒）。为空表示没有额外信息。
     *                这是真实数据，不是让模型发挥的素材，见 [DeepSeekPromptBuilder.medicationContext]。
     * @return 结构化意图；模型判定为「纯闲聊」时 answerText 有值。
     */
    fun understand(
        history: List<ChatTurn>,
        text: String,
        context: String?,
    ): CloudIntentResult

    /** 不带本机上下文的调用。 */
    fun understand(history: List<ChatTurn>, text: String): CloudIntentResult =
        understand(history, text, null)

    /**
     * 单轮调用（无上文）。
     *
     * 默认实现把 history 传空，保证老的调用点与既有测试不用改；
     * 需要上下文的场景请用上面那个重载。
     */
    fun understand(text: String): CloudIntentResult = understand(emptyList(), text, null)
}

/** 云端调用失败（网络/鉴权/超限等），调用方应降级到本地兜底。 */
class CloudAssistantException(message: String, cause: Throwable? = null) : Exception(message, cause)
