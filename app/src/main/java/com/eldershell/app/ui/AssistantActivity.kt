package com.eldershell.app.ui

import android.content.Intent
import android.os.Bundle
import androidx.lifecycle.lifecycleScope
import com.eldershell.app.ElderShellApp
import com.eldershell.app.ai.CloudAssistantService
import com.eldershell.app.databinding.ActivityAssistantBinding
import com.eldershell.core.domain.IntentType
import com.eldershell.core.domain.SpeechPriority
import kotlinx.coroutines.launch

/**
 * AI 助手：文字输入 → 云端混元大模型理解（无 key 时本地关键词兜底）
 * → 大字显示 + TTS 播报 / 跳到对应页。
 * 不再依赖 Google 语音识别（国产机/模拟器上不可用）。
 */
class AssistantActivity : BaseActivity() {

    private lateinit var binding: ActivityAssistantBinding
    private val cloud by lazy { CloudAssistantService(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAssistantBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.aiAsk.setOnClickListener { ask() }
        binding.aiBack.setOnClickListener { finish() }
    }

    private fun ask() {
        val text = binding.aiInput.text?.toString()?.trim().orEmpty()
        if (text.isEmpty()) {
            binding.aiStatus.text = "请先输入想问的问题。"
            return
        }
        binding.aiInput.text?.clear()
        handleText(text)
    }

    private fun handleText(text: String) {
        binding.aiStatus.text = "正在想……"
        lifecycleScope.launch {
            val action = cloud.understand(text)
            if (action == null) {
                val err = cloud.lastError
                binding.aiStatus.text = if (err != null) {
                    "AI 服务出错：$err"
                } else {
                    "没听懂，请换个说法，或到「设置」里填写 API Key。"
                }
                ElderShellApp.app.speechManager.enqueue("没听懂，请再说一遍", SpeechPriority.AI_ANSWER)
                return@launch
            }
            when (action.type) {
                IntentType.ANSWER -> {
                    val ans = action.answerText ?: "好的"
                    binding.aiStatus.text = ans
                    ElderShellApp.app.speechManager.enqueue(ans, SpeechPriority.AI_ANSWER)
                }
                IntentType.LOCAL_ACTION -> {
                    val msg = "我理解您想${action.action}${action.target?.let { "，对象是$it" } ?: ""}，对吗？"
                    binding.aiStatus.text = msg
                    ElderShellApp.app.speechManager.enqueue(msg, SpeechPriority.AI_ANSWER)
                }
                IntentType.OUTGOING_ACTION -> {
                    val video = action.action.contains("视频")
                    startActivity(Intent(this@AssistantActivity, CallActivity::class.java).putExtra("video", video))
                }
            }
        }
    }
}
