package com.eldershell.app.ui

import android.os.Bundle
import android.os.CountDownTimer
import androidx.appcompat.app.AppCompatActivity
import com.eldershell.app.ElderShellApp
import com.eldershell.app.databinding.ActivityInterceptOverlayBinding
import com.eldershell.core.domain.InterceptDecision

/**
 * 广告拦截确认层（设计文档 G1）。
 *
 * 大字 + 语音问「这是您要装的吗」：
 * - 红色「不是」为默认焦点；
 * - 点「不是」→ 退回（onBlocked，清连续计数）；
 * - 点「是」→ 放行（onAllowed，连续 2 次加入白名单）；
 * - 30 秒超时默认按「不装」。
 */
class InterceptOverlayActivity : BaseActivity() {

    private lateinit var binding: ActivityInterceptOverlayBinding
    private var timer: CountDownTimer? = null
    private var finished = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityInterceptOverlayBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val sourceApp = intent.getStringExtra(EXTRA_SOURCE_APP) ?: "这个软件"
        val decision = intent.getStringExtra(EXTRA_DECISION)?.let {
            runCatching { InterceptDecision.valueOf(it) }.getOrNull()
        } ?: InterceptDecision.SUSPICIOUS

        val (title, subtitle) = when (decision) {
            InterceptDecision.SUSPICIOUS -> "小心！可能是广告" to "这个页面想让你下载软件，请看清再点"
            InterceptDecision.UNCERTAIN -> "小心！可能在下载软件" to "这个页面看起来像在下载软件，请看清再点"
            InterceptDecision.NORMAL -> "" to ""
        }
        binding.interceptTitle.text = title
        binding.interceptSubtitle.text = subtitle

        // 红色「不是」为默认焦点（延迟到布局完成后，确保触摸模式下也聚焦）
        binding.btnNot.isFocusableInTouchMode = true
        binding.btnNot.post {
            binding.btnNot.requestFocus()
            binding.btnNot.sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_VIEW_FOCUSED)
        }

        binding.btnNot.setOnClickListener { onAnswer(false, sourceApp) }
        binding.btnYes.setOnClickListener { onAnswer(true, sourceApp) }

        startCountdown()
    }

    private fun onAnswer(allow: Boolean, sourceApp: String) {
        if (finished) return
        finished = true
        timer?.cancel()
        val engine = ElderShellApp.app.interceptEngine
        if (allow) {
            engine.onAllowed(sourceApp)
        } else {
            engine.onBlocked(sourceApp)
        }
        finish()
    }

    /** 30 秒超时默认「不装」。 */
    private fun startCountdown() {
        binding.countdown.text = "30 秒后自动选「不要」"
        timer = object : CountDownTimer(30_000L, 1_000L) {
            override fun onTick(millisUntilFinished: Long) {
                binding.countdown.text = "${millisUntilFinished / 1000} 秒后自动选「不要」"
            }

            override fun onFinish() {
                if (finished) return
                finished = true
                val sourceApp = intent.getStringExtra(EXTRA_SOURCE_APP) ?: ""
                ElderShellApp.app.interceptEngine.onBlocked(sourceApp)
                finish()
            }
        }.start()
    }

    override fun onDestroy() {
        timer?.cancel()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_SOURCE_APP = "source_app"
        const val EXTRA_DECISION = "decision"
    }
}
