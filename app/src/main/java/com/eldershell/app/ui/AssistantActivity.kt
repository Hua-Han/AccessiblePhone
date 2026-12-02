package com.eldershell.app.ui

import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.eldershell.app.ElderShellApp
import com.eldershell.app.R
import com.eldershell.app.ai.CloudAssistantService
import com.eldershell.app.databinding.ActivityAssistantBinding
import com.eldershell.core.domain.AssistantAction
import com.eldershell.core.domain.DeepSeekPromptBuilder
import com.eldershell.core.domain.IntentType
import com.eldershell.core.domain.Medication
import com.eldershell.core.domain.MedicationQa
import com.eldershell.core.domain.SpeechPriority
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * AI 助手（文字输入 + 聊天气泡）。
 *
 * 会话上下文放在 Application 上，退出页面再进来还接得上；每轮问答都写进
 * [ElderShellApp.app.chatSession]，下次提问把上文一起发给模型。
 * 界面用聊天气泡：用户靠右（蓝）、小安靠左（白），往下滑能翻看全部记录。
 */
class AssistantActivity : BaseActivity() {

    private lateinit var binding: ActivityAssistantBinding
    private val cloud by lazy { CloudAssistantService(this) }

    /** 会话上下文放在 Application 上，退出页面再进来还接得上。 */
    private val session by lazy { ElderShellApp.app.chatSession }

    /** 等模型时在记录末尾临时挂一行「正在想」，不写进 session。 */
    private var pendingNote: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAssistantBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.aiAsk.setOnClickListener { ask() }
        binding.aiBack.setOnClickListener { finish() }
        binding.aiReset.setOnClickListener { confirmReset() }
        binding.aiMic.setOnClickListener {
            Toast.makeText(this, "语音输入正在准备中，先用打字问问吧。", Toast.LENGTH_SHORT).show()
        }

        // 外部（语音识别、其他页面）可以把一句话带进来，先填好，长辈确认后再发送
        intent.getStringExtra(EXTRA_QUERY)?.takeIf { it.isNotBlank() }?.let { q ->
            binding.aiInput.setText(q)
            binding.aiInput.setSelection(q.length)
        }

        // 页面被重建（旋屏、回收后再进）也把刚才的对话恢复出来。
        renderTranscript(scrollToNewest = true)
    }

    private fun ask() {
        val text = binding.aiInput.text?.toString()?.trim().orEmpty()
        if (text.isEmpty()) {
            Toast.makeText(this, "请先说一下您想问什么。", Toast.LENGTH_SHORT).show()
            return
        }
        binding.aiInput.text?.clear()
        handleText(text)
    }

    private fun handleText(text: String) {
        // 开新一问：先把上一轮还在念的回答打断，别新旧两段叠在一起念
        ElderShellApp.app.speechManager.stopOwner(speechOwner)

        // 1. 本地即时回答（不依赖联网/云端）
        val quick = localQuickAnswer(text)
        if (quick != null) {
            appendTurn(text, quick, speak = true)
            return
        }

        // 2. 云端：带上刚才那几轮，模型才知道「它」指的是什么
        pendingNote = "正在想……"
        renderTranscript(scrollToNewest = true)
        lifecycleScope.launch {
            // 本机吃药提醒：既是发给模型的事实，也是没网时的本地答案
            val meds = withContext(Dispatchers.IO) {
                runCatching { ElderShellApp.app.medicationRepository.medications().first() }
                    .getOrDefault(emptyList())
            }
            val medContext = DeepSeekPromptBuilder.medicationContext(meds)
            val hasKey = cloud.hasApiKey()

            // 没有 API Key 时，吃药提醒这类纯本机事实也能答，不必联网
            val localMed = if (hasKey) null else localMedicationAnswer(text, meds)
            if (localMed != null) {
                pendingNote = null
                appendTurn(text, localMed, speak = true)
                return@launch
            }

            val action = cloud.understand(text, session.history(), medContext)
            pendingNote = null

            if (action == null) {
                val err = cloud.lastError
                val msg = when {
                    !hasKey -> "这个问题要联网才能答上来。请您让家里人帮忙，在「设置」里填一下 AI 密钥，我就能慢慢给您讲了。"
                    err != null -> "AI 服务出了点问题：$err"
                    else -> "这句话我没听明白。您可以说得再具体一点，比如「降压药一天吃几次」。"
                }
                appendTurn(text, msg, speak = true)
                return@launch
            }

            when (action.type) {
                IntentType.ANSWER -> appendTurn(text, action.answerText ?: "好的", speak = true)

                IntentType.LOCAL_ACTION -> {
                    appendTurn(text, actionNote(action), speak = false)
                    executeLocalAction(action)
                }

                IntentType.OUTGOING_ACTION -> {
                    appendTurn(text, "好，这就带您去联系人页面。", speak = false)
                    val video = action.action.contains("视频")
                    startActivity(
                        Intent(this@AssistantActivity, CallActivity::class.java).putExtra("video", video)
                    )
                }
            }
        }
    }

    // ---------------------------------------------------------------- 记录与渲染

    /** 记一轮问答，重绘气泡，并只朗读这次新回答（不重念全部）。 */
    private fun appendTurn(userText: String, answerText: String, speak: Boolean) {
        session.append(userText, answerText)
        renderTranscript(scrollToNewest = true)
        if (speak) {
            // 挂上本页归属：离开「问 AI」时这段朗读会跟着停
            ElderShellApp.app.speechManager.enqueue(
                answerText,
                SpeechPriority.AI_ANSWER,
                owner = speechOwner,
            )
        }
    }

    /** 把整段会话铺成聊天气泡：用户靠右（蓝）、小安靠左（白）。 */
    private fun renderTranscript(scrollToNewest: Boolean = false) {
        val turns = session.history()
        binding.aiReset.visibility = if (turns.isEmpty()) View.INVISIBLE else View.VISIBLE

        val container = binding.aiChatContainer
        container.removeAllViews()

        if (turns.isEmpty() && pendingNote == null) {
            container.addView(makeBubble(GREETING, isUser = false))
            binding.aiScroll.post { binding.aiScroll.scrollTo(0, 0) }
            return
        }

        turns.forEach { turn ->
            container.addView(makeBubble(turn.userText, isUser = true))
            container.addView(makeBubble(turn.assistantText, isUser = false))
        }
        pendingNote?.let { note -> container.addView(makeBubble(note, isUser = false)) }

        if (scrollToNewest) {
            binding.aiScroll.post { binding.aiScroll.fullScroll(View.FOCUS_DOWN) }
        }
    }

    /** 造一个气泡 TextView：用户右蓝、小安左白。 */
    private fun makeBubble(text: String, isUser: Boolean): TextView {
        val tv = TextView(this)
        tv.text = text
        tv.textSize = 20f
        tv.setTextColor(ContextCompat.getColor(this, if (isUser) R.color.paper else R.color.ink))
        tv.setPadding(dp(14), dp(10), dp(14), dp(10))
        tv.background = ContextCompat.getDrawable(
            this,
            if (isUser) R.drawable.bg_bubble_user else R.drawable.bg_bubble_ai,
        )
        tv.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply {
            gravity = if (isUser) Gravity.END else Gravity.START
            topMargin = dp(10)
            if (isUser) marginStart = dp(56) else marginEnd = dp(56)
        }
        return tv
    }

    // ---------------------------------------------------------------- 重新开始

    private fun confirmReset() {
        val dialog = AlertDialog.Builder(this)
            .setTitle("重新开始")
            .setMessage("刚才聊的就不留了，从头问，行吗？")
            .setPositiveButton("重新开始") { _, _ ->
                session.clear()
                pendingNote = null
                renderTranscript()
            }
            .setNegativeButton("继续聊", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.textSize = 22f
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE)?.textSize = 22f
            dialog.findViewById<TextView>(android.R.id.message)?.textSize = 20f
        }
        dialog.show()
    }

    // ---------------------------------------------------------------- 本地兜底

    /** 本地即时回答：只认「纯问时间 / 纯问日期 / 打招呼 / 问你会什么」。 */
    private fun localQuickAnswer(text: String): String? {
        val compact = text.replace("\\s+".toRegex(), "").trimEnd('？', '?', '。', '！', '!', '~', '～')

        if (TIME_ONLY.matches(compact)) return spokenNow()
        if (DATE_ONLY.matches(compact)) return spokenToday()

        val isGreeting = compact.length <= 8 &&
            (compact.contains("你好") || compact.contains("您好") ||
                compact in setOf("早上好", "中午好", "下午好", "晚上好", "在吗", "在么", "嗨", "小安"))
        if (isGreeting) {
            return "您好呀，我是小安。身体、吃药、吃喝、出门、手机怎么用、遇上骗子，您都可以问我。"
        }

        val isHelpAsk = compact == "帮助" || compact == "怎么用" || compact == "你是谁" ||
            compact.contains("你会什么") || compact.contains("你会做什么") ||
            compact.contains("你能做什么") || compact.contains("能干什么") ||
            compact.contains("能帮我什么") || compact.contains("有什么功能")
        if (isHelpAsk) {
            return "我能陪您说话，也能说清这些事：身上不舒服怎么办、药怎么吃、今天吃什么穿什么、" +
                "出门坐哪路车、手机上怎么发微信、遇上陌生电话怎么防骗。" +
                "还能帮您设吃药提醒、找软件、打电话。您直接问就行。"
        }

        return null
    }

    /**
     * 本地回答「吃药提醒」相关的问题：数据就在本机，不需要模型。
     * 判定规则在 [MedicationQa] 里，纯函数、有单测。
     */
    private fun localMedicationAnswer(text: String, meds: List<Medication>): String? =
        MedicationQa.answer(text, meds)

    private fun spokenNow(): String {
        val c = Calendar.getInstance()
        val hour = c.get(Calendar.HOUR_OF_DAY)
        val minute = c.get(Calendar.MINUTE)
        val period = when (hour) {
            in 0..4 -> "凌晨"
            in 5..7 -> "早上"
            in 8..10 -> "上午"
            in 11..12 -> "中午"
            in 13..17 -> "下午"
            in 18..22 -> "晚上"
            else -> "夜里"
        }
        val hour12 = when (val h = hour % 12) { 0 -> 12; else -> h }
        return if (minute == 0) {
            "现在是$period $hour12 点。"
        } else {
            "现在是$period $hour12 点 $minute 分。"
        }
    }

    private fun spokenToday(): String {
        val md = SimpleDateFormat("M 月 d 日", Locale.CHINA).format(Date())
        val week = SimpleDateFormat("EEEE", Locale.CHINA).format(Date())
        return "今天是$md，$week。"
    }

    // ---------------------------------------------------------------- 本机动作

    /** 本机动作写成一句人话，留在记录里，后面接着说的时候也认得。 */
    private fun actionNote(action: AssistantAction): String = when {
        action.action.contains("药") || action.action.contains("提醒") -> "好，这就带您去设吃药提醒。"
        action.action.contains("软件") || action.action.contains("应用") -> "好，这就带您去找软件。"
        action.action.contains("消息") -> "好，这就带您看消息。"
        action.action.contains("设置") -> "好，这就带您去设置。"
        else -> "好，这就帮您办「${action.action}」。"
    }

    /** 执行本机动作：直接打开对应页面，而不是只复述确认。 */
    private fun executeLocalAction(action: AssistantAction) {
        val target: Class<*>? = when {
            action.action.contains("药") || action.action.contains("提醒") -> MedicationActivity::class.java
            action.action.contains("软件") || action.action.contains("应用") -> AllAppsActivity::class.java
            action.action.contains("消息") -> MessageActivity::class.java
            action.action.contains("设置") -> SettingsActivity::class.java
            else -> null
        }
        if (target != null) {
            startActivity(Intent(this, target))
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    companion object {
        /** 外部带进来的初始问题（语音识别结果等）。 */
        const val EXTRA_QUERY = "query"

        private const val GREETING = "您好呀，我是小安。身体、吃药、吃喝、出门、手机怎么用、遇上骗子，您都可以问我。"

        /** 只问时间：「几点」「现在几点了」「什么时间了」 */
        private val TIME_ONLY = Regex(
            "^(现在|请问|那个|打扰一下)*(是)?(几点|几点了|几时|什么时间|什么时间了|多少点了?)[啊呀呢了吧]*$"
        )

        /** 只问日期：「今天几号」「今天星期几」「今天什么日子」 */
        private val DATE_ONLY = Regex(
            "^(今天|今天是|现在|今天是几|今天几)*(几号|几月几号|什么日期|什么日子|星期几|礼拜几|周几|日期)[啊呀呢了吧]*$"
        )
    }
}
