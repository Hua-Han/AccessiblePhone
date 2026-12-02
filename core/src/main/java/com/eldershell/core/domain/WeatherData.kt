package com.eldershell.core.domain

/**
 * 天气类型（语义化，app 层据此映射本地图标）。
 */
enum class WeatherKind { SUNNY, CLOUDY, OVERCAST, RAINY, SNOWY, FOGGY, UNKNOWN }

/**
 * 一条实时天气数据。
 *
 * @param city 城市名（由调用方传入/定位得到）
 * @param temp 温度字符串，如「26」
 * @param text 天气状况文字，如「晴」「小雨」
 * @param kind 语义化天气类型，用于选择图标
 */
data class WeatherData(
    val city: String,
    val temp: String,
    val text: String,
    val kind: WeatherKind,
) {
    /** 供语音播报的口语化文案，如「广州今天晴，26度」。 */
    fun spokenText(): String = "${city}今天${text}，${temp}度"
}

/**
 * 天气数据客户端抽象。
 *
 * core 层只依赖本接口，不依赖任何网络库；具体 HTTP 实现在 app 层（参考 DeepSeekClient），
 * 保证 core 纯 JVM、可单元测试。云端不可用时调用方降级为「暂未获取到天气」的占位展示。
 */
interface WeatherClient {
    /**
     * 获取指定位置的实时天气。
     *
     * @param location 城市名或 LocationID（如「广州」或「101280101」）
     * @throws WeatherException 请求失败（网络 / 鉴权 / 超限）时抛出
     */
    suspend fun now(location: String): WeatherData
}

/** 天气接口调用失败（网络 / 鉴权 / 超限等），调用方应降级为占位展示。 */
class WeatherException(message: String, cause: Throwable? = null) : Exception(message, cause)
