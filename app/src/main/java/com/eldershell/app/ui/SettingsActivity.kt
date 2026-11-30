package com.eldershell.app.ui

import android.content.Intent
import android.os.Bundle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.eldershell.app.ElderShellApp
import com.eldershell.app.databinding.ActivitySettingsBinding
import com.eldershell.core.domain.FontScale
import kotlinx.coroutines.launch

/**
 * 设置页：字号 4 档调节。
 * 选择后写入 DataStore 持久化，并立即更新全局字号（缓存 + 重建当前页），
 * 其余页面下次进入时即按新字号渲染。
 */
class SettingsActivity : BaseActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private val repo get() = ElderShellApp.app.settingsRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.fontStandard.setOnClickListener { setFont(FontScale.STANDARD) }
        binding.fontLarge.setOnClickListener { setFont(FontScale.LARGE) }
        binding.fontExtraLarge.setOnClickListener { setFont(FontScale.EXTRA_LARGE) }
        binding.fontHuge.setOnClickListener { setFont(FontScale.HUGE) }
        binding.setupGuide.setOnClickListener { startActivity(Intent(this, SetupActivity::class.java)) }
        binding.settingsBack.setOnClickListener { finish() }

        // 观察持久化字号，保证选中态与存储一致
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                repo.fontScale.collect { updateSelection(it) }
            }
        }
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
}
