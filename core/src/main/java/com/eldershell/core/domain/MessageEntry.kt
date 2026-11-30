package com.eldershell.core.domain

/**
 * 消息缓存（设计文档第 8 章 MessageCache 表）。
 *
 * 只存通知里能读到的文字；[hasContent] 为 false 时按降级文案显示，不猜内容。
 */
data class MessageEntry(
    val id: Long,
    val ts: Long,
    val app: String,
    val sender: String,
    val text: String?,
    val hasContent: Boolean,
    val read: Boolean,
)
