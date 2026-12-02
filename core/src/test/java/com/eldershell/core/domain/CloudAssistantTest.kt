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

    @Test
    fun `prompt 覆盖长辈日常生活场景且不限制篇幅`() {
        val p = DeepSeekPromptBuilder.SYSTEM_PROMPT
        // 覆盖面：身体用药、吃喝起居、出门办事、手机使用、防骗、家常
        assertTrue("缺少用药场景", p.contains("药"))
        assertTrue("缺少吃喝场景", p.contains("吃"))
        assertTrue("缺少出门办事场景", p.contains("出门") || p.contains("医保"))
        assertTrue("缺少手机使用场景", p.contains("手机"))
        assertTrue("缺少防骗场景", p.contains("骗"))
        // 说话方式：口语直白、句子短、不限字数
        assertTrue("未要求短句口语", p.contains("句子要短"))
        assertTrue("未放开篇幅上限", p.contains("上限"))
        // 禁止把 markdown 排版符号念给长辈
        assertTrue("未禁止星号表情等符号", p.contains("星号") && p.contains("表情符号"))
    }

    @Test
    fun `吃药提醒会整理成可读上下文`() {
        val meds = listOf(
            Medication(
                id = 1, name = "降压药", dose = "一片",
                times = listOf(8 * 60, 18 * 60), note = "饭后", enabled = true,
            ),
            Medication(
                id = 2, name = "钙片", dose = "两片",
                times = listOf(12 * 60 + 30), note = null, enabled = true,
            ),
        )
        val ctx = DeepSeekPromptBuilder.medicationContext(meds)

        // 药名、剂量、口语化时间都要在
        assertTrue(ctx.contains("降压药"))
        assertTrue(ctx.contains("一片"))
        assertTrue(ctx.contains("早上 8 点"))
        assertTrue(ctx.contains("晚上 6 点"))
        assertTrue(ctx.contains("中午 12 点 30 分"))
        assertTrue(ctx.contains("饭后"))
    }

    @Test
    fun `没有吃药提醒时明确说明没设过`() {
        val ctx = DeepSeekPromptBuilder.medicationContext(emptyList())
        assertTrue(ctx.contains("没设"))
    }

    @Test
    fun `停用的提醒不出现在上下文里`() {
        val meds = listOf(
            Medication(id = 1, name = "停掉的药", dose = "一片", times = listOf(480), note = null, enabled = false),
        )
        val ctx = DeepSeekPromptBuilder.medicationContext(meds)
        assertTrue("停用的药不该出现", !ctx.contains("停掉的药"))
    }

    @Test
    fun `任意时间点都能说成人话`() {
        // 10:30 这种自定义时间，以前只能选早/中/晚，现在要能准确念出来
        assertEquals("上午 10 点 30 分", DeepSeekPromptBuilder.spokenMinuteOfDay(10 * 60 + 30))
        assertEquals("早上 8 点", DeepSeekPromptBuilder.spokenMinuteOfDay(8 * 60))
        assertEquals("中午 12 点", DeepSeekPromptBuilder.spokenMinuteOfDay(12 * 60))
        assertEquals("下午 3 点 5 分", DeepSeekPromptBuilder.spokenMinuteOfDay(15 * 60 + 5))
        assertEquals("晚上 9 点", DeepSeekPromptBuilder.spokenMinuteOfDay(21 * 60))
        assertEquals("凌晨 12 点", DeepSeekPromptBuilder.spokenMinuteOfDay(0))
    }
}
