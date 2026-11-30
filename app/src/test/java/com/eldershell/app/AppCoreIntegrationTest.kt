package com.eldershell.app

import com.eldershell.core.domain.AssistantIntentParser
import com.eldershell.core.domain.InterceptDecision
import com.eldershell.core.domain.InterceptEngine
import com.eldershell.core.domain.OverlayDispatcher
import com.eldershell.core.domain.OverlayKind
import org.junit.Assert.*
import org.junit.Test

/**
 * app 模块与 core 领域逻辑的集成测试。
 *
 * 验证 app 层能正确复用 core 的核心引擎（拦截、意图、浮层调度），
 * 确保两个模块的依赖关系与 API 契约稳定。
 */
class AppCoreIntegrationTest {

    @Test
    fun `拦截引擎在 app 环境可正常使用`() {
        val engine = InterceptEngine()
        // 诱导文案 → 疑似
        assertEquals(
            InterceptDecision.SUSPICIOUS,
            engine.decide("浏览器", "点击立即下载领取红包", isAppStore = false, nowMs = 0L)
        )
        // 官方商店不拦
        assertEquals(
            InterceptDecision.NORMAL,
            engine.decide("com.xiaomi.market", "安装微信", isAppStore = true, nowMs = 0L)
        )
    }

    @Test
    fun `意图解析器在 app 环境可正常使用`() {
        val parser = AssistantIntentParser()
        val a = parser.parseLocalFallback("帮我给闺女打电话")
        assertEquals("打电话", a?.action)
    }

    @Test
    fun `浮层调度器在 app 环境可正常使用`() {
        val d = OverlayDispatcher()
        d.requestShow(OverlayKind.MEDICATION)
        assertTrue(d.requestShow(OverlayKind.CALL))
        assertEquals(OverlayKind.CALL, d.current())
    }
}
