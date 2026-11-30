package com.eldershell.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InterceptEngineTest {

    private val engine = InterceptEngine()

    @Test
    fun `命中诱导文案判疑似广告`() {
        val d = engine.decide("抖音", "恭喜中奖！立即领取", isAppStore = false, nowMs = 1000)
        assertEquals(InterceptDecision.SUSPICIOUS, d)
    }

    @Test
    fun `含安装或下载但无诱导词判不确定`() {
        val d = engine.decide("浏览器", "正在下载文件", isAppStore = false, nowMs = 1000)
        assertEquals(InterceptDecision.UNCERTAIN, d)
    }

    @Test
    fun `普通页面不拦`() {
        val d = engine.decide("微信", "今天下午我过去", isAppStore = false, nowMs = 1000)
        assertEquals(InterceptDecision.NORMAL, d)
    }

    @Test
    fun `官方应用商店内不拦`() {
        val d = engine.decide("应用商店", "立即安装", isAppStore = true, nowMs = 1000)
        assertEquals(InterceptDecision.NORMAL, d)
    }

    @Test
    fun `白名单来源不再拦`() {
        engine.removeFromWhitelist("抖音") // 确保干净
        // 连续两次放行后进白名单
        engine.onAllowed("抖音")
        assertTrue(engine.onAllowed("抖音"))
        val d = engine.decide("抖音", "立即领取", isAppStore = false, nowMs = 1000)
        assertEquals(InterceptDecision.NORMAL, d)
    }

    @Test
    fun `连续两次放行才进白名单`() {
        engine.removeFromWhitelist("浏览器")
        assertFalse(engine.onAllowed("浏览器")) // 第 1 次，未达阈值
        assertFalse(engine.isWhitelisted("浏览器"))
        assertTrue(engine.onAllowed("浏览器")) // 第 2 次，进白名单
        assertTrue(engine.isWhitelisted("浏览器"))
    }

    @Test
    fun `点不是清零连续放行计数`() {
        engine.removeFromWhitelist("抖音")
        engine.onAllowed("抖音") // streak=1
        engine.onBlocked("抖音") // 清零
        assertFalse(engine.onAllowed("抖音")) // 重新从 1 开始，未达阈值
        assertFalse(engine.isWhitelisted("抖音"))
    }

    @Test
    fun `撤销白名单后恢复拦截`() {
        engine.removeFromWhitelist("抖音")
        engine.onAllowed("抖音")
        engine.onAllowed("抖音")
        assertTrue(engine.isWhitelisted("抖音"))

        engine.removeFromWhitelist("抖音")
        assertFalse(engine.isWhitelisted("抖音"))
        val d = engine.decide("抖音", "立即领取", isAppStore = false, nowMs = 1000)
        assertEquals(InterceptDecision.SUSPICIOUS, d)
    }

    @Test
    fun `30秒内同来源去重`() {
        engine.recordConfirm("抖音", 1000)
        assertTrue(engine.shouldDedupe("抖音", nowMs = 2000)) // 1 秒内
        assertFalse(engine.shouldDedupe("抖音", nowMs = 1000 + 30_001)) // 超过 30 秒
    }

    @Test
    fun `不同来源不去重`() {
        engine.recordConfirm("抖音", 1000)
        assertFalse(engine.shouldDedupe("浏览器", nowMs = 2000))
    }

    @Test
    fun `系统安装器界面不拦`() {
        val e = InterceptEngine(
            systemTrustedSources = setOf("com.android.packageinstaller"),
        )
        val d = e.decide(
            "com.android.packageinstaller",
            "是否安装此应用？安装 取消",
            isAppStore = false,
            nowMs = 1000,
        )
        assertEquals(InterceptDecision.NORMAL, d)
    }

    @Test
    fun `系统安装器即使含诱导词也不拦`() {
        val e = InterceptEngine(
            systemTrustedSources = setOf("com.android.packageinstaller"),
        )
        val d = e.decide(
            "com.android.packageinstaller",
            "立即安装",
            isAppStore = false,
            nowMs = 1000,
        )
        assertEquals(InterceptDecision.NORMAL, d)
    }

    @Test
    fun `非系统来源含安装字样仍拦`() {
        val e = InterceptEngine(
            systemTrustedSources = setOf("com.android.packageinstaller"),
        )
        val d = e.decide("浏览器", "正在安装应用", isAppStore = false, nowMs = 1000)
        assertEquals(InterceptDecision.UNCERTAIN, d)
    }
}
