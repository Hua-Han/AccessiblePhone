package com.eldershell.app.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.eldershell.app.databinding.ActivityCallBinding
import com.eldershell.core.domain.Contact
import com.eldershell.core.domain.ContactList

/**
 * 照片拨号 + 一键视频（设计文档 P04/P05）。
 *
 * 联系人按「紧急优先 + 排序权重」排列，大照片 + 大名字，
 * 点照片直接拨号；提供「视频通话」切换。
 */
class CallActivity : AppCompatActivity() {

    private lateinit var binding: ActivityCallBinding
    private var videoMode = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCallBinding.inflate(layoutInflater)
        setContentView(binding.root)

        videoMode = intent.getBooleanExtra("video", false)
        binding.callTitle.text = if (videoMode) "和谁视频？" else "给谁打电话？"

        // 加载联系人（V1 从本机录入的联系人读取，这里用占位 + 系统通讯录）
        renderContacts()
    }

    private fun renderContacts() {
        // V1 先读取系统通讯录作为联系人来源（后续接入本机录入的照片联系人）
        val contacts = loadContacts()
        val sorted = ContactList.sorted(contacts)

        // 简化实现：展示前几个紧急联系人；完整列表用 RecyclerView（后续里程碑）
        binding.callHint.text = buildString {
            append("点照片就能打电话。\n\n")
            sorted.take(5).forEach { c ->
                append("${if (c.isEmergency) "★ " else ""}${c.name}\n")
            }
            if (sorted.isEmpty()) append("还没有联系人，请先点「设置」录入。")
        }
    }

    private fun loadContacts(): List<Contact> {
        // V1 占位：返回空，提示去设置录入；真机接入在后续里程碑完成
        return emptyList()
    }

    private fun dial(number: String) {
        val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:$number"))
        startActivity(intent)
    }
}
