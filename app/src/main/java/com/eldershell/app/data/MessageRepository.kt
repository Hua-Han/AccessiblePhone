package com.eldershell.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.eldershell.core.domain.MessageEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

/**
 * 消息仓库：通知监听抓到的微信/短信消息，以 JSON 数组存进 DataStore。
 * 对外按时间倒序返回（最新在前）。
 */
class MessageRepository(private val context: Context) {

    fun messages(): Flow<List<MessageEntry>> =
        context.elderDataStore.data.map { prefs -> decodeList(prefs[KEY_MSGS]).sortedByDescending { it.ts } }

    suspend fun add(entry: MessageEntry) {
        context.elderDataStore.edit { prefs ->
            val list = decodeList(prefs[KEY_MSGS]).toMutableList()
            list.add(entry)
            prefs[KEY_MSGS] = encodeList(list)
        }
    }

    suspend fun markRead(id: Long) {
        context.elderDataStore.edit { prefs ->
            val list = decodeList(prefs[KEY_MSGS]).map { if (it.id == id) it.copy(read = true) else it }
            prefs[KEY_MSGS] = encodeList(list)
        }
    }

    suspend fun clear() {
        context.elderDataStore.edit { prefs -> prefs[KEY_MSGS] = encodeList(emptyList()) }
    }

    suspend fun delete(id: Long) {
        context.elderDataStore.edit { prefs ->
            prefs[KEY_MSGS] = encodeList(decodeList(prefs[KEY_MSGS]).filterNot { it.id == id })
        }
    }

    suspend fun deleteRead() {
        context.elderDataStore.edit { prefs ->
            prefs[KEY_MSGS] = encodeList(decodeList(prefs[KEY_MSGS]).filterNot { it.read })
        }
    }

    suspend fun markAllRead() {
        context.elderDataStore.edit { prefs ->
            prefs[KEY_MSGS] = encodeList(decodeList(prefs[KEY_MSGS]).map { if (it.read) it else it.copy(read = true) })
        }
    }

    companion object {
        private val KEY_MSGS = stringPreferencesKey("messages")

        private fun encodeList(list: List<MessageEntry>): String {
            val arr = JSONArray()
            list.forEach { arr.put(it.toJson()) }
            return arr.toString()
        }

        private fun decodeList(raw: String?): List<MessageEntry> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                (0 until arr.length()).map { arr.getJSONObject(it).toMessage() }
            }.getOrDefault(emptyList())
        }

        private fun MessageEntry.toJson() = JSONObject().apply {
            put("id", id)
            put("ts", ts)
            put("app", app)
            put("sender", sender)
            put("text", text ?: JSONObject.NULL)
            put("hasContent", hasContent)
            put("read", read)
        }

        private fun JSONObject.toMessage() = MessageEntry(
            id = getLong("id"),
            ts = getLong("ts"),
            app = getString("app"),
            sender = getString("sender"),
            text = if (isNull("text")) null else getString("text"),
            hasContent = getBoolean("hasContent"),
            read = getBoolean("read"),
        )
    }
}
