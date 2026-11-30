package com.eldershell.app.service

import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.os.IBinder
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import com.eldershell.app.R

/**
 * 微信视频引导悬浮层：在微信上方显示「点 XX → 点视频通话」大字指引。
 * 需要 SYSTEM_ALERT_WINDOW 权限（由调用方保证已授予）。
 */
class VideoGuideService : Service() {

    private lateinit var wm: WindowManager
    private var overlay: View? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val name = intent?.getStringExtra(EXTRA_NAME) ?: "联系人"
        showOverlay(name)
        return START_NOT_STICKY
    }

    private fun showOverlay(name: String) {
        if (overlay != null) return
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val view = LayoutInflater.from(this).inflate(R.layout.view_video_guide, null)
        view.findViewById<TextView>(R.id.guide_text).text = "请在微信里点「$name」\n再点绿色的「视频通话」按钮"
        view.findViewById<Button>(R.id.guide_dismiss).setOnClickListener { dismiss() }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP
            y = dp(72)
        }
        wm.addView(view, params)
        overlay = view
    }

    private fun dismiss() {
        overlay?.let { runCatching { wm.removeView(it) } }
        overlay = null
        stopSelf()
    }

    override fun onDestroy() {
        overlay?.let { runCatching { wm.removeView(it) } }
        overlay = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    companion object {
        const val EXTRA_NAME = "guide_name"
    }
}
