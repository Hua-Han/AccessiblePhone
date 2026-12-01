package com.eldershell.app.ai

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

/**
 * 云端大模型配置存储（DataStore）。
 *
 * 只存 API Key（用户运行时手动输入），其余（baseUrl/model）用默认值。
 * 密钥只存本机、不进代码库、不上传。
 */

private val Context.cloudDataStore: DataStore<Preferences> by preferencesDataStore(name = "cloud_config")

class CloudConfigStore(private val context: Context) {

    /** 读取当前 API Key（无则返回 null）。 */
    suspend fun apiKey(): String? =
        context.cloudDataStore.data.first()[KEY_API_KEY]

    /** 保存 API Key。 */
    suspend fun saveApiKey(key: String) {
        context.cloudDataStore.edit { it[KEY_API_KEY] = key.trim() }
    }

    /** 清除 API Key。 */
    suspend fun clear() {
        context.cloudDataStore.edit { it.remove(KEY_API_KEY) }
    }

    companion object {
        private val KEY_API_KEY = stringPreferencesKey("deepseek_api_key")
    }
}
