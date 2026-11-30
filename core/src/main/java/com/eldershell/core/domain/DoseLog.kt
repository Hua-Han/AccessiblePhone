package com.eldershell.core.domain

/**
 * 服药记录动作（设计文档第 8 章 DoseLog.action）。
 */
enum class DoseAction { TAKEN, SNOOZED, MISSED }

/**
 * 服药记录（DoseLog 表）。只记本机，V1 不上传、不通知家属。
 */
data class DoseLog(
    val id: Long,
    val medId: Long,
    val scheduledAt: Long,
    val action: DoseAction,
    val actualAt: Long,
)
