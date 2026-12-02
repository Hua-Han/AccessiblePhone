package com.eldershell.app.ui

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.eldershell.app.R
import com.eldershell.app.databinding.ActivitySetupBinding
import com.eldershell.app.perm.PermissionManager
import com.eldershell.app.service.AdminReceiver

/**
 * 首次设置引导：无障碍 / 通知监听 / 悬浮窗 / 通知 / 来电状态 / 设备管理器 / 忽略电池优化。
 * 每项点开对应系统设置或申请权限，返回时自动刷新状态。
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
        binding.setupAdmin.setOnClickListener { activateAdmin() }
        binding.setupBattery.setOnClickListener { requestIgnoreBattery() }
        binding.setupDone.setOnClickListener { finish() }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        setState(binding.setupAccessibilityState, isAccessibilityEnabled())
        setState(binding.setupNotificationState, isNotificationListenerEnabled())
        setState(binding.setupOverlayState, Settings.canDrawOverlays(this))
        setState(binding.setupNotifPermState, hasNotificationPermission())
        setState(binding.setupPhoneStateState, hasPhoneState())
        setState(binding.setupAdminState, isAdminActive())
        setState(binding.setupBatteryState, isIgnoringBattery())
    }

    /** 已开启显示绿色「已开启」，未开启显示橙色「去开启」。 */
    private fun setState(view: TextView, ok: Boolean) {
        if (ok) {
            view.text = "已开启"
            view.setTextColor(ContextCompat.getColor(this, R.color.ok))
        } else {
            view.text = "去开启"
            view.setTextColor(ContextCompat.getColor(this, R.color.pending))
        }
    }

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

    /** 激活设备管理器（锁屏、防卸载）。 */
    private fun activateAdmin() {
        val dpm = getSystemService(DevicePolicyManager::class.java)
        val admin = ComponentName(this, AdminReceiver::class.java)
        if (dpm.isAdminActive(admin)) {
            Toast.makeText(this, "设备管理器已激活", Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
        intent.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin)
        intent.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "激活后可以锁定屏幕、防止误卸载安心桌面")
        startActivity(intent)
    }

    private fun isAdminActive(): Boolean {
        val dpm = getSystemService(DevicePolicyManager::class.java)
        return dpm.isAdminActive(ComponentName(this, AdminReceiver::class.java))
    }

    /** 申请忽略电池优化，防止锁机时被系统清理。 */
    private fun requestIgnoreBattery() {
        val pm = getSystemService(PowerManager::class.java)
        if (pm.isIgnoringBatteryOptimizations(packageName)) {
            Toast.makeText(this, "已忽略电池优化", Toast.LENGTH_SHORT).show()
            return
        }
        runCatching {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
            intent.data = Uri.parse("package:$packageName")
            startActivity(intent)
        }.onFailure {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }

    private fun isIgnoringBattery(): Boolean {
        val pm = getSystemService(PowerManager::class.java)
        return pm.isIgnoringBatteryOptimizations(packageName)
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
