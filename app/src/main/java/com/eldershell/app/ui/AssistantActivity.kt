package com.eldershell.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.eldershell.app.ai.CloudAssistantService
import com.eldershell.app.databinding.ActivityAssistantBinding
import com.eldershell.core.domain.IntentType
import kotlinx.coroutines.launch

/**
 * AI 语音助手（设计文档 P07 / F3 / G6）。
 *
 * 按住大按钮说话 → 系统语音转写 → 云端大模型理解（意图 + 闲聊）→ 三类处理：
 * - 纯问答：大字显示 + 语音念；
 * - 本机动作：先复述确认再执行；
 * - 对外动作：跳到确认屏让长辈按最后一下。
 *
 * 云端（腾讯混元）不可用（无 Key/断网/失败）时自动降级到本地关键词兜底。
 */
class AssistantActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAssistantBinding
    private lateinit var cloudService: CloudAssistantService
    private var recognizer: SpeechRecognizer? = null
    private var isListening = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAssistantBinding.inflate(layoutInflater)
        setContentView(binding.root)
        cloudService = CloudAssistantService(this)

        binding.aiTalkButton.setOnClickListener { startListening() }
        binding.aiBack.setOnClickListener { finish() }
    }

    /** 启动系统语音识别，边听边把中间结果显示出来。 */
    private fun startListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            binding.aiStatus.text = "这个手机暂时不能语音，\n请在设置里换一台支持语音的设备。"
            return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 100)
            return
        }

        if (isListening) return
        isListening = true
        binding.aiStatus.text = "请说话，我在听……"

        recognizer = SpeechRecognizer.createSpeechRecognizer(this)
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {
                binding.aiStatus.text = "在听了，请说……"
            }
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                binding.aiStatus.text = "正在听您的话……"
            }
            override fun onError(error: Int) {
                isListening = false
                binding.aiStatus.text = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                        "没听清，请按住按钮再说一遍。"
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                        "没有麦克风权限，请在系统设置里打开。"
                    else -> "语音识别出错了，请再试一次。"
                }
            }
            override fun onResults(results: Bundle?) {
                isListening = false
                val text = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                if (text.isNullOrBlank()) {
                    binding.aiStatus.text = "没听清，请再说一遍。"
                } else {
                    handleText(text)
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                if (!partial.isNullOrBlank()) {
                    binding.aiStatus.text = "「$partial」\n（还在听……）"
                }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        recognizer?.startListening(intent)
    }

    /** 拿到转写文本后，交给云端理解（失败降级本地）。 */
    private fun handleText(text: String) {
        binding.aiStatus.text = "正在想，稍等一下……"
        lifecycleScope.launch {
            val action = try {
                cloudService.understand(text)
            } catch (e: Exception) {
                null
            }
            if (action == null) {
                binding.aiStatus.text = "没听清，请再说一遍。"
                return@launch
            }
            renderAction(action)
        }
    }

    /** 根据意图类型渲染结果（与本地兜底共用）。 */
    private fun renderAction(action: com.eldershell.core.domain.AssistantAction) {
        when (action.type) {
            IntentType.ANSWER -> binding.aiStatus.text =
                action.answerText ?: "好的。"
            IntentType.LOCAL_ACTION -> binding.aiStatus.text =
                "我理解您想${action.action}" +
                    (action.target?.let { "，对象是$it" } ?: "") +
                    (action.timeText?.let { "，时间$it" } ?: "") +
                    (action.medication?.let { "，药是$it" } ?: "") +
                    "，对吗？"
            IntentType.OUTGOING_ACTION -> binding.aiStatus.text =
                "好的，帮您${action.action}" +
                    (action.target?.let { "给$it" } ?: "") +
                    "，请点一下确认。"
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 100) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startListening()
            } else {
                binding.aiStatus.text = "没有麦克风权限，请到系统设置里打开。"
            }
        }
    }

    override fun onDestroy() {
        recognizer?.destroy()
        recognizer = null
        super.onDestroy()
    }
}
