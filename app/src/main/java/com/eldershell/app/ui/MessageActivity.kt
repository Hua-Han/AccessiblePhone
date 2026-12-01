package com.eldershell.app.ui

import android.os.Bundle
import android.view.View
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.eldershell.app.ElderShellApp
import com.eldershell.app.databinding.ActivityMessageBinding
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

    private fun speak(m: MessageEntry) {
        val text = if (m.hasContent) "${m.sender}发来消息：${m.text}" else "${m.sender}发来一条新消息"
        ElderShellApp.app.speechManager.enqueue(text, SpeechPriority.NEW_MESSAGE)
    }

    private fun delete(m: MessageEntry) {
        ElderShellApp.app.applicationScope.launch { ElderShellApp.app.messageRepository.delete(m.id) }
    }

    private fun deleteRead() {
        ElderShellApp.app.applicationScope.launch { ElderShellApp.app.messageRepository.deleteRead() }
    }
}
