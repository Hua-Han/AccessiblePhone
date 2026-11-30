package com.eldershell.app.service

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.eldershell.app.ElderShellApp
import com.eldershell.core.domain.MessageDeduper
import com.eldershell.core.domain.MessageEntry
import com.eldershell.core.domain.SpeechPriority
import kotlinx.coroutines.launch

/**
 * 通知监听服务：抓取微信/短信通知，去重后存入 DataStore 并语音播报。
 * 不含内容的通知降级为「有一条新消息」，不猜内容。
 */
class NotificationListener : NotificationListenerService() {

    private val deduper = MessageDeduper()

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        val pkg = sbn.packageName
        if (pkg !in SUPPORTED_PACKAGES) return

        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence("android.title")?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence("android.text")?.toString()?.trim().orEmpty()

        if (!deduper.shouldProcess(title, text, System.currentTimeMillis())) return

        val hasContent = text.isNotBlank()
        val sender = title.ifBlank { appName(pkg) }
        val entry = MessageEntry(
            id = System.currentTimeMillis(),
            ts = System.currentTimeMillis(),
            app = pkg,
            sender = sender,
            text = text.takeIf { hasContent },
            hasContent = hasContent,
            read = false,
        )

        ElderShellApp.app.applicationScope.launch {
            ElderShellApp.app.messageRepository.add(entry)
        }

        val speak = if (hasContent) "$sender 发来消息：$text" else "$sender 发来一条新消息"
        ElderShellApp.app.speechManager.enqueue(speak, SpeechPriority.NEW_MESSAGE, "${sender}|${text}")
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {}

    private fun appName(pkg: String): String = when (pkg) {
        "com.tencent.mm" -> "微信"
        "com.android.mms" -> "短信"
        "com.android.contacts" -> "通讯录"
        else -> "消息"
    }

    companion object {
        private val SUPPORTED_PACKAGES = setOf(
            "com.tencent.mm",          // 微信
            "com.android.mms",          // 短信
            "com.android.contacts",     // 通讯录
        )
    }
}
