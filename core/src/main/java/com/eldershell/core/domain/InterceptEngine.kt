package com.eldershell.core.domain

/**
 * 拦截判断结果（设计文档 F1）。
 */
enum class InterceptDecision {
    /** 疑似广告，需要弹确认层。 */
    SUSPICIOUS,
    /** 不确定，也弹确认层（但文案更温和）。 */
    UNCERTAIN,
    /** 正常，放行不弹。 */
    NORMAL,
}

/**
 * 拦截判断引擎（设计文档 F1 / M3，本产品核心）。
 *
 * 分两层：
 * 1. 本地规则（本类）——来源、诱导文案、跳转链路、点击间隔；
 * 2. 云端辅助——拿不准时由调用方触发，本类只暴露「是否需要云端复核」。
 *
 * 白名单规则（设计文档 F1 兜底）：
 * 同一来源连续 [allowCountForWhitelist] 次「是，我要装」→ 加入白名单，之后不再弹。
 */
class InterceptEngine(
    private val allowCountForWhitelist: Int = 2,
    /** 诱导文案关键词（本地规则）。仅保留「强诱导」组合词，泛化的「下载/安装」走 UNCERTAIN 分支。 */
    private val baitKeywords: Set<String> = setOf(
        "立即下载", "立即领取", "免费领取", "点击领取", "马上安装",
        "领红包", "中奖", "限时", "一键领取", "领取奖励", "立即安装",
    ),
    /**
     * 系统可信来源（白名单）。这些是系统/官方组件，界面里出现「安装/下载」
     * 属于正常流程，不应弹拦截层。典型：系统安装器（PackageInstaller）、
     * 系统设置、文件管理器等。由调用方（无障碍服务）注入，保持领域层纯净。
     */
    private val systemTrustedSources: Set<String> = emptySet(),
) {
    /** 本机白名单来源。 */
    private val whitelist = mutableSetOf<String>()

    /** 各来源连续「是」的次数。 */
    private val allowStreak = mutableMapOf<String, Int>()

    /** 各来源最近一次弹确认的时间，用于 30 秒去重。 */
    private val lastConfirmAt = mutableMapOf<String, Long>()

    /**
     * 判断一个事件是否需要拦截。
     *
     * @param sourceApp  来源应用（如「抖音」「浏览器」）
     * @param pageText   当前页面可识别的文字（含按钮文案）
     * @param isAppStore 是否来自官方应用商店（商店内不拦截）
     * @param nowMs      当前时间
     * @return 拦截决策
     */
    fun decide(sourceApp: String, pageText: String, isAppStore: Boolean, nowMs: Long): InterceptDecision {
        // 白名单：不再拦
        if (sourceApp in whitelist) return InterceptDecision.NORMAL

        // 官方应用商店内不拦（用户主动装软件）
        if (isAppStore) return InterceptDecision.NORMAL

        // 系统可信来源（安装器/设置等）不拦——避免误拦系统正常安装确认界面
        if (sourceApp in systemTrustedSources) return InterceptDecision.NORMAL

        val hits = baitKeywords.count { pageText.contains(it) }

        // 命中诱导文案 → 疑似
        if (hits >= 1) return InterceptDecision.SUSPICIOUS

        // 有「安装/下载」字样但非诱导词 → 不确定
        if (pageText.contains("安装") || pageText.contains("下载")) {
            return InterceptDecision.UNCERTAIN
        }

        return InterceptDecision.NORMAL
    }

    /**
     * 同一来源在 30 秒内是否应去重（不重复弹确认层）。
     */
    fun shouldDedupe(sourceApp: String, nowMs: Long, dedupeWindowMs: Long = 30_000L): Boolean {
        val last = lastConfirmAt[sourceApp]
        return last != null && nowMs - last < dedupeWindowMs
    }

    /**
     * 记录一次弹确认层（用于 30 秒去重）。
     */
    fun recordConfirm(sourceApp: String, nowMs: Long) {
        lastConfirmAt[sourceApp] = nowMs
    }

    /**
     * 用户点了「是，我要装」。返回该来源是否已达到白名单阈值。
     */
    fun onAllowed(sourceApp: String): Boolean {
        val streak = (allowStreak[sourceApp] ?: 0) + 1
        allowStreak[sourceApp] = streak
        if (streak >= allowCountForWhitelist) {
            whitelist.add(sourceApp)
            return true
        }
        return false
    }

    /** 用户点了「不是」，清零该来源的连续放行计数。 */
    fun onBlocked(sourceApp: String) {
        allowStreak[sourceApp] = 0
    }

    /** 撤销某来源的白名单（设计文档 P10-5）。 */
    fun removeFromWhitelist(sourceApp: String) {
        whitelist.remove(sourceApp)
        allowStreak[sourceApp] = 0
    }

    /** 是否在白名单中。 */
    fun isWhitelisted(sourceApp: String): Boolean = sourceApp in whitelist

    /** 当前白名单快照。 */
    fun whitelistSnapshot(): Set<String> = whitelist.toSet()
}
