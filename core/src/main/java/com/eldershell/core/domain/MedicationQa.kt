package com.eldershell.core.domain

/**
 * 「我什么时候吃药」这类问题的本地回答。
 *
 * 数据全在本机，不该为了回答这个去求云端——没网、没配 API Key 时也要能答上来。
 * 这里只管「问」，不管「设」：长辈说「帮我设吃药提醒」要留给动作链路去打开设置页，
 * 否则会被这里抢答成一段清单，反而设不了。
 *
 * 纯函数，便于单测。
 */
object MedicationQa {

    /**
     * @return 应答文本；不是「查询吃药安排」的问题时返回 null，交给下游处理。
     */
    fun answer(question: String, meds: List<Medication>): String? {
        val compact = question.replace("\\s+".toRegex(), "")
        if (compact.isEmpty()) return null

        // 是不是在问药 / 吃药提醒
        val aboutMed = compact.contains("药") ||
            (compact.contains("提醒") && (compact.contains("吃") || compact.contains("设了")))
        if (!aboutMed) return null

        // 得是个问句，否则「吃药」这种词出现在别的话里也会被拦下
        val isAsking = ASK_WORDS.any { compact.contains(it) }
        if (!isAsking) return null

        // 「帮我设…」「添加一个…」是动作请求，交给动作链路
        val isActionRequest = ACTION_PREFIXES.any { compact.startsWith(it) } ||
            ACTION_WORDS.any { compact.contains(it) }
        if (isActionRequest) return null

        val active = meds.filter { it.enabled }
        if (active.isEmpty()) {
            return "您还没设过吃药提醒。想设的话，跟我说「帮我设吃药提醒」，我带您去设。"
        }

        val sb = StringBuilder("您设了这些吃药提醒：\n")
        active.forEach { med ->
            val times = med.sortedTimes.joinToString("、") {
                DeepSeekPromptBuilder.spokenMinuteOfDay(it)
            }
            sb.append(med.name).append("，一次").append(med.dose).append("，").append(times).append("\n")
        }
        sb.append("到点我会叫您。")
        return sb.toString()
    }

    private val ASK_WORDS = listOf(
        "几点", "什么时候", "啥时候", "几次", "哪些",
        "什么药", "吃啥", "吃的什么", "有没有设", "设了没", "怎么吃",
    )

    private val ACTION_PREFIXES = listOf("帮我", "给我", "我要设", "我想设")

    private val ACTION_WORDS = listOf("设一下", "添加", "新设", "加一个", "改一下")
}
