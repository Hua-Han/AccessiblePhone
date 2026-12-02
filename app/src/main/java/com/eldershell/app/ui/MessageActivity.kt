package com.eldershell.app.ui

import android.os.Bundle
import android.provider.Settings
import android.view.View
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.eldershell.app.ElderShellApp
import com.eldershell.app.databinding.ActivityMessageBinding
import com.eldershell.app.perm.PermissionManager
import com.eldershell.app.service.NotificationListener
import com.eldershell.core.domain.MessageEntry
import com.eldershell.core.domain.SpeechPriority
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 消息列表：展示通知监听抓到的消息，支持逐条「再念一遍」、删除单条、删除已读。
 */
class MessageActivity : BaseActivity() {

    private lateinit var binding: ActivityMessageBinding
    private val adapter = MessageAdapter(
        onSpeak = { speak(it) },
        onDelete = { delete(it) },
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMessageBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.messageRecycler.layoutManager = LinearLayoutManager(this)
        binding.messageRecycler.adapter = adapter
        binding.messageBack.setOnClickListener { finish() }
        binding.messageDeleteRead.setOnClickListener { deleteRead() }
        updateEmptyHint()

        // 打开消息页即视为已读，首页「有新消息」横幅随之消失
        ElderShellApp.app.applicationScope.launch {
            ElderShellApp.app.messageRepository.markAllRead()
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                ElderShellApp.app.messageRepository.messages().collect { list ->
                    adapter.submit(list)
                    binding.messageEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
                    updateEmptyHint()
                }
            }
        }
    }

    /**
     * 空页面要说清「为什么是空的」。
     *
     * 长辈发现微信来消息却没反应时，光看「暂时没有新消息」无法判断是没配好还是坏了。
     * 这里分三种情况给能照着做的提示：
     * 1. 通知使用权没开 → 点这里去开；
     * 2. 开了一直没收到任何通知 → 多半是系统把它杀了，去开自启动；
     * 3. 收到了通知但没读出内容 → 微信里把「通知显示消息详情」打开。
     */
    private fun updateEmptyHint() {
        if (!hasNotificationAccess()) {
            binding.messageEmpty.text =
                "消息朗读还没开启。\n点这里，允许「安心桌面」读取通知，\n有人发微信我才能念给您听。"
            binding.messageEmpty.setOnClickListener {
                PermissionManager.openNotificationListenerSettings(this)
            }
            return
        }

        binding.messageEmpty.setOnClickListener(null)

        val prefs = getSharedPreferences(NotificationListener.PREFS_DIAG, MODE_PRIVATE)
        val lastTs = prefs.getLong(NotificationListener.KEY_LAST_TS, 0L)
        val lastPkg = prefs.getString(NotificationListener.KEY_LAST_PKG, null)
        val lastRelevant = prefs.getBoolean(NotificationListener.KEY_LAST_RELEVANT, false)

        binding.messageEmpty.text = when {
            lastTs <= 0L ->
                "还没收到过任何通知。\n如果微信来消息了这里也没动静，\n请到手机设置里允许「安心桌面」自启动、\n后台运行，别让它被系统清掉。"

            lastRelevant ->
                "刚收到一条通知（${pkgLabel(lastPkg)}，${hintTime(lastTs)}），\n但没读出内容。\n" +
                    "在微信「我 - 设置 - 消息通知」里\n把「通知显示消息详情」打开就好了。"

            else ->
                "最近收到过通知（${pkgLabel(lastPkg)}，${hintTime(lastTs)}），\n但它不是聊天消息，所以没记下来。"
        }
    }

    private fun pkgLabel(pkg: String?): String = when (pkg) {
        "com.tencent.mm" -> "微信"
        "com.tencent.wework" -> "企业微信"
        "com.tencent.mobileqq" -> "QQ"
        null -> "未知应用"
        else -> pkg
    }

    private fun hintTime(ts: Long): String =
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ts))

    private fun hasNotificationAccess(): Boolean {
        val enabled = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
            ?: return false
        return enabled.split(':').any { it.contains(packageName) }
    }

    private fun speak(m: MessageEntry) {
        val text = if (m.hasContent) "${m.sender}发来消息：${m.text}" else "${m.sender}发来一条新消息"
        ElderShellApp.app.speechManager.enqueue(
            text,
            SpeechPriority.NEW_MESSAGE,
            owner = speechOwner,
        )
    }

    private fun delete(m: MessageEntry) {
        ElderShellApp.app.applicationScope.launch { ElderShellApp.app.messageRepository.delete(m.id) }
    }

    private fun deleteRead() {
        ElderShellApp.app.applicationScope.launch { ElderShellApp.app.messageRepository.deleteRead() }
    }
}
