package com.eldershell.app.service

import android.app.Notification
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
 * 通知监听服务：抓取微信/短信通知，去重后存入 DataStore 并语音播报。
 *
 * 内容提取顺序（很多消息只在后面几种里，只读 android.text 会漏掉）：
 * 1. MessagingStyle 的 android.messages（微信多聊几句、群消息常只走这个）
 * 2. android.bigText（长消息）
 * 3. android.textLines（多行）
 * 4. android.text
 *
 * 标题和正文都取不到时直接忽略，**不记录空消息**：
 * 以前会记一条「有一条新消息」并把 sender+空内容写进去重器，
 * 结果同一来源在 5 分钟内的真实消息全被当成重复丢掉——看起来就是功能没了。
 */
class NotificationListener : NotificationListenerService() {

    private val deduper = MessageDeduper()

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn ?: return
        val pkg = notification.packageName
        if (!isSupported(pkg)) return

        val n = notification.notification ?: return
        // 分组摘要只是「你有多条消息」的汇总，明细会单独来一条，念两遍没意义
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return

        val extras = n.extras ?: return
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

    private fun isSupported(pkg: String): Boolean =
        pkg in SUPPORTED_PACKAGES || (pkg in DEBUG_PACKAGES && isDebuggableBuild())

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
    }
}
