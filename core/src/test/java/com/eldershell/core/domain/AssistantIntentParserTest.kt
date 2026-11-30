package com.eldershell.core.domain

import org.junit.Assert.*
import org.junit.Test

class AssistantIntentParserTest {

    private val parser = AssistantIntentParser()

    // ---------- 云端结果解析 ----------

    @Test
    fun `parse 纯问答`() {
        val a = parser.parse("answer", mapOf("answer" to "按住下面的绿色按钮说话"))
        assertEquals(IntentType.ANSWER, a?.type)
        assertEquals("按住下面的绿色按钮说话", a?.answerText)
    }

    @Test
    fun `parse 对外动作打电话`() {
        val a = parser.parse("outgoing_action", mapOf("action" to "打电话", "target" to "小敏"))
        assertEquals(IntentType.OUTGOING_ACTION, a?.type)
        assertEquals("小敏", a?.target)
    }

    @Test
    fun `parse 本机动作设吃药提醒`() {
        val a = parser.parse(
            "local_action",
            mapOf("action" to "设吃药提醒", "time" to "下午三点", "medication" to "降压药")
        )
        assertEquals(IntentType.LOCAL_ACTION, a?.type)
        assertEquals("下午三点", a?.timeText)
        assertEquals("降压药", a?.medication)
    }

    @Test
    fun `parse 意图类别大小写与别名兼容`() {
        assertEquals(IntentType.ANSWER, parser.parse("Answer", emptyMap())?.type)
        assertEquals(IntentType.LOCAL_ACTION, parser.parse("设提醒", emptyMap())?.type)
    }

    @Test
    fun `parse 未知意图返回 null`() {
        assertNull(parser.parse("unknown_thing", emptyMap()))
    }

    @Test
    fun `parse 超范围动作返回 null（代发消息）`() {
        assertNull(parser.parse("outgoing_action", mapOf("action" to "代发消息", "target" to "小敏")))
    }

    @Test
    fun `parse 超范围动作返回 null（转账）`() {
        assertNull(parser.parse("outgoing_action", mapOf("action" to "转账")))
    }

    // ---------- 本地兜底解析 ----------

    @Test
    fun `本地兜底识别打电话`() {
        val a = parser.parseLocalFallback("帮我给闺女打个电话")
        assertEquals(IntentType.OUTGOING_ACTION, a?.type)
        assertEquals("打电话", a?.action)
    }

    @Test
    fun `本地兜底识别发视频`() {
        val a = parser.parseLocalFallback("和小敏视频一下")
        assertEquals("发视频", a?.action)
    }

    @Test
    fun `本地兜底识别吃药提醒`() {
        val a = parser.parseLocalFallback("下午三点提醒我吃降压药")
        assertEquals(IntentType.LOCAL_ACTION, a?.type)
        assertEquals("下午", a?.timeText)
        assertEquals("降压药", a?.medication)
    }

    @Test
    fun `本地兜底识别找软件`() {
        val a = parser.parseLocalFallback("相机在哪")
        assertEquals(IntentType.LOCAL_ACTION, a?.type)
        assertEquals("找软件", a?.action)
    }

    @Test
    fun `本地兜底识别不了返回 null（不硬猜）`() {
        assertNull(parser.parseLocalFallback("今天天气怎么样"))
        assertNull(parser.parseLocalFallback(""))
    }

    @Test
    fun `本地兜底提取目标人排除停用词`() {
        val a = parser.parseLocalFallback("打电话给我")
        assertNull(a?.target)
    }
}
