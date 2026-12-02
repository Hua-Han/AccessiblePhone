package com.eldershell.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MisTouchDetectorTest {

    private val det = MisTouchDetector()

    @Test
    fun `触点停留不足80ms视为误碰`() {
        val r = det.onTap("btn", downMs = 1000, upMs = 1050) // 50ms
        assertEquals(TapResult.Ignored(TapResult.IgnoreReason.TOO_SHORT), r)
    }

    @Test
    fun `触点停留达到80ms正常触发`() {
        val r = det.onTap("btn", downMs = 1000, upMs = 1080) // 80ms
        assertTrue(r is TapResult.Triggered)
        assertEquals(false, (r as TapResult.Triggered).rapidTapsDetected)
    }

    @Test
    fun `同一按钮800ms内重复触发被去重`() {
        val first = det.onTap("btn", downMs = 1000, upMs = 1100)
        assertTrue(first is TapResult.Triggered)

        val second = det.onTap("btn", downMs = 1300, upMs = 1400) // 距上次 300ms
        assertEquals(TapResult.Ignored(TapResult.IgnoreReason.DUPLICATE), second)
    }

    @Test
    fun `同一按钮超过800ms后可再次触发`() {
        det.onTap("btn", downMs = 1000, upMs = 1100)
        val again = det.onTap("btn", downMs = 2000, upMs = 2100) // 距上次 1000ms
        assertTrue(again is TapResult.Triggered)
    }

    @Test
    fun `不同按钮不互相去重`() {
        det.onTap("btnA", downMs = 1000, upMs = 1100)
        val b = det.onTap("btnB", downMs = 1100, upMs = 1200)
        assertTrue(b is TapResult.Triggered)
    }

    @Test
    fun `连续3次快速点击不同位置触发提示`() {
        det.onTap("a", downMs = 1000, upMs = 1090)
        det.onTap("b", downMs = 1120, upMs = 1210)
        val third = det.onTap("c", downMs = 1250, upMs = 1340)
        assertTrue(third is TapResult.Triggered)
        assertTrue((third as TapResult.Triggered).rapidTapsDetected)
    }

    @Test
    fun `快速点击间隔过长不触发提示`() {
        det.onTap("a", downMs = 1000, upMs = 1090)
        det.onTap("b", downMs = 3000, upMs = 3090) // 超过窗口
        val third = det.onTap("c", downMs = 5000, upMs = 5090)
        assertFalse((third as TapResult.Triggered).rapidTapsDetected)
    }
}

class HomeCardHeightTest {

    @Test
    fun `标准与大字号卡片高度104`() {
        assertEquals(104, HomeCardHeight.forScale(FontScale.STANDARD))
        assertEquals(104, HomeCardHeight.forScale(FontScale.LARGE))
    }

    @Test
    fun `特大与超大字号压缩卡片高度`() {
        assertEquals(96, HomeCardHeight.forScale(FontScale.EXTRA_LARGE))
        assertEquals(88, HomeCardHeight.forScale(FontScale.HUGE))
    }

    @Test
    fun `超大字号仍保持一屏`() {
        // 典型 800dp 高画布，超大字号也应放下
        assertTrue(HomeCardHeight.fitsOneScreen(canvasHeightDp = 800, scale = FontScale.HUGE))
    }

    @Test
    fun `极矮画布下判断放不下`() {
        assertFalse(HomeCardHeight.fitsOneScreen(canvasHeightDp = 400, scale = FontScale.HUGE))
    }
}

class SpeechQueueTest {

    private fun item(id: String, p: SpeechPriority, t: Long, key: String? = null) =
        SpeechItem(id = id, text = id, priority = p, dedupeKey = key, createdAtMs = t)

    @Test
    fun `高优先级插到队首`() {
        val q = SpeechQueue()
        q.enqueue(item("msg", SpeechPriority.NEW_MESSAGE, 1000))
        q.enqueue(item("call", SpeechPriority.INCOMING_CALL, 1001))
        assertEquals("call", q.peek()!!.id)
    }

    @Test
    fun `同优先级先进先出`() {
        val q = SpeechQueue()
        q.enqueue(item("a", SpeechPriority.NEW_MESSAGE, 1000))
        q.enqueue(item("b", SpeechPriority.NEW_MESSAGE, 1001))
        assertEquals("a", q.peek()!!.id)
        q.ack()
        assertEquals("b", q.peek()!!.id)
    }

    @Test
    fun `相同去重键5分钟内只保留一条`() {
        val q = SpeechQueue()
        assertTrue(q.enqueue(item("a", SpeechPriority.NEW_MESSAGE, 1000, key = "wechat-1")))
        assertFalse(q.enqueue(item("b", SpeechPriority.NEW_MESSAGE, 1001, key = "wechat-1")))
        assertEquals(1, q.size())
    }

    @Test
    fun `超过去重窗口可再次入队`() {
        val q = SpeechQueue()
        q.enqueue(item("a", SpeechPriority.NEW_MESSAGE, 1000, key = "wechat-1"))
        // 6 分钟后
        assertTrue(q.enqueue(item("b", SpeechPriority.NEW_MESSAGE, 1000 + 6 * 60 * 1000, key = "wechat-1")))
        assertEquals(2, q.size())
    }

    @Test
    fun `队列满时丢弃最低优先级队尾`() {
        val q = SpeechQueue(maxSize = 3)
        // 先塞满 3 条新消息
        q.enqueue(item("m1", SpeechPriority.NEW_MESSAGE, 1000))
        q.enqueue(item("m2", SpeechPriority.NEW_MESSAGE, 1001))
        q.enqueue(item("m3", SpeechPriority.NEW_MESSAGE, 1002))
        // 再来一条高优先级来电，应挤掉一条低优先级
        q.enqueue(item("call", SpeechPriority.INCOMING_CALL, 1003))
        assertEquals(3, q.size())
        assertEquals("call", q.peek()!!.id)
        // 队尾应是最低优先级中最早的被丢弃，剩下的都是新消息
        val ids = q.snapshot().map { it.id }
        assertTrue("call" in ids)
        assertEquals(3, ids.size)
    }

    @Test
    fun `ack移除队首`() {
        val q = SpeechQueue()
        q.enqueue(item("a", SpeechPriority.NEW_MESSAGE, 1000))
        q.enqueue(item("b", SpeechPriority.NEW_MESSAGE, 1001))
        assertEquals("a", q.ack()!!.id)
        assertEquals(1, q.size())
        assertEquals("b", q.peek()!!.id)
    }

    @Test
    fun `空队列peek返回null`() {
        val q = SpeechQueue()
        assertNull(q.peek())
        assertTrue(q.isEmpty())
    }

    @Test
    fun `按归属移除只清掉那一页的播报`() {
        val q = SpeechQueue()
        q.enqueue(item("ai", SpeechPriority.AI_ANSWER, 1000).copy(owner = "ui.AssistantActivity"))
        q.enqueue(item("msg", SpeechPriority.NEW_MESSAGE, 1001).copy(owner = "ui.MessageActivity"))
        // 系统级播报没有归属，不该被页面退出误伤
        q.enqueue(item("med", SpeechPriority.MEDICATION, 1002))

        val removed = q.removeByOwner("ui.AssistantActivity")
        assertEquals(1, removed)
        val left = q.snapshot().map { it.id }
        assertEquals(listOf("med", "msg"), left)
    }

    @Test
    fun `没有归属的播报不会被清理`() {
        val q = SpeechQueue()
        q.enqueue(item("med", SpeechPriority.MEDICATION, 1000))
        assertEquals(0, q.removeByOwner("ui.AssistantActivity"))
        assertEquals(1, q.size())
    }
}
