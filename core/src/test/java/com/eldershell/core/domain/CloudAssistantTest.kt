package com.eldershell.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudAssistantTest {

    @Test
    fun `toAction 映射 outgoing_action`() {
        val r = CloudIntentResult(
            intentType = "outgoing_action", action = "打电话", target = "闺女",
            timeText = null, medication = null, searchTarget = null, answerText = null,
        )
        val a = r.toAction()
        assertNotNull(a)
        assertEquals(IntentType.OUTGOING_ACTION, a!!.type)
        assertEquals("打电话", a.action)
        assertEquals("闺女", a.target)
    }

    @Test
    fun `toAction 映射 answer 闲聊`() {
        val r = CloudIntentResult(
            intentType = "answer", action = null, target = null,
            timeText = null, medication = null, searchTarget = null,
            answerText = "今天天气不错，出门记得加件外套。",
        )
        val a = r.toAction()
        assertNotNull(a)
        assertEquals(IntentType.ANSWER, a!!.type)
        assertEquals("今天天气不错，出门记得加件外套。", a.answerText)
    }

    @Test
    fun `toAction 未知意图返回 null`() {
        val r = CloudIntentResult(
            intentType = "transfer_money", action = "转账", target = null,
            timeText = null, medication = null, searchTarget = null, answerText = null,
        )
        assertNull(r.toAction())
    }

    @Test
    fun `toAction 本地动作映射设提醒`() {
        val r = CloudIntentResult(
            intentType = "local_action", action = "设吃药提醒", target = null,
            timeText = "下午三点", medication = "降压药", searchTarget = null, answerText = null,
        )
        val a = r.toAction()
        assertNotNull(a)
        assertEquals(IntentType.LOCAL_ACTION, a!!.type)
        assertEquals("下午三点", a.timeText)
        assertEquals("降压药", a.medication)
    }

    @Test
    fun `prompt 包含安全边界约束`() {
        val p = DeepSeekPromptBuilder.SYSTEM_PROMPT
        // 三类意图都在
        assertTrue(p.contains("answer"))
        assertTrue(p.contains("local_action"))
        assertTrue(p.contains("outgoing_action"))
        // 安全边界：禁止代办危险动作
        assertTrue(p.contains("转账") || p.contains("付款") || p.contains("代发"))
        // 要求 JSON 输出
        assertTrue(p.contains("JSON"))
    }

    @Test
    fun `userPrompt 包含长辈原话`() {
        val p = DeepSeekPromptBuilder.userPrompt("帮我给闺女打电话")
        assertTrue(p.contains("帮我给闺女打电话"))
    }
}
