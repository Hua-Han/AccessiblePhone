package com.eldershell.app.ui

import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.eldershell.app.ElderShellApp
import com.eldershell.app.R
import com.eldershell.app.ai.CloudAssistantService
import com.eldershell.app.databinding.ActivitySettingsBinding
import com.eldershell.core.domain.FontScale
import kotlinx.coroutines.launch

/**
 * 设置页：字号 4 档调节 + AI 语音 API Key 配置。
 * 字号写入 DataStore 持久化，并立即更新全局字号（缓存 + 重建当前页）；
 * AI Key 存 DataStore，供「问 AI」调用云端 DeepSeek 大模型，不填则走本机关键词。
 */
class SettingsActivity : BaseActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private val repo get() = ElderShellApp.app.settingsRepository
    private val ai by lazy { CloudAssistantService(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.fontStandard.setOnClickListener { setFont(FontScale.STANDARD) }
        binding.fontLarge.setOnClickListener { setFont(FontScale.LARGE) }
        binding.fontExtraLarge.setOnClickListener { setFont(FontScale.EXTRA_LARGE) }
        binding.fontHuge.setOnClickListener { setFont(FontScale.HUGE) }
        binding.setupGuide.setOnClickListener { startActivity(Intent(this, SetupActivity::class.java)) }
        binding.aiKey.setOnClickListener { showApiKeyDialog() }
        binding.settingsBack.setOnClickListener { finish() }

        // 观察持久化字号，保证选中态与存储一致
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                repo.fontScale.collect { updateSelection(it) }
            }
        }
        updateAiKeyStatus()
    }

    private fun setFont(scale: FontScale) {
        ElderShellApp.app.applicationScope.launch { repo.setFontScale(scale) }
        updateSelection(scale)
        ElderShellApp.app.fontScaleValue = scale.value
        recreate()
    }

    private fun updateSelection(scale: FontScale) {
        binding.fontStandard.isSelected = scale == FontScale.STANDARD
        binding.fontLarge.isSelected = scale == FontScale.LARGE
        binding.fontExtraLarge.isSelected = scale == FontScale.EXTRA_LARGE
        binding.fontHuge.isSelected = scale == FontScale.HUGE
    }

    /** 读取当前是否已配置 API Key，更新按钮文案。 */
    private fun updateAiKeyStatus() {
        lifecycleScope.launch {
            binding.aiKey.text = getString(
                if (ai.hasApiKey()) R.string.settings_ai_key_set else R.string.settings_ai_key
            )
        }
    }

    /** 弹出 API Key 输入框：可保存、清除。 */
    private fun showApiKeyDialog() {
        lifecycleScope.launch {
            val current = ai.apiKey().orEmpty()
            val input = EditText(this@SettingsActivity).apply {
                hint = getString(R.string.settings_ai_hint)
                setText(current)
                textSize = 20f
                val pad = dp(24)
                setPadding(pad, dp(8), pad, dp(8))
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            }
            AlertDialog.Builder(this@SettingsActivity)
                .setTitle(R.string.settings_ai_dialog_title)
                .setMessage(R.string.settings_ai_dialog_msg)
                .setView(input)
                .setPositiveButton(R.string.btn_save) { _, _ ->
                    val key = input.text.toString().trim()
                    lifecycleScope.launch {
                        if (key.isEmpty()) {
                            ai.clearApiKey()
                            Toast.makeText(this@SettingsActivity, R.string.toast_ai_key_cleared, Toast.LENGTH_LONG).show()
                        } else {
                            ai.saveApiKey(key)
                            Toast.makeText(this@SettingsActivity, R.string.toast_ai_key_saved, Toast.LENGTH_LONG).show()
                        }
                        updateAiKeyStatus()
                    }
                }
                .setNeutralButton(R.string.btn_clear) { _, _ ->
                    lifecycleScope.launch {
                        ai.clearApiKey()
                        Toast.makeText(this@SettingsActivity, R.string.toast_ai_key_cleared, Toast.LENGTH_LONG).show()
                        updateAiKeyStatus()
                    }
                }
                .setNegativeButton(R.string.btn_cancel, null)
                .show()
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
