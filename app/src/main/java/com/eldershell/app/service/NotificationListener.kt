package com.eldershell.app.service

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.eldershell.core.domain.MessageDeduper

/**
 * 通知监听服务（设计文档 F5）。
 *
 * 抓取微信/短信通知的文字与发送人，去重后存入消息列表并语音播报。
 * 不含内容的通知降级为「有一条新消息」，不猜内容。
 */
class NotificationListener : NotificationListenerService() {

    private val deduper = MessageDeduper()

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        val pkg = sbn.packageName

        // V1 先处理微信与短信
        if (pkg !in SUPPORTED_PACKAGES) return

        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence("android.title")?.toString() ?: ""
        val text = extras.getCharSequence("android.text")?.toString() ?: ""

        // 去重（5 分钟内同一条只处理一次）
        if (!deduper.shouldProcess(title, text, System.currentTimeMillis())) return

        // 存入消息（V1 用内存/后续接 Room）；这里至少保证去重与降级逻辑
        val content = if (text.isBlank()) {
            "有一条新消息"
        } else {
            "$title：$text"
        }
        // 语音播报与首页提示由队列/通知栏处理；V1 先记录日志级别
        android.util.Log.d("NotificationListener", "新消息: $content")
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {}

    companion object {
        private val SUPPORTED_PACKAGES = setOf(
            "com.tencent.mm",          // 微信
            "com.android.mms",          // 短信
            "com.android.contacts",     // 通讯录
        )
    }
}
