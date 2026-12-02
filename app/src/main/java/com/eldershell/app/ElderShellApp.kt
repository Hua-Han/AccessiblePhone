package com.eldershell.app

import android.app.Application
import android.content.Context
import android.os.Handler
import android.os.Looper
import com.eldershell.app.data.ContactRepository
import com.eldershell.app.data.MedicationRepository
import com.eldershell.app.data.MessageRepository
import com.eldershell.app.data.SettingsRepository
import com.eldershell.app.tts.SpeechManager
import com.eldershell.core.domain.Conversation
import com.eldershell.core.domain.FontScale
import com.eldershell.core.domain.InterceptEngine
import com.eldershell.core.domain.OverlayDispatcher
import com.eldershell.core.domain.SpeechQueue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking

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

        // 字号要在 attachBaseContext 里同步拿到，所以这里必须阻塞一次。
        // 但只读一次：以前分成两次 runBlocking，等于把 DataStore 首次解析做了两遍，
        // 系统拉起 NotificationListener 这类服务时会一起等，冷启动容易拖成 ANR。
        val snapshot = runCatching {
            runBlocking { settingsRepository.startupSnapshot() }
        }.getOrNull()
        fontScaleValue = snapshot?.fontScale?.value ?: FontScale.DEFAULT.value
        exitLockEnabled = snapshot?.exitLock ?: true

        // 预热语音引擎：TTS 绑定是异步且耗时的，放到消息队列尾部，
        // 不占用应用/服务启动的时间预算（否则通知监听服务会被判超时）。
        Handler(Looper.getMainLooper()).post { speechManager }
    }

    /** 应用级协程作用域（IO），用于不随页面销毁的持久化写操作。 */
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** 全局字号档位缓存（BaseActivity 在 attachBaseContext 同步读取）。 */
    @Volatile
    var fontScaleValue: Float = FontScale.DEFAULT.value

    /** 防退出锁开关缓存（无障碍服务同步读取）。 */
    @Volatile
    var exitLockEnabled: Boolean = true

    /** 防退出锁临时暂停（用户主动退出后暂停自动拉回，直到重新进入桌面）。 */
    @Volatile
    var exitLockPaused: Boolean = false

    /** 全局拦截引擎（单例）。 */
    val interceptEngine: InterceptEngine by lazy {
        InterceptEngine(systemTrustedSources = SYSTEM_TRUSTED_SOURCES)
    }

    /** 全局浮层调度器（保证屏幕上同时最多一个全屏浮层）。 */
    val overlayDispatcher: OverlayDispatcher by lazy { OverlayDispatcher() }

    /** 全局语音队列（单一队列、按优先级）。 */
    val speechQueue: SpeechQueue by lazy { SpeechQueue() }

    /** 设置仓库（DataStore）。 */
    val settingsRepository: SettingsRepository by lazy { SettingsRepository(this) }

    /** 联系人仓库（DataStore + JSON）。 */
    val contactRepository: ContactRepository by lazy { ContactRepository(this) }

    /** 用药提醒仓库（DataStore + JSON）。 */
    val medicationRepository: MedicationRepository by lazy { MedicationRepository(this) }

    /** 消息仓库（DataStore + JSON）。 */
    val messageRepository: MessageRepository by lazy { MessageRepository(this) }

    /** 统一语音播报（TTS）。 */
    val speechManager: SpeechManager by lazy { SpeechManager(this) }

    /**
     * AI 助手的会话上下文（内存态，进程结束即清空）。
     *
     * 放在应用级而不是 Activity 级：长辈从首页进「问 AI」、回桌面、再进来，
     * 都应该还接着刚才的话说，而不是从零开始。
     * 刻意不落盘——这些是身体、家里的事，没有留到下次启动的必要。
     */
    val chatSession: Conversation by lazy { Conversation() }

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
