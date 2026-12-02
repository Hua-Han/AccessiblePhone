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
    /** 是否来自系统通讯录（用于系统通讯录删改后自动同步，手动添加的为 false）。 */
    val fromSystem: Boolean = false,
    val sortOrder: Int,
) {
    /** 用于无照片时的占位显示：取姓名第一个字符（中文或字母），空则用「?」。 */
    val placeholderChar: Char
        get() = name.trim().firstOrNull() ?: '?'
}
