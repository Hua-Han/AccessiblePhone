package com.eldershell.app.ai

import com.eldershell.core.domain.CloudAssistantClient
import com.eldershell.core.domain.CloudAssistantException
import com.eldershell.core.domain.CloudIntentResult
import com.eldershell.core.domain.HunyuanPromptBuilder
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

/**
 * 腾讯混元大模型客户端（OpenAI 兼容接口）。
 *
 * 接入点：https://api.hunyuan.cloud.tencent.com/v1/chat/completions
 * 鉴权：Authorization: Bearer <API Key>
 * 模型：默认 hunyuan-turbo（响应快、性价比高，适合长辈助手这种短对话）。
 *
 * 只用 JDK 的 HttpURLConnection，不引入第三方网络库，减小体积、降低依赖风险。
 */
class HunyuanClient(
    private val apiKey: String,
    private val baseUrl: String = "https://api.hunyuan.cloud.tencent.com/v1/chat/completions",
    private val model: String = "hunyuan-turbo",
    /** 供测试注入的 HTTP 执行器；生产环境为 null 走真实网络。 */
    private val httpExecutor: ((String, String, String) -> String)? = null,
) : CloudAssistantClient {

    override fun understand(text: String): CloudIntentResult {
        val body = buildRequestBody(text)
        val raw = if (httpExecutor != null) {
            httpExecutor.invoke(baseUrl, apiKey, body)
        } else {
            post(body)
        }
        return parseResponse(raw)
    }

    /** 构造发给混元的请求体（OpenAI chat.completions 格式）。 */
    private fun buildRequestBody(text: String): String {
        val req = JSONObject().apply {
            put("model", model)
            put("messages", org.json.JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "system")
                    put("content", HunyuanPromptBuilder.SYSTEM_PROMPT)
                })
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", HunyuanPromptBuilder.userPrompt(text))
                })
            })
            put("temperature", 0.2) // 低温度：意图解析要稳定、少发挥
        }
        return req.toString()
    }

    /** 发起真实 HTTP POST。 */
    private fun post(body: String): String {
        val conn = URL(baseUrl).openConnection() as HttpURLConnection
        return try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("Authorization", "Bearer $apiKey")
            conn.outputStream.use { os ->
                os.write(body.toByteArray(StandardCharsets.UTF_8))
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val responseText = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                throw CloudAssistantException("混元接口返回错误码 $code：${responseText.take(200)}")
            }
            responseText
        } catch (e: CloudAssistantException) {
            android.util.Log.e("HunyuanClient", "调用混元失败: ${e.message}")
            throw e
        } catch (e: Exception) {
            android.util.Log.e("HunyuanClient", "调用混元异常", e)
            throw CloudAssistantException("调用混元失败：${e.message}", e)
        } finally {
            conn.disconnect()
        }
    }

    /** 解析混元返回，提取模型输出的 JSON 内容并映射成 [CloudIntentResult]。 */
    private fun parseResponse(raw: String): CloudIntentResult {
        // 第一层：OpenAI 格式 { choices: [ { message: { content: "..." } } ] }
        val content = try {
            val root = JSONObject(raw)
            val choices = root.optJSONArray("choices")
            val first = choices?.optJSONObject(0)
            first?.optJSONObject("message")?.optString("content")
        } catch (e: Exception) {
            null
        }

        if (content.isNullOrBlank()) {
            throw CloudAssistantException("混元返回内容为空")
        }

        // 第二层：content 里是模型输出的 JSON（可能被模型包了 markdown 代码块，做清洗）
        val jsonStr = extractJson(content)
        return try {
            val obj = JSONObject(jsonStr)
            CloudIntentResult(
                intentType = obj.optString("intent").takeIf { it.isNotBlank() },
                action = obj.optString("action").takeIf { it.isNotBlank() },
                target = obj.optString("target").takeIf { it.isNotBlank() },
                timeText = obj.optString("time").takeIf { it.isNotBlank() },
                medication = obj.optString("medication").takeIf { it.isNotBlank() },
                searchTarget = obj.optString("search").takeIf { it.isNotBlank() },
                answerText = obj.optString("answer").takeIf { it.isNotBlank() },
            )
        } catch (e: Exception) {
            // 模型没输出合法 JSON（可能直接给了答案文本），退化为纯问答
            CloudIntentResult(
                intentType = "answer", action = null, target = null,
                timeText = null, medication = null, searchTarget = null,
                answerText = content.trim(),
            )
        }
    }

    /** 从模型输出里抠出 JSON 片段（去掉可能的 ```json ... ``` 包裹）。 */
    private fun extractJson(s: String): String {
        val trimmed = s.trim()
        // 去掉 markdown 代码块包裹
        val noFence = trimmed
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        // 截取首个 { 到最后一个 } 之间
        val start = noFence.indexOf('{')
        val end = noFence.lastIndexOf('}')
        return if (start >= 0 && end > start) noFence.substring(start, end + 1) else noFence
    }
}
