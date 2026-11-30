package com.eldershell.core.domain

/**
 * 联系人（设计文档第 8 章 Contact 表）。
 *
 * 照片存本机私有目录；无照片时由 UI 层用姓名首字生成占位图。
 */
data class Contact(
    val id: Long,
    val name: String,
    val photoUri: String?,
    val phone: String?,
    val wxId: String?,
    val isEmergency: Boolean,
    val sortOrder: Int,
) {
    /** 用于无照片时的占位显示：取姓名第一个字符（中文或字母），空则用「?」。 */
    val placeholderChar: Char
        get() = name.trim().firstOrNull() ?: '?'
}
