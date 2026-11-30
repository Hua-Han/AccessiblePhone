package com.eldershell.core.domain

/**
 * 防诈骗判断器（设计文档 F7 / M5）。
 *
 * 只做「提醒」，不阻断长辈的决定——识别风险，把「先问家里人」变成一次点击。
 */

/** 风险等级。 */
enum class ScamRisk {
    /** 无风险。 */
    NONE,
    /** 需提醒：陌生号码来电等。 */
    LOW,
    /** 高风险：含链接的陌生短信、陌生人发链接。 */
    HIGH,
}

/** 待判断的来电/消息。 */
data class IncomingItem(
    val sender: String,
    val content: String = "",
    /** 是否来自通讯录已知联系人。 */
    val isKnownContact: Boolean,
    /** 是否系统来电（vs 短信/微信消息）。 */
    val isCall: Boolean,
)

/**
 * 防诈骗判断器。
 *
 * 规则（本地、保守、只提醒不阻断）：
 * - 已知联系人 → 无风险
 * - 陌生号码来电 → LOW（提醒「不认识的人，先别信」）
 * - 陌生内容含链接/网址/验证码诱导 → HIGH
 */
class ScamDetector(
    /** 链接/诱导特征关键词。 */
    private val riskyPatterns: Set<String> = setOf(
        "http", "www.", ".com", ".cn", ".net", "链接", "网址", "点击", "验证码",
        "退款", "中奖", "奖金", "转账", "银行卡", "密码", "安全账户",
    ),
) {

    fun assess(item: IncomingItem): ScamRisk {
        // 已知联系人：默认无风险（即便误标，也符合「不阻断长辈」原则）
        if (item.isKnownContact) return ScamRisk.NONE

        // 陌生来源：先给基础提醒
        val hasRisky = riskyPatterns.any { item.content.contains(it, ignoreCase = true) }
        return if (hasRisky) ScamRisk.HIGH else ScamRisk.LOW
    }
}
