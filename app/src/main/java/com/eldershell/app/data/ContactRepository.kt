package com.eldershell.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.eldershell.core.domain.Contact
import com.eldershell.core.domain.ContactList
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

/**
 * 联系人仓库：联系人列表以 JSON 数组存进 DataStore。
 * 对外返回按「紧急优先 + sortOrder」排好序的列表（复用 core 的排序规则）。
 */
class ContactRepository(private val context: Context) {

    fun contacts(): Flow<List<Contact>> =
        context.elderDataStore.data.map { prefs -> ContactList.sorted(decodeList(prefs[KEY_CONTACTS])) }

    suspend fun add(contact: Contact) {
        context.elderDataStore.edit { prefs ->
            val list = decodeList(prefs[KEY_CONTACTS]).toMutableList()
            val nextId = (list.maxOfOrNull { it.id } ?: 0L) + 1
            list.add(contact.copy(id = nextId))
            prefs[KEY_CONTACTS] = encodeList(list)
        }
    }

    suspend fun update(contact: Contact) {
        context.elderDataStore.edit { prefs ->
            val list = decodeList(prefs[KEY_CONTACTS]).map { if (it.id == contact.id) contact else it }
            prefs[KEY_CONTACTS] = encodeList(list)
        }
    }

    /** 批量导入（逐个分配新 id，不覆盖已有联系人）。 */
    suspend fun addAll(newContacts: List<Contact>) {
        if (newContacts.isEmpty()) return
        context.elderDataStore.edit { prefs ->
            val list = decodeList(prefs[KEY_CONTACTS]).toMutableList()
            var nextId = (list.maxOfOrNull { it.id } ?: 0L) + 1
            newContacts.forEach { c -> list.add(c.copy(id = nextId++)) }
            prefs[KEY_CONTACTS] = encodeList(list)
        }
    }

    suspend fun remove(id: Long) {
        context.elderDataStore.edit { prefs ->
            prefs[KEY_CONTACTS] = encodeList(decodeList(prefs[KEY_CONTACTS]).filterNot { it.id == id })
        }
    }

    /** 从系统通讯录批量导入后整体覆盖（保留已有 id 由调用方处理）。 */
    suspend fun replaceAll(contacts: List<Contact>) {
        context.elderDataStore.edit { prefs -> prefs[KEY_CONTACTS] = encodeList(contacts) }
    }

    companion object {
        private val KEY_CONTACTS = stringPreferencesKey("contacts")

        private fun encodeList(list: List<Contact>): String {
            val arr = JSONArray()
            list.forEach { arr.put(it.toJson()) }
            return arr.toString()
        }

        private fun decodeList(raw: String?): List<Contact> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                (0 until arr.length()).map { arr.getJSONObject(it).toContact() }
            }.getOrDefault(emptyList())
        }

        private fun Contact.toJson() = JSONObject().apply {
            put("id", id)
            put("name", name)
            put("photoUri", photoUri ?: JSONObject.NULL)
            put("phone", phone ?: JSONObject.NULL)
            put("wxId", wxId ?: JSONObject.NULL)
            put("isEmergency", isEmergency)
            put("fromSystem", fromSystem)
            put("sortOrder", sortOrder)
        }

        private fun JSONObject.toContact() = Contact(
            id = getLong("id"),
            name = getString("name"),
            photoUri = if (isNull("photoUri")) null else getString("photoUri"),
            phone = if (isNull("phone")) null else getString("phone"),
            wxId = if (isNull("wxId")) null else getString("wxId"),
            isEmergency = getBoolean("isEmergency"),
            fromSystem = getBoolean("fromSystem"),
            sortOrder = getInt("sortOrder"),
        )
    }
}
