package com.eldershell.core.domain

/**
 * AI 助手意图解析结果（设计文档 F3 / M4）。
 *
 * 云端大模型会把老人的整句口语拆成「意图 + 参数」，
 * 本类及其解析器负责把它落到本机能执行的三种动作之一。
 */

/** 意图类别（F3 三类处理）。 */
enum class IntentType {
    /** 纯问答：一步一步念，每步一个「下一步」。 */
    ANSWER,

    /** 本机动作：设提醒、找软件等，先复述确认再执行。 */
    LOCAL_ACTION,

    /** 对外动作：打电话、发视频，跳到确认屏让长辈按最后一下。 */
    OUTGOING_ACTION,
}

/** 解析出来的一个动作。 */
data class AssistantAction(
    val type: IntentType,
    /** 动作名，如「打电话」「发视频」「设吃药提醒」「找软件」。 */
    val action: String,
    /** 目标人（可为空）。 */
    val target: String? = null,
    /** 时间（可为空，如「下午三点」的原始表述或已解析时间）。 */
    val timeText: String? = null,
    /** 药名（设吃药提醒时用）。 */
    val medication: String? = null,
    /** 要查找的软件/功能名。 */
    val searchTarget: String? = null,
    /** 纯问答时的答案文本。 */
    val answerText: String? = null,
)

/**
 * AI 意图解析器。
 *
 * 职责：把云端模型返回的结构化结果（JSON）解析成 [AssistantAction]，
 * 并提供本地兜底规则（模型超时/断网时，用关键词识别常用意图）。
 *
 * 解析失败或超范围请求会被标为特殊结果，由调用方决定如何降级提示。
 */
class AssistantIntentParser(
    /** 本地兜底的关键词映射（模型不可用时使用）。 */
    private val localRules: Map<String, IntentType> = defaultLocalRules(),
) {

    /**
     * 解析云端返回的结构化结果。
     *
     * @param intentType 模型给出的意图类别（小写或枚举名均可）
     * @param fields 模型给出的参数字段
     * @return 解析结果；超范围请求返回 null，由调用方提示「这个我不能替您做」。
     */
    fun parse(intentType: String, fields: Map<String, String>): AssistantAction? {
        val type = when (intentType.trim().lowercase()) {
            "answer", "问答" -> IntentType.ANSWER
            "local_action", "local", "本机动作", "设提醒", "找软件" -> IntentType.LOCAL_ACTION
            "outgoing_action", "outgoing", "对外动作", "打电话", "发视频" -> IntentType.OUTGOING_ACTION
            else -> return null
        }

        val action = fields["action"]?.trim().orEmpty()
        // 超范围动作（代发消息、代装软件等）明确拒绝
        if (action in OUT_OF_SCOPE_ACTIONS) return null

        return AssistantAction(
            type = type,
            action = action,
            target = fields["target"]?.trim()?.takeIf { it.isNotEmpty() },
            timeText = fields["time"]?.trim()?.takeIf { it.isNotEmpty() },
            medication = fields["medication"]?.trim()?.takeIf { it.isNotEmpty() },
            searchTarget = fields["search"]?.trim()?.takeIf { it.isNotEmpty() },
            answerText = fields["answer"]?.trim()?.takeIf { it.isNotEmpty() },
        )
    }

    /**
     * 本地兜底解析（模型不可用/超时）。基于关键词的保守识别：
     * 只识别最常用的意图，识别不了就返回 null（走「没听清」提示），
     * 绝不硬猜成某个动作导致误操作。
     */
    fun parseLocalFallback(rawText: String): AssistantAction? {
        val t = rawText.trim()
        if (t.isEmpty()) return null

        val lower = t.lowercase()
        // 对外动作：打电话 / 发视频（「打个电话」「打一下电话」等口语变体也要命中）
        if (lower.contains("电话") || lower.contains("拨号") || lower.contains("打给")) {
            return AssistantAction(
                type = IntentType.OUTGOING_ACTION,
                action = "打电话",
                target = extractTarget(t),
            )
        }
        if (lower.contains("视频")) {
            return AssistantAction(
                type = IntentType.OUTGOING_ACTION,
                action = "发视频",
                target = extractTarget(t),
            )
        }
        // 本机动作：吃药提醒
        if (lower.contains("吃药") || lower.contains("提醒") || lower.contains("药")) {
            return AssistantAction(
                type = IntentType.LOCAL_ACTION,
                action = "设吃药提醒",
                timeText = extractTime(t),
                medication = extractMedication(t),
            )
        }
        // 本机动作：看消息
        if (lower.contains("消息") || lower.contains("短信")) {
            return AssistantAction(type = IntentType.LOCAL_ACTION, action = "看消息")
        }
        // 本机动作：设置
        if (lower.contains("设置") || lower.contains("字号") || lower.contains("字体")) {
            return AssistantAction(type = IntentType.LOCAL_ACTION, action = "设置")
        }
        // 本机动作：找软件
        if (lower.contains("找") || lower.contains("打开") || lower.contains("在哪")) {
            return AssistantAction(
                type = IntentType.LOCAL_ACTION,
                action = "找软件",
                searchTarget = extractTarget(t),
            )
        }
        return null
    }

    /** 从整句中提取目标人（粗略：出现在动作词之后、常见标点之前）。 */
    private fun extractTarget(text: String): String? {
        val name = Regex("(打给|给|找)([\\u4e00-\\u9fa5]{2,4})").find(text)?.groupValues?.get(2)
        return name?.takeIf { it !in STOP_WORDS }
    }

    /** 提取时间表述（上午/中午/下午/晚上/睡前/几点）。 */
    private fun extractTime(text: String): String? {
        val m = Regex("(早上|上午|中午|下午|晚上|睡前|[一二三四五六七八九十两\\d]+点)").find(text)
        return m?.value
    }

    /** 提取药名（优先「吃X药」；否则取「药」前 2-4 个汉字，去掉「吃/喝/提醒」等动词前缀）。 */
    private fun extractMedication(text: String): String? {
        // 优先匹配「吃/喝」后紧跟的药名
        Regex("(?:吃|喝)([\\u4e00-\\u9fa5]{2,4})药").find(text)?.let {
            return it.groupValues[1] + "药"
        }
        // 兜底：取「药」前 2-4 个汉字
        val m = Regex("([\\u4e00-\\u9fa5]{2,4})药").find(text)
        return m?.groupValues?.get(1)?.trimEnd('吃', '喝', '提', '醒', '我')?.let { it + "药" }
    }

    companion object {
        /** 明确超范围、AI 不应代做的动作。 */
        val OUT_OF_SCOPE_ACTIONS = setOf("代发消息", "发消息", "代装软件", "安装软件", "转账", "付款")

        /** 提取目标人时要排除的停用词。 */
        private val STOP_WORDS = setOf("你", "我", "他", "她", "我们", "软件", "功能")

        private fun defaultLocalRules(): Map<String, IntentType> = mapOf(
            "打电话" to IntentType.OUTGOING_ACTION,
            "发视频" to IntentType.OUTGOING_ACTION,
            "吃药" to IntentType.LOCAL_ACTION,
            "提醒" to IntentType.LOCAL_ACTION,
        )
    }
}
