package com.eldershell.core.domain

/**
 * 联系人列表排序与展示规则（设计文档 P03）。
 *
 * 规则：
 * - 紧急联系人永远排第一（不管 sortOrder）；
 * - 其余按 sortOrder 升序，sortOrder 相同则按姓名；
 * - 照片缺失时用姓名首字占位（见 Contact.placeholderChar）。
 */
object ContactList {
    /**
     * 返回排序后的联系人列表：紧急联系人第一，其余按 sortOrder。
     * 不修改入参。
     */
    fun sorted(contacts: List<Contact>): List<Contact> {
        return contacts.sortedWith(
            compareByDescending<Contact> { it.isEmergency }
                .thenBy { it.sortOrder }
                .thenBy { it.name }
        )
    }

    /** 紧急联系人（若有多个，返回第一个，通常只有一个）。 */
    fun emergency(contacts: List<Contact>): Contact? =
        contacts.firstOrNull { it.isEmergency }
}
