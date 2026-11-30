package com.eldershell.app.ui

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.eldershell.app.ai.CloudAssistantService
import com.eldershell.app.databinding.ActivitySettingsBinding
import com.eldershell.core.domain.FontScale
import kotlinx.coroutines.launch

/**
 * 设置（设计文档 P10）。
 *
 * 字号 4 档调节、无障碍开关引导、AI（腾讯混元）API Key 输入、家人首次设置入口。
 */
class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private var fontScale = FontScale.DEFAULT
    private lateinit var cloudService: CloudAssistantService

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        cloudService = CloudAssistantService(this)

        binding.fontStandard.setOnClickListener { setFont(FontScale.STANDARD) }
        binding.fontLarge.setOnClickListener { setFont(FontScale.LARGE) }
        binding.fontExtraLarge.setOnClickListener { setFont(FontScale.EXTRA_LARGE) }
        binding.fontHuge.setOnClickListener { setFont(FontScale.HUGE) }

        binding.saveApiKey.setOnClickListener { saveApiKey() }
        binding.settingsBack.setOnClickListener { finish() }

        updateFontButtons()
        loadApiKey()
    }

    private fun setFont(scale: FontScale) {
        fontScale = scale
        updateFontButtons()
    }

    private fun updateFontButtons() {
        binding.fontStandard.isSelected = fontScale == FontScale.STANDARD
        binding.fontLarge.isSelected = fontScale == FontScale.LARGE
        binding.fontExtraLarge.isSelected = fontScale == FontScale.EXTRA_LARGE
        binding.fontHuge.isSelected = fontScale == FontScale.HUGE
    }

    /** 回填已保存的 API Key（便于覆盖；为空则不回填）。 */
    private fun loadApiKey() {
        lifecycleScope.launch {
            val key = cloudService.apiKey()
            if (!key.isNullOrBlank()) {
                binding.apiKeyInput.setText(key)
            }
        }
    }

    private fun saveApiKey() {
        val key = binding.apiKeyInput.text?.toString()?.trim().orEmpty()
        if (key.isEmpty()) {
            Toast.makeText(this, "请先粘贴 API Key", Toast.LENGTH_SHORT).show()
            return
        }
        lifecycleScope.launch {
            cloudService.saveApiKey(key)
            Toast.makeText(this@SettingsActivity, "密钥已保存（仅存本机）", Toast.LENGTH_SHORT).show()
            binding.apiKeyInput.setText("")
        }
    }
}
