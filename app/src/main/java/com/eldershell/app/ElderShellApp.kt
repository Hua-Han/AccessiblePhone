package com.eldershell.app

import android.app.Application
import android.content.Context
import com.eldershell.core.domain.InterceptEngine
import com.eldershell.core.domain.OverlayDispatcher
import com.eldershell.core.domain.SpeechQueue

/**
 * 应用级单例容器：持有跨页面共享的领域对象。
 *
 * 说明：V1 数据全部本机存储（通过 DataStore/Room），
 * 这里只做内存态的单例注入，便于各组件共享拦截引擎、语音队列、浮层调度器。
 */
class ElderShellApp : Application() {

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    /** 全局拦截引擎（单例）。 */
    val interceptEngine: InterceptEngine by lazy {
        InterceptEngine(systemTrustedSources = SYSTEM_TRUSTED_SOURCES)
    }

    /** 全局浮层调度器（保证屏幕上同时最多一个全屏浮层）。 */
    val overlayDispatcher: OverlayDispatcher by lazy { OverlayDispatcher() }

    /** 全局语音队列（单一队列、按优先级）。 */
    val speechQueue: SpeechQueue by lazy { SpeechQueue() }

    companion object {
        lateinit var instance: ElderShellApp
            private set

        val app: ElderShellApp get() = instance

        /**
         * 系统可信来源（白名单）。界面含「安装/下载」也放行，避免误拦系统正常安装确认界面。
         * 覆盖各厂商的 PackageInstaller（安装器）与系统设置、文件管理、下载管理器等。
         */
        private val SYSTEM_TRUSTED_SOURCES = setOf(
            "com.android.packageinstaller",      // AOSP / 多数厂商系统安装器
            "com.google.android.packageinstaller", // Google 安装器
            "com.huawei.android.internal.app",   // 华为/荣耀安装器（部分机型）
            "com.android.settings",              // 系统设置
            "com.android.documentsui",           // 文件选择器
            "com.android.providers.downloads",   // 下载管理器
            "com.android.providers.media",       // 媒体提供器
        )
    }
}

/** 便捷访问应用单例。 */
val Context.eldershell: ElderShellApp
    get() = applicationContext as ElderShellApp
