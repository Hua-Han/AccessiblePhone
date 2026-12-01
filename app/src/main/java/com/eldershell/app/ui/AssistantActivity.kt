package com.eldershell.app.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ScrollView
import androidx.lifecycle.lifecycleScope
import com.eldershell.app.ElderShellApp
import com.eldershell.app.ai.CloudAssistantService
import com.eldershell.app.databinding.ActivityAssistantBinding
import com.eldershell.core.domain.AssistantAction
import com.eldershell.core.domain.IntentType
import com.eldershell.core.domain.SpeechPriority
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * AI 助手（文字输入）：
 * 1. 本地即时回答：只处理「纯问时间 / 纯问日期 / 打招呼」这类不需要联网的问题；
 * 2. 其余全部交给云端 DeepSeek，覆盖长辈生活里的大部分疑问；
 * 3. 本机动作直接打开对应页面执行，而不是只复述。
 *
 * 注意：本地快速回答必须「精确匹配」。
 * 以前用 `contains("时间")`，长辈问「降压药什么时间吃」会被答成「现在是 15:20」，
 * 把真正该由模型回答的问题挡掉了。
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

        // 回答文字排完版就重算一次「要不要显示滑动提示」。
        // 提示条固定占位，切换显隐不会反过来影响文字排版，不会死循环。
        binding.aiStatus.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            updateScrollHint()
        }
        // 滑到底了就把提示收起来，免得「能看全文」跟眼前的结尾自相矛盾。
        binding.aiScroll.setOnScrollChangeListener { _, _, _, _, _ ->
            updateScrollHint()
        }
    }

    private fun ask() {
        val text = binding.aiInput.text?.toString()?.trim().orEmpty()
        if (text.isEmpty()) {
            render("请先说一下您想问什么。", speak = false)
            return
        }
        binding.aiInput.text?.clear()
        handleText(text)
    }

    private fun handleText(text: String) {
        // 1. 本地即时回答（不依赖联网/云端）
        val quick = localQuickAnswer(text)
        if (quick != null) {
            render(quick)
            return
        }

        // 2. 云端
        render("正在想……", speak = false)
        lifecycleScope.launch {
            val hasKey = cloud.hasApiKey()
            val action = cloud.understand(text)
            if (action == null) {
                val err = cloud.lastError
                val msg = when {
                    !hasKey -> "这个问题要联网才能答上来。请您让家里人帮忙，在「设置」里填一下 AI 密钥，我就能慢慢给您讲了。"
                    err != null -> "AI 服务出了点问题：$err"
                    else -> "这句话我没听明白。您可以说得再具体一点，比如「降压药一天吃几次」。"
                }
                render(msg)
                return@launch
            }
            when (action.type) {
                IntentType.ANSWER -> render(action.answerText ?: "好的")
                IntentType.LOCAL_ACTION -> executeLocalAction(action)
                IntentType.OUTGOING_ACTION -> {
                    val video = action.action.contains("视频")
                    startActivity(
                        Intent(this@AssistantActivity, CallActivity::class.java).putExtra("video", video)
                    )
                }
            }
        }
    }

    /**
     * 本地即时回答：只认「纯问时间 / 纯问日期 / 打招呼 / 问你会什么」。
     * 其余一律放行给云端，避免误判抢答。
     */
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

    /** 现在的时刻，说成方便朗读的口语。 */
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

    /** 今天的日期，说成方便朗读的口语。 */
    private fun spokenToday(): String {
        val md = SimpleDateFormat("M 月 d 日", Locale.CHINA).format(Date())
        val week = SimpleDateFormat("EEEE", Locale.CHINA).format(Date())
        return "今天是$md，$week。"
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
        } else {
            val msg = "我理解您想${action.action}${action.target?.let { "，对象是$it" } ?: ""}。"
            render(msg)
        }
    }

    /** 统一渲染回答：重置到顶部、按需显示滑动提示、同步朗读。 */
    private fun render(text: String, speak: Boolean = true) {
        binding.aiStatus.text = text
        binding.aiScroll.post {
            binding.aiScroll.fullScroll(ScrollView.FOCUS_UP)
            updateScrollHint()
        }
        if (speak) {
            ElderShellApp.app.speechManager.enqueue(text, SpeechPriority.AI_ANSWER)
        }
    }

    /**
     * 三种状态：
     * 内容不超一屏 → 整条提示隐掉（只留固定占位，不影响排版）；
     * 下面还有 → 「在框里上下滑动，能看全文」；
     * 已经滑到底 → 「已经到底了」，避免出现一条莫名其妙的空白。
     */
    private fun updateScrollHint() {
        val sv = binding.aiScroll
        val content = sv.getChildAt(0) ?: return
        val inner = sv.height - sv.paddingTop - sv.paddingBottom
        if (inner <= 0 || content.height <= inner) {
            binding.aiScrollHint.visibility = View.INVISIBLE
            return
        }
        val remaining = content.height - inner - sv.scrollY
        binding.aiScrollHint.text =
            if (remaining > 8) "在框里上下滑动，能看全文" else "已经到底了"
        binding.aiScrollHint.visibility = View.VISIBLE
    }

    companion object {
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
