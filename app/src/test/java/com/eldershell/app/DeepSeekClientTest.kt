package com.eldershell.app

import com.eldershell.app.ai.DeepSeekClient
import com.eldershell.core.domain.ChatTurn
import com.eldershell.core.domain.CloudAssistantException
import com.eldershell.core.domain.IntentType
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * DeepSeekClient 的单元测试（不依赖真实网络，用注入的 httpExecutor 模拟返回）。
 */
class DeepSeekClientTest {

    /** 构造一个 OpenAI 兼容格式的返回串（content 做 JSON 转义）。 */
    private fun openAiResponse(content: String): String =
        """{"choices":[{"message":{"role":"assistant","content":${JSONObject.quote(content)}}}]}"""

    @Test
    fun `解析 outgoing_action 意图`() {
        val client = DeepSeekClient(
            apiKey = "test-key",
            httpExecutor = { _, _, _ ->
                openAiResponse("""{"intent":"outgoing_action","action":"打电话","target":"闺女","time":"","medication":"","search":"","answer":""}""")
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
        val client = DeepSeekClient(
            apiKey = "test-key",
            httpExecutor = { _, _, _ ->
                openAiResponse("""{"intent":"answer","action":"","target":"","time":"","medication":"","search":"","answer":"今天天气不错，出门记得加件外套。"}""")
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
        val client = DeepSeekClient(
            apiKey = "test-key",
            httpExecutor = { _, _, _ ->
                openAiResponse("```json\n{\"intent\":\"local_action\",\"action\":\"设吃药提醒\",\"target\":\"\",\"time\":\"下午三点\",\"medication\":\"降压药\",\"search\":\"\",\"answer\":\"\"}\n```")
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
        val client = DeepSeekClient(
            apiKey = "test-key",
            httpExecutor = { _, _, _ ->
                openAiResponse("好的，我记住了。")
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
        val client = DeepSeekClient(
            apiKey = "bad-key",
            httpExecutor = { _, _, _ -> throw CloudAssistantException("DeepSeek 接口返回错误码 401") },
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
        DeepSeekClient(
            apiKey = "test-key",
            httpExecutor = { _, _, body ->
                capturedBody = body
                openAiResponse("""{"intent":"answer","action":"","target":"","time":"","medication":"","search":"","answer":"好的"}""")
            },
        ).understand("帮我给闺女打电话")

        assertTrue(capturedBody.contains("deepseek-flash"))
        assertTrue(capturedBody.contains("system"))
        assertTrue(capturedBody.contains("帮我给闺女打电话"))
    }

    @Test
    fun `多轮历史会连同当前问题一起发给模型`() {
        var capturedBody = ""
        DeepSeekClient(
            apiKey = "test-key",
            httpExecutor = { _, _, body ->
                capturedBody = body
                openAiResponse("""{"intent":"answer","action":"","target":"","time":"","medication":"","search":"","answer":"一天一次"}""")
            },
        ).understand(
            listOf(ChatTurn("我血压高", "那盐要少吃。")),
            "那吃什么药",
        )

        // 上文里的问答都要在，且 assistant 角色只出现在历史里
        assertTrue("上文提问丢了", capturedBody.contains("我血压高"))
        assertTrue("上文回答丢了", capturedBody.contains("那盐要少吃。"))
        assertTrue("缺少 assistant 角色", capturedBody.contains("assistant"))
        // 当前这句要用「接着说」的措辞，提醒模型这是延续
        assertTrue(capturedBody.contains("那吃什么药"))
        assertTrue(capturedBody.contains("接着说"))
    }

    @Test
    fun `没有历史时不带接着说措辞`() {
        var capturedBody = ""
        DeepSeekClient(
            apiKey = "test-key",
            httpExecutor = { _, _, body ->
                capturedBody = body
                openAiResponse("""{"intent":"answer","action":"","target":"","time":"","medication":"","search":"","answer":"好的"}""")
            },
        ).understand("今天天气怎么样")

        assertTrue(capturedBody.contains("长辈说："))
        assertTrue(!capturedBody.contains("接着说"))
    }

    @Test
    fun `本机吃药提醒会作为独立 system 消息发给模型`() {
        var capturedBody = ""
        DeepSeekClient(
            apiKey = "test-key",
            httpExecutor = { _, _, body ->
                capturedBody = body
                openAiResponse("""{"intent":"answer","action":"","target":"","time":"","medication":"","search":"","answer":"您早上八点吃降压药"}""")
            },
        ).understand(
            emptyList(),
            "我什么时候吃药",
            "【长辈本机已设好的吃药提醒】\n- 降压药：一次一片，早上 8 点\n",
        )

        // 上下文要真的进请求
        assertTrue(capturedBody.contains("降压药"))
        assertTrue(capturedBody.contains("早上 8 点"))
        // 两条 system：一条角色提示词，一条本机事实
        val systemCount = Regex("\"role\":\\s*\"system\"").findAll(capturedBody).count()
        assertEquals(2, systemCount)
    }

    @Test
    fun `没有本机上下文时只有一条 system`() {
        var capturedBody = ""
        DeepSeekClient(
            apiKey = "test-key",
            httpExecutor = { _, _, body ->
                capturedBody = body
                openAiResponse("""{"intent":"answer","action":"","target":"","time":"","medication":"","search":"","answer":"好的"}""")
            },
        ).understand(emptyList(), "你好", null)

        val systemCount = Regex("\"role\":\\s*\"system\"").findAll(capturedBody).count()
        assertEquals(1, systemCount)
    }
}
