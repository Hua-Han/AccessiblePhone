package com.eldershell.core.domain

import org.junit.Assert.*
import org.junit.Test

class OverlayDispatcherTest {

    private val d = OverlayDispatcher()

    @Test
    fun `无浮层时任意浮层可显示`() {
        assertTrue(d.requestShow(OverlayKind.MESSAGE))
        assertEquals(OverlayKind.MESSAGE, d.current())
    }

    @Test
    fun `更高优先级抢占低优先级`() {
        d.requestShow(OverlayKind.AI)
        assertTrue(d.requestShow(OverlayKind.CALL))
        assertEquals(OverlayKind.CALL, d.current())
    }

    @Test
    fun `低优先级不能抢占高优先级`() {
        d.requestShow(OverlayKind.CALL)
        assertFalse(d.requestShow(OverlayKind.MESSAGE))
        assertEquals(OverlayKind.CALL, d.current())
    }

    @Test
    fun `同优先级允许刷新`() {
        d.requestShow(OverlayKind.CALL)
        assertTrue(d.requestShow(OverlayKind.CALL))
        assertEquals(OverlayKind.CALL, d.current())
    }

    @Test
    fun `来电永远压过用药和拦截`() {
        d.requestShow(OverlayKind.MEDICATION)
        assertTrue(d.requestShow(OverlayKind.CALL))
        assertEquals(OverlayKind.CALL, d.current())
        // 拦截也压不过来电
        assertFalse(d.requestShow(OverlayKind.INTERCEPT))
        assertEquals(OverlayKind.CALL, d.current())
    }

    @Test
    fun `用药压过拦截`() {
        d.requestShow(OverlayKind.INTERCEPT)
        assertTrue(d.requestShow(OverlayKind.MEDICATION))
        assertEquals(OverlayKind.MEDICATION, d.current())
    }

    @Test
    fun `关闭当前浮层后清空`() {
        d.requestShow(OverlayKind.CALL)
        d.dismiss(OverlayKind.CALL)
        assertNull(d.current())
    }

    @Test
    fun `关闭已让位浮层不影响当前浮层`() {
        d.requestShow(OverlayKind.AI)
        d.requestShow(OverlayKind.CALL) // CALL 抢占 AI
        d.dismiss(OverlayKind.AI)       // AI 调用方关闭自己，但当前已是 CALL
        assertEquals(OverlayKind.CALL, d.current())
    }

    @Test
    fun `关闭全部`() {
        d.requestShow(OverlayKind.SCAM)
        d.dismissAll()
        assertNull(d.current())
    }
}
