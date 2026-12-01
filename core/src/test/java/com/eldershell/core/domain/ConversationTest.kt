package com.eldershell.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 会话上下文窗口的单测：留几轮、超长怎么裁、清空后是否真的空。 */
class ConversationTest {

    @Test
    fun `按顺序保留多轮问答`() {
        val c = Conversation()
        c.append("我血压高", "那要少吃盐。")
        c.append("那吃什么药", "听医生的，常见的有氨氯地平。")

        val h = c.history()
        assertEquals(2, h.size)
        assertEquals("我血压高", h[0].userText)
        assertEquals("那要少吃盐。", h[0].assistantText)
        assertEquals("那吃什么药", h[1].userText)
    }

    @Test
    fun `超过轮数上限时丢掉最老的`() {
        val c = Conversation(maxTurns = 3)
        repeat(5) { i -> c.append("问$i", "答$i") }

        val h = c.history()
        assertEquals(3, h.size)
        // 只剩最后三轮
        assertEquals("问2", h[0].userText)
        assertEquals("问4", h[2].userText)
    }

    @Test
    fun `总字数超限时从最老的开始丢，但至少留一轮`() {
        val c = Conversation(maxTurns = 100, maxChars = 20)
        c.append("一二三四五", "六七八九十")   // 10 字
        c.append("甲乙丙丁戊", "己庚辛壬癸")   // 10 字
        c.append("子丑寅卯辰", "巳午未申酉")   // 10 字 → 共 30 字，超了

        val h = c.history()
        assertTrue("不该把全部轮次丢掉", h.isNotEmpty())
        // 最新的那轮一定还在
        assertEquals("子丑寅卯辰", h.last().userText)
        // 总字数没超
        assertTrue(h.sumOf { it.userText.length + it.assistantText.length } <= 20)
    }

    @Test
    fun `空内容不占位`() {
        val c = Conversation()
        c.append("", "答")
        c.append("问", "  ")
        assertTrue(c.isEmpty())
        assertEquals(0, c.size)
    }

    @Test
    fun `清空后 history 为空`() {
        val c = Conversation()
        c.append("问", "答")
        assertTrue(c.isNotEmpty())
        c.clear()
        assertTrue(c.isEmpty())
        assertTrue(c.history().isEmpty())
    }
}
