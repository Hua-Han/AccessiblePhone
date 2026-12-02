package com.eldershell.app.ai

import com.eldershell.core.domain.ChatTurn
import com.eldershell.core.domain.CloudAssistantClient
import com.eldershell.core.domain.CloudAssistantException
import com.eldershell.core.domain.CloudIntentResult
import com.eldershell.core.domain.DeepSeekPromptBuilder
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

/**
 * DeepSeek 大模型客户端（OpenAI 兼容接口）。
 *
 * 接入点：https://api.deepseek.com/v1/chat/completions
 * 鉴权：Authorization: Bearer <API Key>（sk- 开头）
 * 模型：默认 deepseek-flash（DeepSeek-V4.1-Flash）。
 *
 * 只用 JDK 的 HttpURLConnection，不引入第三方网络库，减小体积、降低依赖风险。
 */
class DeepSeekClient(
    private val apiKey: String,
    private val baseUrl: String = "https://api.deepseek.com/v1/chat/completions",
    private val model: String = "deepseek-flash",
    /** 供测试注入的 HTTP 执行器；生产环境为 null 走真实网络。 */
    private val httpExecutor: ((String, String, String) -> String)? = null,
) : CloudAssistantClient {

    override fun understand(
        history: List<ChatTurn>,
        text: String,
        context: String?,
    ): CloudIntentResult {
        val body = buildRequestBody(history, text, context)
        val raw = if (httpExecutor != null) {
            httpExecutor.invoke(baseUrl, apiKey, body)
        } else {
            post(body)
        }
        return parseResponse(raw)
    }

    /**
     * 构造发给 DeepSeek 的请求体（OpenAI chat.completions 格式）。
     *
     * 消息顺序：system（角色与规则）→ system（本机事实，如吃药提醒）
     * → 历史里交替的 user/assistant → 本次 user。
     *
     * 本机事实单独放一条 system，而不是塞进对话里：
     * 它每轮都要以「事实」的身份出现，不能让模型当成上文聊天内容去复述。
     * 历史里的 assistant 存的是当时给长辈看的那段话（不是 JSON 外壳），
     * 这样模型读到的是一段自然的聊天记录，而不是一堆结构化噪音。
     */
    private fun buildRequestBody(
        history: List<ChatTurn>,
        text: String,
        context: String?,
    ): String {
        val messages = org.json.JSONArray()

        messages.put(JSONObject().apply {
            put("role", "system")
            put("content", DeepSeekPromptBuilder.SYSTEM_PROMPT)
        })

        if (!context.isNullOrBlank()) {
            messages.put(JSONObject().apply {
                put("role", "system")
                put("content", context)
            })
        }

        history.forEach { turn ->
            messages.put(JSONObject().apply {
                put("role", "user")
                put("content", turn.userText)
            })
            messages.put(JSONObject().apply {
                put("role", "assistant")
                put("content", turn.assistantText)
            })
        }

        messages.put(JSONObject().apply {
            put("role", "user")
            put("content", DeepSeekPromptBuilder.userPrompt(text, hasHistory = history.isNotEmpty()))
        })

        val req = JSONObject().apply {
            put("model", model)
            put("messages", messages)
            // 意图分类靠 prompt 约束即可；温度稍高一点，口语回答才不会干巴。
            put("temperature", 0.5)
            // 允许长回答：长辈问「血压高怎么办」这类，答案要能讲透，不能被截断。
            put("max_tokens", 2048)
        }
        return req.toString()
    }

    /** 发起真实 HTTP POST。 */
    private fun post(body: String): String {
        val conn = URL(baseUrl).openConnection() as HttpURLConnection
        return try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 15_000
            // 长回答生成更慢，读超时给到 60 秒，避免内容生成到一半被判超时。
            conn.readTimeout = 60_000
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
                throw CloudAssistantException("DeepSeek 接口返回错误码 $code：${responseText.take(200)}")
            }
            responseText
        } catch (e: CloudAssistantException) {
            android.util.Log.e("DeepSeekClient", "调用 DeepSeek 失败: ${e.message}")
            throw e
        } catch (e: Exception) {
            android.util.Log.e("DeepSeekClient", "调用 DeepSeek 异常", e)
            throw CloudAssistantException("调用 DeepSeek 失败：${e.message}", e)
        } finally {
            conn.disconnect()
        }
    }

    /** 解析 DeepSeek 返回，提取模型输出的 JSON 内容并映射成 [CloudIntentResult]。 */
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
            throw CloudAssistantException("DeepSeek 返回内容为空")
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
            // JSON 整体解析失败。答案可能很长，模型偶尔会漏转义引号导致结构坏掉，
            // 这里先尝试单独把 answer 字段抠出来，避免把整段 JSON 原样念给长辈听。
            val salvaged = salvageAnswer(content)
            CloudIntentResult(
                intentType = "answer", action = null, target = null,
                timeText = null, medication = null, searchTarget = null,
                answerText = salvaged ?: content.trim(),
            )
        }
    }

    /** 从坏掉的 JSON 里抢救 answer 字段的值（转义字符还原）。失败返回 null。 */
    private fun salvageAnswer(content: String): String? {
        val m = Regex("\"answer\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").find(content) ?: return null
        val raw = m.groupValues[1]
        if (raw.isBlank()) return null
        return raw
            .replace("\\n", "\n")
            .replace("\\r", "")
            .replace("\\t", " ")
            .replace("\\\"", "\"")
            .replace("\\\\", "\\")
            .trim()
            .takeIf { it.isNotEmpty() }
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
