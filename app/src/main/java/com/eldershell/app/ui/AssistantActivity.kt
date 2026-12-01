package com.eldershell.app.ui

import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.view.View
import android.widget.ScrollView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.eldershell.app.ElderShellApp
import com.eldershell.app.R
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
 * AI 助手（文字输入）。
 *
 * 这一版的核心变化：**保留上下文**。
 * 长辈说话习惯接着上一句问（「我血压高」「那要吃什么药」「一天吃几次」），
 * 所以这里做三件事：
 * 1. 每轮问答都写进 [ElderShellApp.chatSession]，下次提问时把上文一起发给模型；
 * 2. 界面上不再覆盖上一条，而是留着完整对话记录，能往回翻；
 * 3. 换话题时点「重新开始」把记录清掉，重新算第一次说话。
 *
 * 另外，本地快速回答必须精确匹配：
 * 以前用 `contains("时间")`，长辈问「降压药什么时间吃」会被答成「现在是 15:20」，
 * 把真正该由模型回答的问题挡掉了。
 */
class AssistantActivity : BaseActivity() {

    private lateinit var binding: ActivityAssistantBinding
    private val cloud by lazy { CloudAssistantService(this) }

    /** 会话上下文放在 Application 上，退出页面再进来还接得上。 */
    private val session by lazy { ElderShellApp.app.chatSession }

    /** 等模型时在记录末尾临时挂一行「正在想」，不写进 session。 */
    private var pendingNote: String? = null

    /** 渲染完成后要滚到的字符位置；-1 表示不滚。 */
    private var pendingScrollOffset = -1

    private val colorInkSoft by lazy { ContextCompat.getColor(this, R.color.ink_soft) }
    private val colorBrand by lazy { ContextCompat.getColor(this, R.color.brand) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAssistantBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.aiAsk.setOnClickListener { ask() }
        binding.aiBack.setOnClickListener { finish() }
        binding.aiReset.setOnClickListener { confirmReset() }

        // 回答文字排完版就重算一次「要不要显示滑动提示」。
        // 提示条固定占位，切换显隐不会反过来影响文字排版，不会死循环。
        binding.aiStatus.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            applyPendingScroll()
            updateScrollHint()
        }
        binding.aiScroll.setOnScrollChangeListener { _, _, _, _, _ ->
            updateScrollHint()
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
            val hasKey = cloud.hasApiKey()
            val action = cloud.understand(text, session.history())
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

    /** 记一轮问答，重绘记录，并只朗读这次新回答（不重念全部）。 */
    private fun appendTurn(userText: String, answerText: String, speak: Boolean) {
        session.append(userText, answerText)
        renderTranscript(scrollToNewest = true)
        if (speak) {
            ElderShellApp.app.speechManager.enqueue(answerText, SpeechPriority.AI_ANSWER)
        }
    }

    /**
     * 把整段会话铺进回答区。
     *
     * 排版：提问用较小灰字（免得反客为主），回答用 26sp 正文色，
     * 每轮之间空一行，长对话靠滚动条往回翻。
     */
    private fun renderTranscript(scrollToNewest: Boolean = false) {
        val turns = session.history()
        binding.aiReset.visibility = if (turns.isEmpty()) View.INVISIBLE else View.VISIBLE

        if (turns.isEmpty() && pendingNote == null) {
            binding.aiStatus.text = PLACEHOLDER
            pendingScrollOffset = -1
            binding.aiScrollHint.visibility = View.INVISIBLE
            binding.aiScroll.post { binding.aiScroll.scrollTo(0, 0) }
            return
        }

        val sb = SpannableStringBuilder()
        var newestTurnStart = 0

        turns.forEachIndexed { index, turn ->
            // 只在轮与轮之间空行，末尾不留空行，否则滚到底会剩一大段白
            if (index > 0) sb.append("\n\n")
            newestTurnStart = sb.length

            appendSmall(sb, "您问：", colorInkSoft, bold = false)
            appendSmall(sb, turn.userText, colorInkSoft, bold = false)
            sb.append("\n")

            val answerStart = sb.length
            sb.append("小安：")
            sb.setSpan(StyleSpan(Typeface.BOLD), answerStart, sb.length, SPAN_FLAG)
            sb.setSpan(ForegroundColorSpan(colorBrand), answerStart, sb.length, SPAN_FLAG)
            sb.append(turn.assistantText)
        }

        pendingNote?.let { note ->
            sb.append("\n\n")
            val start = sb.length
            sb.append("小安：")
            sb.setSpan(StyleSpan(Typeface.BOLD), start, sb.length, SPAN_FLAG)
            sb.setSpan(ForegroundColorSpan(colorBrand), start, sb.length, SPAN_FLAG)
            sb.append(note)
        }

        binding.aiStatus.text = sb
        pendingScrollOffset = if (scrollToNewest) newestTurnStart else -1
        binding.aiScroll.post {
            applyPendingScroll()
            updateScrollHint()
        }
    }

    /** 追加一段「小字」——用于「您问：」和提问原文。 */
    private fun appendSmall(
        sb: SpannableStringBuilder,
        text: String,
        color: Int,
        bold: Boolean,
    ) {
        val start = sb.length
        sb.append(text)
        sb.setSpan(RelativeSizeSpan(SMALL_SCALE), start, sb.length, SPAN_FLAG)
        sb.setSpan(ForegroundColorSpan(color), start, sb.length, SPAN_FLAG)
        if (bold) sb.setSpan(StyleSpan(Typeface.BOLD), start, sb.length, SPAN_FLAG)
    }

    /**
     * 把本轮提问滚到顶部，长辈从提问开始往下读。
     *
     * 如果最后一轮回答比较短，提问的位置会超出可滚动范围，
     * ScrollView 自己会夹到底部——那正好就是我们想要的效果（最新的一问一答全在眼前），
     * 所以这里不需要额外做边界处理。
     */
    private fun applyPendingScroll() {
        val offset = pendingScrollOffset
        if (offset < 0) return

        val tv = binding.aiStatus
        val layout = tv.layout ?: return
        val length = tv.text?.length ?: return
        if (length == 0) return

        val safe = offset.coerceIn(0, length - 1)
        binding.aiScroll.scrollTo(0, layout.getLineTop(layout.getLineForOffset(safe)))
        pendingScrollOffset = -1
    }

    /**
     * 三态提示：
     * 内容不超一屏 → 整条隐掉；
     * 前面还有 → 「往上滑，能看前面聊过的」；
     * 后面还有 → 「往下滑，后面还有」；
     * 两头都有 → 「上下滑动，翻看前后」。
     */
    private fun updateScrollHint() {
        val sv = binding.aiScroll
        val content = sv.getChildAt(0) ?: return
        val inner = sv.height - sv.paddingTop - sv.paddingBottom
        if (inner <= 0 || content.height <= inner) {
            binding.aiScrollHint.visibility = View.INVISIBLE
            return
        }
        val above = sv.scrollY > 8
        val below = content.height - inner - sv.scrollY > 8
        val label = when {
            above && below -> "上下滑动，翻看前后"
            above -> "往上滑，能看前面聊过的"
            below -> "往下滑，后面还有"
            else -> null
        }
        if (label == null) {
            binding.aiScrollHint.visibility = View.INVISIBLE
        } else {
            binding.aiScrollHint.text = label
            binding.aiScrollHint.visibility = View.VISIBLE
        }
    }

    // ---------------------------------------------------------------- 重新开始

    /**
     * 清空前先问一句。
     *
     * 这个应用的对话框也要照顾长辈：系统默认按钮 14sp 太小，
     * 这里把按钮和正文都放大到能看清、能按准。
     */
    private fun confirmReset() {
        val dialog = AlertDialog.Builder(this)
            .setTitle("重新开始")
            .setMessage("刚才聊的就不留了，从头问，行吗？")
            .setPositiveButton("重新开始") { _, _ ->
                session.clear()
                pendingNote = null
                pendingScrollOffset = -1
                renderTranscript()
            }
            .setNegativeButton("继续聊", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.textSize = 22f
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE)?.textSize = 22f
            dialog.findViewById<android.widget.TextView>(android.R.id.message)?.textSize = 20f
        }
        dialog.show()
    }

    // ---------------------------------------------------------------- 本地兜底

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

    companion object {
        private const val PLACEHOLDER = "在下面输入想问的事，\n点「问一问」就会回答。\n\n问过的话会一直留着，接着问就行。"

        /** 提问用小字，0.72 倍于正文 26sp，约 19sp。 */
        private const val SMALL_SCALE = 0.72f

        private const val SPAN_FLAG = Spanned.SPAN_EXCLUSIVE_EXCLUSIVE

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
