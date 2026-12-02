package com.eldershell.app.weather

import com.eldershell.core.domain.WeatherClient
import com.eldershell.core.domain.WeatherData
import com.eldershell.core.domain.WeatherException
import com.eldershell.core.domain.WeatherKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * 和风天气（QWeather）实时天气客户端。
 *
 * 接入点：https://devapi.qweather.com/v7/weather/now?location=<位置>&key=<Key>
 * 鉴权：key 参数（免费版需到 https://dev.qweather.com 注册获取）。
 * location 支持城市名（如「广州」）或 LocationID。
 *
 * 只用 JDK 的 HttpURLConnection，与 DeepSeekClient 一致，不引入第三方网络库。
 */
class QWeatherClient(
    private val apiKey: String,
    /** 开发者专属 API Host（控制台「设置」中查看，形如 abc.xyz.qweatherapi.com）。 */
    private val apiHost: String,
    /** 供测试注入的 HTTP 执行器；生产环境为 null 走真实网络。 */
    private val httpExecutor: ((String) -> String)? = null,
) : WeatherClient {

    override suspend fun now(location: String): WeatherData = withContext(Dispatchers.IO) {
        val url = "https://$apiHost/v7/weather/now?location=${URLEncoder.encode(location, "UTF-8")}&key=$apiKey"
        val raw = if (httpExecutor != null) httpExecutor.invoke(url) else get(url)
        parse(location, raw)
    }

    /** 发起真实 HTTP GET。 */
    private fun get(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        return try {
            conn.requestMethod = "GET"
            conn.connectTimeout = 10_000
            conn.readTimeout = 10_000
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                throw WeatherException("天气接口返回错误码 $code：${text.take(200)}")
            }
            text
        } catch (e: WeatherException) {
            android.util.Log.e("QWeatherClient", "调用和风天气失败: ${e.message}")
            throw e
        } catch (e: Exception) {
            android.util.Log.e("QWeatherClient", "调用和风天气异常", e)
            throw WeatherException("调用和风天气失败：${e.message}", e)
        } finally {
            conn.disconnect()
        }
    }

    /** 解析和风天气返回，映射成 [WeatherData]。 */
    private fun parse(city: String, raw: String): WeatherData {
        val root = JSONObject(raw)
        val code = root.optString("code")
        if (code != "200") {
            throw WeatherException("天气接口返回错误 code=$code")
        }
        val now = root.optJSONObject("now") ?: throw WeatherException("天气数据为空")
        val temp = now.optString("temp")
        val text = now.optString("text")
        val icon = now.optString("icon")
        return WeatherData(
            city = city,
            temp = temp,
            text = text,
            kind = mapKind(icon),
        )
    }

    /** 和风天气 icon 代码 → 语义化天气类型。 */
    private fun mapKind(icon: String): WeatherKind = when {
        icon == "100" -> WeatherKind.SUNNY
        icon == "101" || icon == "102" || icon == "103" -> WeatherKind.CLOUDY
        icon == "104" -> WeatherKind.OVERCAST
        icon.startsWith("3") -> WeatherKind.RAINY   // 3xx 各种雨 / 雷阵雨
        icon.startsWith("4") -> WeatherKind.SNOWY   // 4xx 各种雪
        icon.startsWith("5") -> WeatherKind.FOGGY   // 5xx 雾 / 霾
        else -> WeatherKind.UNKNOWN
    }
}
