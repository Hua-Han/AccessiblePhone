package com.eldershell.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.eldershell.core.domain.Medication
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

/**
 * 用药提醒仓库：药列表以 JSON 数组存进 DataStore。
 */
class MedicationRepository(private val context: Context) {

    fun medications(): Flow<List<Medication>> =
        context.elderDataStore.data.map { prefs -> decodeList(prefs[KEY_MEDS]) }

    suspend fun add(med: Medication): Medication {
        var saved = med
        context.elderDataStore.edit { prefs ->
            val list = decodeList(prefs[KEY_MEDS]).toMutableList()
            val nextId = (list.maxOfOrNull { it.id } ?: 0L) + 1
            saved = med.copy(id = nextId)
            list.add(saved)
            prefs[KEY_MEDS] = encodeList(list)
        }
        return saved
    }

    suspend fun update(med: Medication) {
        context.elderDataStore.edit { prefs ->
            val list = decodeList(prefs[KEY_MEDS]).map { if (it.id == med.id) med else it }
            prefs[KEY_MEDS] = encodeList(list)
        }
    }

    suspend fun remove(id: Long) {
        context.elderDataStore.edit { prefs ->
            prefs[KEY_MEDS] = encodeList(decodeList(prefs[KEY_MEDS]).filterNot { it.id == id })
        }
    }

    companion object {
        private val KEY_MEDS = stringPreferencesKey("medications")

        private fun encodeList(list: List<Medication>): String {
            val arr = JSONArray()
            list.forEach { arr.put(it.toJson()) }
            return arr.toString()
        }

        private fun decodeList(raw: String?): List<Medication> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                (0 until arr.length()).map { arr.getJSONObject(it).toMedication() }
            }.getOrDefault(emptyList())
        }

        private fun Medication.toJson() = JSONObject().apply {
            put("id", id)
            put("name", name)
            put("dose", dose)
            put("times", JSONArray(times))
            put("note", note ?: JSONObject.NULL)
            put("enabled", enabled)
        }

        private fun JSONObject.toMedication(): Medication {
            val arr = getJSONArray("times")
            val times = (0 until arr.length()).map { arr.getInt(it) }
            return Medication(
                id = getLong("id"),
                name = getString("name"),
                dose = getString("dose"),
                times = times,
                note = if (isNull("note")) null else getString("note"),
                enabled = getBoolean("enabled"),
            )
        }
    }
}
