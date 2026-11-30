package com.eldershell.core.domain

/**
 * 用户设置（设计文档第 8 章 Settings 表）。
 *
 * [aiKeyRef] 只存密钥引用，不存明文；密钥明文仅留在加密区，界面对长辈隐藏。
 */
data class AppSettings(
    val fontScale: Float,
    val ttsRate: Float,
    val volume: Int,
    val nightMute: Boolean,
    val aiEnabled: Boolean,
    val aiKeyRef: String?,
    val familyPin: String,
)

/**
 * 字号档位（设计文档第 2.2 节）。默认档 2「大」。
 */
enum class FontScale(val value: Float, val label: String) {
    STANDARD(1.0f, "标准"),
    LARGE(1.15f, "大"),
    EXTRA_LARGE(1.3f, "特大"),
    HUGE(1.45f, "超大");

    companion object {
        val DEFAULT = LARGE
        fun fromValue(v: Float): FontScale? = entries.firstOrNull { it.value == v }
    }
}
