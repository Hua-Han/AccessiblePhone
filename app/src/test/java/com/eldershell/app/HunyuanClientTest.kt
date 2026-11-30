package com.eldershell.app

import com.eldershell.app.ai.HunyuanClient
import com.eldershell.core.domain.CloudAssistantException
import com.eldershell.core.domain.IntentType
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * HunyuanClient 的单元测试（不依赖真实网络，用注入的 httpExecutor 模拟混元返回）。
 */
class HunyuanClientTest {

    /** 构造一个混元 OpenAI 兼容格式的返回串（content 做 JSON 转义）。 */
    private fun hunyuanResponse(content: String): String =
        """{"choices":[{"message":{"role":"assistant","content":${JSONObject.quote(content)}}}]}"""

    @Test
    fun `解析 outgoing_action 意图`() {
        val client = HunyuanClient(
            apiKey = "test-key",
            httpExecutor = { _, _, _ ->
                hunyuanResponse("""{"intent":"outgoing_action","action":"打电话","target":"闺女","time":"","medication":"","search":"","answer":""}""")
            },
        )
        val result = client.understand("帮我给闺女打电话")
        val action = result.toAction()
        assertNotNull(action)
        assertEquals(IntentType.OUTGOING_ACTION, action!!.type)
        assertEquals("打电话", action.action)
        assertEquals("闺女", action.target)
    }

    @Test
    fun `解析 answer 闲聊`() {
        val client = HunyuanClient(
            apiKey = "test-key",
            httpExecutor = { _, _, _ ->
                hunyuanResponse("""{"intent":"answer","action":"","target":"","time":"","medication":"","search":"","answer":"今天天气不错，出门记得加件外套。"}""")
            },
        )
        val result = client.understand("今天天气怎么样")
        val action = result.toAction()
        assertNotNull(action)
        assertEquals(IntentType.ANSWER, action!!.type)
        assertEquals("今天天气不错，出门记得加件外套。", action.answerText)
    }

    @Test
    fun `模型输出被 markdown 代码块包裹也能解析`() {
        val client = HunyuanClient(
            apiKey = "test-key",
            httpExecutor = { _, _, _ ->
                hunyuanResponse("```json\n{\"intent\":\"local_action\",\"action\":\"设吃药提醒\",\"target\":\"\",\"time\":\"下午三点\",\"medication\":\"降压药\",\"search\":\"\",\"answer\":\"\"}\n```")
            },
        )
        val result = client.understand("下午三点提醒我吃降压药")
        val action = result.toAction()
        assertNotNull(action)
        assertEquals(IntentType.LOCAL_ACTION, action!!.type)
        assertEquals("降压药", action.medication)
        assertEquals("下午三点", action.timeText)
    }

    @Test
    fun `模型没输出 JSON 时退化为纯问答`() {
        val client = HunyuanClient(
            apiKey = "test-key",
            httpExecutor = { _, _, _ ->
                hunyuanResponse("好的，我记住了。")
            },
        )
        val result = client.understand("随便说点什么")
        val action = result.toAction()
        assertNotNull(action)
        assertEquals(IntentType.ANSWER, action!!.type)
        assertEquals("好的，我记住了。", action.answerText)
    }

    @Test
    fun `接口返回错误码时抛异常`() {
        val client = HunyuanClient(
            apiKey = "bad-key",
            httpExecutor = { _, _, _ -> throw CloudAssistantException("混元接口返回错误码 401") },
        )
        var thrown = false
        try {
            client.understand("你好")
        } catch (e: CloudAssistantException) {
            thrown = true
        }
        assertTrue(thrown)
    }

    @Test
    fun `请求体包含系统提示词与用户原话`() {
        var capturedBody = ""
        HunyuanClient(
            apiKey = "test-key",
            httpExecutor = { _, _, body ->
                capturedBody = body
                hunyuanResponse("""{"intent":"answer","action":"","target":"","time":"","medication":"","search":"","answer":"好的"}""")
            },
        ).understand("帮我给闺女打电话")

        // 请求体应包含 model、system 提示、user 原话
        assertTrue(capturedBody.contains("hunyuan-turbo"))
        assertTrue(capturedBody.contains("system"))
        assertTrue(capturedBody.contains("帮我给闺女打电话"))
    }
}
