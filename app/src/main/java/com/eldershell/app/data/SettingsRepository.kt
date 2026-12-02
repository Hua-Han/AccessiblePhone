package com.eldershell.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import com.eldershell.core.domain.FontScale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * 用户设置仓库（DataStore 原生键值）。
 * 当前只落地字号，其余设置（TTS 语速/音量、夜间静音、AI 开关等）后续补充。
 */
class SettingsRepository(private val context: Context) {

    /** 当前字号档（默认「大」）。 */
    val fontScale: Flow<FontScale> = context.elderDataStore.data.map { prefs ->
        FontScale.fromValue(prefs[KEY_FONT_SCALE] ?: FontScale.DEFAULT.value) ?: FontScale.DEFAULT
    }

    suspend fun setFontScale(scale: FontScale) {
        context.elderDataStore.edit { it[KEY_FONT_SCALE] = scale.value }
    }

    /** 防退出锁（默认开启）。 */
    val exitLock: Flow<Boolean> = context.elderDataStore.data.map { prefs ->
        prefs[KEY_EXIT_LOCK] ?: true
    }

    suspend fun setExitLock(enabled: Boolean) {
        context.elderDataStore.edit { it[KEY_EXIT_LOCK] = enabled }
    }

    private companion object {
        val KEY_FONT_SCALE = floatPreferencesKey("font_scale")
        val KEY_EXIT_LOCK = booleanPreferencesKey("exit_lock")
    }
}
