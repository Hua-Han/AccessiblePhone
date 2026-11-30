package com.eldershell.core.domain

/**
 * 拦截结果（设计文档 InterceptLog.result）。
 */
enum class InterceptResult { BLOCKED, ALLOWED, TIMEOUT }

/**
 * 拦截记录（InterceptLog 表）。供设置页显示「今天挡了几次」与撤销白名单。
 */
data class InterceptLog(
    val id: Long,
    val ts: Long,
    val sourceApp: String,
    val reason: String,
    val result: InterceptResult,
    val whitelisted: Boolean,
)
