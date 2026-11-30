package com.eldershell.app.ui

import android.content.Context
import android.content.res.Configuration
import androidx.appcompat.app.AppCompatActivity
import com.eldershell.app.ElderShellApp

/**
 * 所有 Activity 的基类：统一应用全局字号（fontScale）。
 * 通过 [attachBaseContext] + [createConfigurationContext] 让全项目 sp 文本跟随字号档缩放。
 */
abstract class BaseActivity : AppCompatActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(applyFontScale(newBase))
    }

    private fun applyFontScale(context: Context): Context {
        val config = Configuration(context.resources.configuration)
        config.fontScale = ElderShellApp.app.fontScaleValue
        return context.createConfigurationContext(config)
    }
}
