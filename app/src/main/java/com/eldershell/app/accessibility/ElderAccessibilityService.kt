package com.eldershell.app.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.view.accessibility.AccessibilityEvent
import com.eldershell.app.ElderShellApp
import com.eldershell.app.ui.InterceptOverlayActivity
import com.eldershell.app.ui.MainActivity
import com.eldershell.core.domain.InterceptDecision
import com.eldershell.core.domain.InterceptEngine
import com.eldershell.core.domain.MisTouchDetector

/**
 * 长辈看护无障碍服务。
 *
 * 职责（设计文档 F1 / G1）：
 * 1. 监听窗口变化，抓取当前界面文字；
 * 2. 用 [InterceptEngine] 判断是否广告/误触诱导页；
 * 3. 命中疑似时弹出 [InterceptOverlayActivity] 大字确认层（不静默拦，不代做决定）；
 * 4. 提供代点能力（一键接听等）。
 */
class ElderAccessibilityService : AccessibilityService() {

    private val engine: InterceptEngine get() = ElderShellApp.app.interceptEngine
    private val misTouch = MisTouchDetector()

    private var lastInterceptedText: String = ""

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        val root = rootInActiveWindow ?: return

        // 只在「窗口状态变化」时做一次检测，避免同一窗口反复弹
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return

        val pkg = event.packageName?.toString() ?: return
        // 自己家的界面不检测
        if (pkg == packageName) return

        // 防退出锁：退到系统桌面（HOME）时自动拉回安心桌面（主动退出暂停拉回）
        if (ElderShellApp.app.exitLockEnabled && !ElderShellApp.app.exitLockPaused && isHomeLauncher(pkg)) {
            pullBackHome()
            return
        }

        val text = collectText(root)
        if (text.isBlank() || text == lastInterceptedText) return

        // 官方应用商店不拦（用户主动装软件）
        val isAppStore = isAppStore(pkg)
        val decision = engine.decide(pkg, text, isAppStore, System.currentTimeMillis())

        // 调试日志：记录窗口检测结果（便于真机回归验证服务确实在工作）
        android.util.Log.d(TAG, "窗口检测 pkg=$pkg isAppStore=$isAppStore decision=$decision text前80字=${text.take(80)}")

        if (decision == InterceptDecision.SUSPICIOUS || decision == InterceptDecision.UNCERTAIN) {
            // 30 秒去重
            if (engine.shouldDedupe(pkg, System.currentTimeMillis())) return
            engine.recordConfirm(pkg, System.currentTimeMillis())
            lastInterceptedText = text
            showInterceptOverlay(pkg, decision)
        }
    }

    override fun onInterrupt() {}

    /** 递归收集当前窗口所有可见文字。 */
    private fun collectText(node: android.view.accessibility.AccessibilityNodeInfo): String {
        val sb = StringBuilder()
        if (!node.text.isNullOrBlank()) sb.append(node.text).append(' ')
        if (node.contentDescription != null) sb.append(node.contentDescription).append(' ')
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            sb.append(collectText(child))
        }
        return sb.toString()
    }

    private fun isAppStore(pkg: String): Boolean =
        pkg in OFFICIAL_STORES

    /** 弹出拦截确认层（大字 + 语音问「这是您要装的吗」）。 */
    private fun showInterceptOverlay(sourceApp: String, decision: InterceptDecision) {
        val intent = Intent(this, InterceptOverlayActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(InterceptOverlayActivity.EXTRA_SOURCE_APP, sourceApp)
            putExtra(InterceptOverlayActivity.EXTRA_DECISION, decision.name)
        }
        startActivity(intent)
    }

    /** 当前前台是否是系统默认桌面（HOME）。 */
    private fun isHomeLauncher(pkg: String): Boolean {
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val info = packageManager.resolveActivity(homeIntent, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
        return info?.activityInfo?.packageName == pkg
    }

    /** 退到系统桌面时拉回安心桌面。 */
    private fun pullBackHome() {
        runCatching {
            val intent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        }
    }

    /** 代点一个坐标（用于一键接听等，需 canPerformGestures）。 */
    fun performTap(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 100))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    companion object {
        private const val TAG = "ElderAccessibility"

        /** 官方应用商店白名单（商店内不拦截）。 */
        private val OFFICIAL_STORES = setOf(
            "com.android.vending",           // Google Play
            "com.heytap.market",             // OPPO
            "com.vivo.appstore",             // vivo
            "com.xiaomi.market",             // 小米
            "com.huawei.appmarket",          // 华为
            "com.bbk.appstore",              // vivo 旧版
            "com.tencent.android.qqdownloader", // 应用宝
            "com.qihoo.appstore",            // 360
        )
    }
}
