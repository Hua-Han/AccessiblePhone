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
import com.eldershell.core.domain.MessageEntry
import com.eldershell.core.domain.SpeechPriority
import kotlinx.coroutines.launch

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
        setupEmptyHint()

        // 打开消息页即视为已读，首页「有新消息」横幅随之消失
        ElderShellApp.app.applicationScope.launch {
            ElderShellApp.app.messageRepository.markAllRead()
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                ElderShellApp.app.messageRepository.messages().collect { list ->
                    adapter.submit(list)
                    binding.messageEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
                }
            }
        }
    }

    /**
     * 没开通知使用权时，空页面不能只说「没有新消息」——
     * 长辈会以为功能坏了。这里改成能点去开启的说明。
     */
    private fun setupEmptyHint() {
        if (hasNotificationAccess()) return
        binding.messageEmpty.text =
            "消息朗读还没开启。\n点这里，允许「安心桌面」读取通知，\n有人发微信我才能念给您听。"
        binding.messageEmpty.setOnClickListener {
            PermissionManager.openNotificationListenerSettings(this)
        }
    }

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
