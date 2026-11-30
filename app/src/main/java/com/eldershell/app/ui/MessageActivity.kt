package com.eldershell.app.ui

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.eldershell.app.databinding.ActivityMessageBinding
import com.eldershell.core.domain.MessageDeduper
import com.eldershell.core.domain.MessageEntry

/**
 * 消息列表（设计文档 P06）。
 *
 * 展示通知监听抓到的微信/短信消息，支持「一条一条念」「再念一遍」。
 * 不含内容的通知降级为「有一条新消息」，不猜内容。
 */
class MessageActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMessageBinding
    private val deduper = MessageDeduper()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMessageBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // V1 占位：从消息存储读取；后续里程碑接入 Room
        binding.messageList.text = "暂时没有新消息。\n\n有人发消息时，这里会显示并念给您听。"
    }
}
