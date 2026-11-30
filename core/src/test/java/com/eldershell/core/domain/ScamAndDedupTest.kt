package com.eldershell.core.domain

import org.junit.Assert.*
import org.junit.Test

class ScamDetectorTest {

    private val detector = ScamDetector()

    @Test
    fun `已知联系人无风险`() {
        val r = detector.assess(IncomingItem("小敏", "今天下午我过去", isKnownContact = true, isCall = false))
        assertEquals(ScamRisk.NONE, r)
    }

    @Test
    fun `陌生号码来电给基础提醒`() {
        val r = detector.assess(IncomingItem("13800000000", "", isKnownContact = false, isCall = true))
        assertEquals(ScamRisk.LOW, r)
    }

    @Test
    fun `陌生短信含链接高风险`() {
        val r = detector.assess(
            IncomingItem("1069000000", "您的积分即将过期，点击 http://xx.com 领取", isKnownContact = false, isCall = false)
        )
        assertEquals(ScamRisk.HIGH, r)
    }

    @Test
    fun `陌生短信含验证码诱导高风险`() {
        val r = detector.assess(
            IncomingItem("1069000000", "您的银行卡异常，请提供验证码", isKnownContact = false, isCall = false)
        )
        assertEquals(ScamRisk.HIGH, r)
    }

    @Test
    fun `陌生短信无链接仅基础提醒`() {
        val r = detector.assess(
            IncomingItem("13800000000", "你好，在吗", isKnownContact = false, isCall = false)
        )
        assertEquals(ScamRisk.LOW, r)
    }
}

class MessageDeduperTest {

    private val deduper = MessageDeduper()

    @Test
    fun `首次消息应处理`() {
        assertTrue(deduper.shouldProcess("小敏", "你好", nowMs = 1000L))
    }

    @Test
    fun `同一条消息5分钟内重复跳过`() {
        deduper.shouldProcess("小敏", "你好", nowMs = 1000L)
        assertFalse(deduper.shouldProcess("小敏", "你好", nowMs = 2000L))
    }

    @Test
    fun `超过5分钟后重新处理`() {
        deduper.shouldProcess("小敏", "你好", nowMs = 1000L)
        assertTrue(deduper.shouldProcess("小敏", "你好", nowMs = 1000L + 6 * 60_000L))
    }

    @Test
    fun `不同内容不重复`() {
        deduper.shouldProcess("小敏", "你好", nowMs = 1000L)
        assertTrue(deduper.shouldProcess("小敏", "再见", nowMs = 2000L))
    }

    @Test
    fun `不同发送人同内容不重复`() {
        deduper.shouldProcess("小敏", "你好", nowMs = 1000L)
        assertTrue(deduper.shouldProcess("儿子", "你好", nowMs = 2000L))
    }

    @Test
    fun `清空后重新处理`() {
        deduper.shouldProcess("小敏", "你好", nowMs = 1000L)
        deduper.clear()
        assertTrue(deduper.shouldProcess("小敏", "你好", nowMs = 2000L))
    }
}
