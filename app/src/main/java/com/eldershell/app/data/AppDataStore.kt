package com.eldershell.app.data

import android.content.Context
import androidx.datastore.preferences.preferencesDataStore

/**
 * 全局 DataStore（Preferences）单例。
 *
 * 选型说明：本机无法访问 Google Maven，Room 的注解处理器（room-compiler）
 * 无缓存且无法下载，故 V1 用 DataStore + JSON 持久化。
 * 各 Repository 按统一接口封装，后续有网络时可平滑替换为 Room，调用方无感。
 */
internal val Context.elderDataStore by preferencesDataStore(name = "elder_shell")
