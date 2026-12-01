package com.eldershell.app.ui

import android.content.Intent
import android.os.Bundle
import androidx.lifecycle.lifecycleScope
import com.eldershell.app.ElderShellApp
import com.eldershell.app.ai.CloudAssistantService
import com.eldershell.app.databinding.ActivityAssistantBinding
import com.eldershell.core.domain.AssistantAction
import com.eldershell.core.domain.IntentType
import com.eldershell.core.domain.SpeechPriority
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * AI 助手（文字输入）：
 * 1. 本地即时回答：时间 / 日期 / 问候 / 帮助——不联网也能用；
 * 2. 否则走云端 DeepSeek（无 key 时降级本地关键词）；
 * 3. 本机动作直接打开对应页面执行，而不是只复述。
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
        // 1. 本地即时回答（不依赖联网/云端，保证有用）
        val quick = localQuickAnswer(text)
        if (quick != null) {
            show(quick)
            return
        }

        // 2. 云端 / 关键词兜底
        binding.aiStatus.text = "正在想……"
        lifecycleScope.launch {
            val action = cloud.understand(text)
            if (action == null) {
                val err = cloud.lastError
                binding.aiStatus.text = if (err != null) {
                    "AI 服务出错：$err"
                } else {
                    "这个我还不会。您可以问我：打电话、看消息、设吃药提醒、找软件，或直接问时间、日期。"
                }
                ElderShellApp.app.speechManager.enqueue("没听懂，请再说一遍", SpeechPriority.AI_ANSWER)
                return@launch
            }
            when (action.type) {
                IntentType.ANSWER -> show(action.answerText ?: "好的")
                IntentType.LOCAL_ACTION -> executeLocalAction(action)
                IntentType.OUTGOING_ACTION -> {
                    val video = action.action.contains("视频")
                    startActivity(Intent(this@AssistantActivity, CallActivity::class.java).putExtra("video", video))
                }
            }
        }
    }

    /** 本地即时回答：问候、帮助、时间、日期。 */
    private fun localQuickAnswer(text: String): String? {
        val t = text.trim()
        val lower = t.lowercase()
        return when {
            lower.contains("几点") || lower.contains("时间") ->
                "现在是 " + SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
            lower.contains("日期") || lower.contains("几号") || lower.contains("星期") ->
                "今天是 " + SimpleDateFormat("M月d日 · EEEE", Locale.CHINA).format(Date())
            lower.contains("你好") || lower.contains("您好") ||
                t in setOf("早上好", "中午好", "下午好", "晚上好", "在吗", "嗨") ->
                "您好呀！我是小安。可以帮您打电话、看消息、设吃药提醒，也可以直接问我时间或日期。"
            lower.contains("帮助") || lower.contains("你会什么") || lower.contains("能做什么") || lower.contains("怎么用") ->
                "我可以帮您：打电话、视频通话、看消息、设吃药提醒、找软件、调字号。您想做什么？"
            else -> null
        }
    }

    /** 执行本机动作：直接打开对应页面，而不是只复述确认。 */
    private fun executeLocalAction(action: AssistantAction) {
        val target: Class<*>? = when (action.action) {
            "设吃药提醒" -> MedicationActivity::class.java
            "找软件" -> AllAppsActivity::class.java
            "看消息" -> MessageActivity::class.java
            "设置" -> SettingsActivity::class.java
            else -> null
        }
        if (target != null) {
            startActivity(Intent(this, target))
        } else {
            val msg = "我理解您想${action.action}${action.target?.let { "，对象是$it" } ?: ""}。"
            show(msg)
        }
    }

    private fun show(text: String) {
        binding.aiStatus.text = text
        ElderShellApp.app.speechManager.enqueue(text, SpeechPriority.AI_ANSWER)
    }
}
