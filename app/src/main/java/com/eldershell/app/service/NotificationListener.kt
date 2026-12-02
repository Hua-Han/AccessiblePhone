package com.eldershell.app.service

import android.app.Notification
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.eldershell.app.ElderShellApp
import com.eldershell.core.domain.MessageDeduper
import com.eldershell.core.domain.MessageEntry
import com.eldershell.core.domain.SpeechPriority
import kotlinx.coroutines.launch

/**
 * 通知监听服务：抓取聊天/短信通知，去重后存入 DataStore 并语音播报。
 *
 * 判定不再只看包名。名单里的直通；名单外但「长得像消息」的也收：
 * 带 MessagingStyle、category 是 message/email 的。这样换了微信版本、
 * 或者用别的聊天软件，也不至于一条都收不到。
 *
 * 内容提取顺序（很多消息只填后面几种，只读 android.text 会漏）：
 * MessagingStyle 的 android.messages → bigText → textLines → text。
 *
 * 另有一处必须守住：标题和正文都取不到时**直接忽略，不写去重器**。
 * 以前会记一条空消息并把 sender+空内容写进去重器，
 * 结果同一来源 5 分钟内的真实消息全被当成重复丢掉，看起来就是「功能没了」。
 */
class NotificationListener : NotificationListenerService() {

    private val deduper = MessageDeduper()

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn ?: return
        val pkg = notification.packageName
        if (pkg == packageName) return

        val n = notification.notification ?: return
        val extras = n.extras ?: return

        val relevant = looksLikeMessage(pkg, n, extras)
        // 不管支不支持都记一笔：消息页据此告诉长辈「到底有没有收到通知」
        recordSeen(pkg, relevant)
        if (!relevant) return

        val title = firstNonBlank(
            extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE),
            extras.getCharSequence(Notification.EXTRA_TITLE),
            extras.getCharSequence(Notification.EXTRA_TITLE_BIG),
        )
        val body = extractBody(extras)

        // 什么都取不到：不是一条能念的消息，直接跳过（关键：不要占去重键）
        if (title.isBlank() && body.isBlank()) return

        val sender = title.ifBlank { appName(pkg) }
        val now = System.currentTimeMillis()
        if (!deduper.shouldProcess("$pkg|$sender", body, now)) return

        val hasContent = body.isNotBlank()
        val entry = MessageEntry(
            id = now,
            ts = now,
            app = pkg,
            sender = sender,
            text = body.takeIf { hasContent },
            hasContent = hasContent,
            read = false,
        )

        ElderShellApp.app.applicationScope.launch {
            ElderShellApp.app.messageRepository.add(entry)
        }

        val speak = if (hasContent) "$sender 发来消息：$body" else "$sender 发来一条新消息"
        // 系统级播报，不挂页面归属：长辈在哪个页面都该听见
        ElderShellApp.app.speechManager.enqueue(
            speak,
            SpeechPriority.NEW_MESSAGE,
            dedupeKey = "$pkg|$sender|$body",
        )
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {}

    /** 这条通知值不值得当成消息处理。 */
    private fun looksLikeMessage(pkg: String, n: Notification, extras: Bundle): Boolean {
        if (pkg in SUPPORTED_PACKAGES) return true
        if (isDebuggableBuild() && pkg in DEBUG_PACKAGES) return true
        if (pkg in IGNORED_PACKAGES) return false

        // 语义判断：不依赖包名，聊天类通知通常有这些特征
        if (n.category == Notification.CATEGORY_MESSAGE) return true
        if (n.category == Notification.CATEGORY_EMAIL) return true
        if (extras.containsKey(Notification.EXTRA_MESSAGES)) return true
        val template = runCatching { extras.getString(Notification.EXTRA_TEMPLATE) }.getOrNull()
        if (template?.contains("MessagingStyle") == true) return true

        return false
    }

    /** 按可靠性依次取正文。 */
    private fun extractBody(extras: Bundle): String {
        // 1. MessagingStyle：Bundle[] 里最后一条是最新一句
        runCatching {
            val arr = extras.getParcelableArray(Notification.EXTRA_MESSAGES)
            val last = arr?.lastOrNull() as? Bundle
            val text = last?.getCharSequence("text")?.toString()?.trim().orEmpty()
            val who = last?.getString("sender")?.trim().orEmpty()
            if (text.isNotBlank()) {
                // 群聊里带上发言人，否则长辈不知道是谁说的
                return if (who.isNotBlank()) "$who：$text" else text
            }
        }

        // 2. 长文本
        extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()
            ?.takeIf { it.isNotBlank() }?.let { return it }

        // 3. 多行
        runCatching {
            val lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            val joined = lines?.mapNotNull { it?.toString()?.trim() }
                ?.filter { it.isNotEmpty() }
                ?.joinToString("\n")
                .orEmpty()
            if (joined.isNotBlank()) return joined
        }

        // 4. 普通正文
        return extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
    }

    private fun firstNonBlank(vararg values: CharSequence?): String =
        values.firstNotNullOfOrNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }.orEmpty()

    /** 记下最近一次收到的通知，供消息页做自检提示。 */
    private fun recordSeen(pkg: String, relevant: Boolean) {
        runCatching {
            getSharedPreferences(PREFS_DIAG, Context.MODE_PRIVATE).edit()
                .putString(KEY_LAST_PKG, pkg)
                .putLong(KEY_LAST_TS, System.currentTimeMillis())
                .putBoolean(KEY_LAST_RELEVANT, relevant)
                .apply()
        }
    }

    /** debug 包放行 shell 通知，方便用 adb 验证整条链路，正式包不会。 */
    private fun isDebuggableBuild(): Boolean =
        (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    private fun appName(pkg: String): String = when (pkg) {
        "com.tencent.mm" -> "微信"
        "com.tencent.wework" -> "企业微信"
        "com.tencent.mobileqq" -> "QQ"
        "com.android.mms" -> "短信"
        "com.google.android.apps.messaging" -> "短信"
        "com.android.contacts" -> "通讯录"
        "com.android.shell" -> "测试通知"
        else -> "消息"
    }

    companion object {
        /** 真正常用的聊天/短信来源。 */
        private val SUPPORTED_PACKAGES = setOf(
            "com.tencent.mm",                       // 微信
            "com.tencent.wework",                   // 企业微信
            "com.tencent.mobileqq",                 // QQ
            "com.android.mms",                      // 短信（AOSP）
            "com.google.android.apps.messaging",    // 短信（Google）
            "com.android.contacts",                 // 通讯录
        )

        /** 仅 debug 包生效，用于开发期验证。 */
        private val DEBUG_PACKAGES = setOf("com.android.shell")

        /** 明确不当消息：系统界面、自家、桌面。 */
        private val IGNORED_PACKAGES = setOf(
            "com.android.systemui",
            "android",
            "com.android.launcher3",
            "com.google.android.apps.nexuslauncher",
        )

        /** 诊断用的偏好文件名与键，消息页会读。 */
        const val PREFS_DIAG = "notify_diag"
        const val KEY_LAST_PKG = "last_pkg"
        const val KEY_LAST_TS = "last_ts"
        const val KEY_LAST_RELEVANT = "last_relevant"
    }
}
