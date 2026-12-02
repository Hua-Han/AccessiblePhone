package com.eldershell.app.ai

import android.content.Context
import com.eldershell.core.domain.AssistantAction
import com.eldershell.core.domain.AssistantIntentParser
import com.eldershell.core.domain.ChatTurn
import com.eldershell.core.domain.CloudAssistantClient
import com.eldershell.core.domain.CloudAssistantException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 云端助手门面：统一「读密钥 → 调云端 → 失败降级本地」的流程。
 *
 * 使用方（AssistantActivity）只需调用 [understand]，无需关心内部：
 * - 有 API Key → 走 DeepSeek 云端（意图理解 + 闲聊问答）；
 * - 无 Key / 断网 / 超时 / 失败 → 降级到本地关键词兜底。
 */
class CloudAssistantService(private val context: Context) {

    private val configStore = CloudConfigStore(context)
    private val localParser = AssistantIntentParser()

    /** 最近一次云端调用失败原因（null 表示成功或未调用）。供 UI 展示，便于排查。 */
    @Volatile
    var lastError: String? = null
        private set

    /** 是否已配置 API Key（同步检查，供 UI 决定提示文案）。 */
    suspend fun hasApiKey(): Boolean = configStore.apiKey() != null

    /**
     * 理解一句话，返回领域动作。
     *
     * @param history 前几轮对话，用于消解「它 / 这个 / 那还要吗」这类指代。
     * @param context 本机事实（已设的吃药提醒等），随请求一起发给模型。
     * @return 解析出的动作；云端与本地都识别不了时返回 null（走「没听清」）。
     */
    suspend fun understand(
        rawText: String,
        history: List<ChatTurn> = emptyList(),
        context: String? = null,
    ): AssistantAction? = withContext(Dispatchers.IO) {
        val key = configStore.apiKey()
        lastError = null
        if (key.isNullOrBlank()) {
            // 无 Key：直接本地兜底
            return@withContext localParser.parseLocalFallback(rawText)
        }

        val client: CloudAssistantClient = DeepSeekClient(apiKey = key)
        try {
            val result = client.understand(history, rawText, context)
            val action = result.toAction()
            if (action == null) lastError = "模型返回的内容无法解析成动作"
            action ?: localParser.parseLocalFallback(rawText)
        } catch (e: CloudAssistantException) {
            // 云端失败：降级本地，但记录原因供 UI 展示
            lastError = e.message
            localParser.parseLocalFallback(rawText)
        }
    }

    /** 读取当前 API Key（未配置返回 null）。 */
    suspend fun apiKey(): String? = configStore.apiKey()

    /** 保存 API Key。 */
    suspend fun saveApiKey(key: String) = configStore.saveApiKey(key)

    /** 清除 API Key。 */
    suspend fun clearApiKey() = configStore.clear()
}
