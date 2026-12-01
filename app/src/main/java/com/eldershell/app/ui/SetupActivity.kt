package com.eldershell.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import com.eldershell.app.databinding.ActivitySetupBinding
import com.eldershell.app.perm.PermissionManager

/**
 * 首次设置引导：无障碍 / 通知监听 / 悬浮窗 / 通知 / 来电状态 / 默认桌面。
 * 每项点开对应系统设置或申请权限，返回时自动刷新状态并打勾。
 */
class SetupActivity : BaseActivity() {

    private lateinit var binding: ActivitySetupBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySetupBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.setupAccessibility.setOnClickListener { PermissionManager.openAccessibilitySettings(this) }
        binding.setupNotification.setOnClickListener { PermissionManager.openNotificationListenerSettings(this) }
        binding.setupOverlay.setOnClickListener { PermissionManager.openOverlaySettings(this) }
        binding.setupNotifPerm.setOnClickListener { requestNotificationPermission() }
        binding.setupPhoneState.setOnClickListener { requestPhoneState() }
        binding.setupHome.setOnClickListener { openHomeSettings() }
        binding.setupDone.setOnClickListener { finish() }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        binding.setupAccessibility.text = mark("开启无障碍服务（识别广告、读屏）", isAccessibilityEnabled())
        binding.setupNotification.text = mark("开启消息朗读（通知监听）", isNotificationListenerEnabled())
        binding.setupOverlay.text = mark("允许悬浮窗（拦截/来电提醒）", Settings.canDrawOverlays(this))
        binding.setupNotifPerm.text = mark("允许通知（吃药提醒）", hasNotificationPermission())
        binding.setupPhoneState.text = mark("允许读取来电状态（防诈骗提醒）", hasPhoneState())
        binding.setupHome.text = mark("设为默认桌面（按 Home 键回到本应用）", isDefaultHome())
    }

    private fun mark(label: String, ok: Boolean) = if (ok) "✓ $label" else "✗ $label"

    private fun isAccessibilityEnabled(): Boolean {
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        return enabled.split(':').any { it.contains(packageName) }
    }

    private fun isNotificationListenerEnabled(): Boolean {
        val enabled = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: return false
        return enabled.split(':').any { it.contains(packageName) }
    }

    private fun hasNotificationPermission(): Boolean =
        Build.VERSION.SDK_INT < 33 || PermissionManager.has(this, Manifest.permission.POST_NOTIFICATIONS)

    private fun hasPhoneState(): Boolean =
        PermissionManager.has(this, Manifest.permission.READ_PHONE_STATE)

    /** 是否已是系统默认桌面（HOME）。 */
    private fun isDefaultHome(): Boolean {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val info = packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        return info?.activityInfo?.packageName == packageName
    }

    /** 打开系统「默认桌面」设置，让用户选择本应用。 */
    private fun openHomeSettings() {
        runCatching {
            startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        }.onFailure {
            // 兜底：直接弹 Home 选择器（仅当未设默认时有效）
            val chooser = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(chooser)
        }
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 && !PermissionManager.has(this, Manifest.permission.POST_NOTIFICATIONS)) {
            PermissionManager.request(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIF)
        }
    }

    private fun requestPhoneState() {
        if (!PermissionManager.has(this, Manifest.permission.READ_PHONE_STATE)) {
            PermissionManager.request(this, arrayOf(Manifest.permission.READ_PHONE_STATE), REQ_PHONE)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_NOTIF || requestCode == REQ_PHONE) refresh()
    }

    companion object {
        private const val REQ_NOTIF = 2001
        private const val REQ_PHONE = 2002
    }
}
