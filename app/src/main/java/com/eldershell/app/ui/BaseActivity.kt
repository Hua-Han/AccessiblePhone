package com.eldershell.app.ui

import android.content.Context
import android.content.res.Configuration
import androidx.appcompat.app.AppCompatActivity
import com.eldershell.app.ElderShellApp

/**
 * 所有 Activity 的基类：
 * 1. 统一应用全局字号（fontScale），让全项目 sp 文本跟随字号档缩放；
 * 2. 页面离开时停掉本页发起的语音播报——长辈退出某个功能后，
 *    不该还在后台继续念上一页的内容（吃药闹钟等系统播报不受影响）。
 */
abstract class BaseActivity : AppCompatActivity() {

    /** 语音归属标识：本页发起的播报都挂在这个名字下。 */
    protected val speechOwner: String get() = localClassName

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(applyFontScale(newBase))
    }

    override fun onPause() {
        super.onPause()
        // 只停自己发起的，正在念的也会被打断；系统级播报 owner 为空，不会被误伤
        ElderShellApp.app.speechManager.stopOwner(speechOwner)
    }

    private fun applyFontScale(context: Context): Context {
        val config = Configuration(context.resources.configuration)
        config.fontScale = ElderShellApp.app.fontScaleValue
        return context.createConfigurationContext(config)
    }
}
