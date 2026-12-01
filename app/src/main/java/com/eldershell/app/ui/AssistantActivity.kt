package com.eldershell.app.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.lifecycle.lifecycleScope
import com.eldershell.app.ElderShellApp
import com.eldershell.app.ai.CloudAssistantService
import com.eldershell.app.databinding.ActivityAssistantBinding
import com.eldershell.app.perm.PermissionManager
import com.eldershell.core.domain.IntentType
import com.eldershell.core.domain.SpeechPriority
import kotlinx.coroutines.launch

/**
 * AI 语音助手：按住说话 → 系统语音识别 → 意图解析 → 大字显示 + TTS 播报 / 跳到对应页。
 * 云端大模型接入点后续补齐，当前先用本地关键词兜底保证流程可跑。
 */
class AssistantActivity : BaseActivity() {

    private lateinit var binding: ActivityAssistantBinding
    private val cloud by lazy { CloudAssistantService(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAssistantBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.aiTalkButton.setOnClickListener { onTalk() }
        binding.aiBack.setOnClickListener { finish() }
    }

    private fun onTalk() {
        if (!PermissionManager.has(this, Manifest.permission.RECORD_AUDIO)) {
            PermissionManager.request(this, PermissionManager.RECORD_AUDIO, REQ_AUDIO)
            return
        }
        startListening()
    }

    @Suppress("DEPRECATION")
    private fun startListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            binding.aiStatus.text = "这个手机暂时不能语音。"
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "请说出您想做什么")
        }
        binding.aiStatus.text = "请说话……"
        startActivityForResult(intent, REQ_RECOG)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_RECOG && resultCode == Activity.RESULT_OK) {
            val text = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!text.isNullOrBlank()) handleText(text)
        }
    }

    private fun handleText(text: String) {
        binding.aiStatus.text = "正在想……"
        lifecycleScope.launch {
            val action = cloud.understand(text)
            if (action == null) {
                binding.aiStatus.text = "没听清，请再说一遍。"
                ElderShellApp.app.speechManager.enqueue("没听清，请再说一遍", SpeechPriority.AI_ANSWER)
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

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_AUDIO && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            startListening()
        }
    }

    companion object {
        private const val REQ_AUDIO = 3001
        private const val REQ_RECOG = 3002
    }
}
