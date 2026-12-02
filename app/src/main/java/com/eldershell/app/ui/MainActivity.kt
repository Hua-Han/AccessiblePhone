package com.eldershell.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.eldershell.app.ElderShellApp
import com.eldershell.app.R
import com.eldershell.app.databinding.ActivityMainBinding
import com.eldershell.app.perm.PermissionManager
import com.eldershell.app.weather.QWeatherClient
import com.eldershell.core.domain.SpeechPriority
import com.eldershell.core.domain.WeatherData
import com.eldershell.core.domain.WeatherKind
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 替换式桌面（Launcher）：开机默认桌面。
 * 首页：右上角退出图标 + 问候 + 大时钟 + 日期，2×3 彩色卡通图标卡片，
 * 下方下滑竖排列出全部应用（真实图标）。
 * 所有卡片都有 contentDescription，支持 TalkBack 读屏。
 */
class MainActivity : BaseActivity() {

    private lateinit var binding: ActivityMainBinding

    private val clockHandler = Handler(Looper.getMainLooper())
    private var lastChimeHour = -1
    private var flashlightOn = false
    private var flashlightIconView: ImageView? = null
    private var lastWeather: WeatherData? = null

    private val clockTick = object : Runnable {
        override fun run() {
            updateClock()
            clockHandler.postDelayed(this, 1000L)
        }
    }

    /** 首页 6 个卡片的定义（文案, 读屏名, 目标页面, 图标, 图标底色）。 */
    private data class HomeCard(
        val label: String,
        val desc: String,
        val target: Target,
        val iconRes: Int,
        val chipColor: Int,
    )

    private enum class Target { CALL, FLASHLIGHT, MESSAGE, AI, MEDICINE, SETTINGS }

    private val cards = listOf(
        HomeCard("打电话", "打电话，点开看联系人照片拨号", Target.CALL, R.drawable.ic_home_call, R.color.chip_call),
        HomeCard("手电筒", "手电筒，点亮照明", Target.FLASHLIGHT, R.drawable.ic_home_flashlight, R.color.chip_flashlight),
        HomeCard("看消息", "看消息，听微信消息", Target.MESSAGE, R.drawable.ic_home_message, R.color.chip_message),
        HomeCard("问 AI", "问 AI，按住说话问问题", Target.AI, R.drawable.ic_home_ai, R.color.chip_ai),
        HomeCard("吃药提醒", "吃药提醒，到点提醒吃药", Target.MEDICINE, R.drawable.ic_home_medication, R.color.chip_medication),
        HomeCard("设置", "设置，调字号和联系人家属", Target.SETTINGS, R.drawable.ic_home_settings, R.color.chip_settings),
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        buildCards()
        buildAppList()
        updateClock()
        binding.homeClock.setOnClickListener { announceTime() }
        binding.homeDate.setOnClickListener { announceDate() }
        binding.homeExit.setOnClickListener {
            Toast.makeText(this, "请长按退出按钮才能退出桌面", Toast.LENGTH_SHORT).show()
        }
        binding.homeExit.setOnLongClickListener {
            showExitConfirm()
            true
        }
        observeMessages()
        loadWeather()
        requestAllPermissions()
    }

    override fun onResume() {
        super.onResume()
        lastChimeHour = currentHour()
        clockHandler.post(clockTick)
        ElderShellApp.app.exitLockPaused = false
    }

    override fun onPause() {
        super.onPause()
        clockHandler.removeCallbacks(clockTick)
    }

    /** 首次进入时主动申请全部运行时权限（打电话/联系人/相机/录音/通知/相册等）。 */
    private fun requestAllPermissions() {
        val prefs = getSharedPreferences("permission", MODE_PRIVATE)
        if (prefs.getBoolean("requested", false)) return
        prefs.edit().putBoolean("requested", true).apply()

        val missing = mutableListOf<String>()
        fun need(p: String) {
            if (!PermissionManager.has(this, p)) missing.add(p)
        }
        need(Manifest.permission.READ_PHONE_STATE)
        need(Manifest.permission.CALL_PHONE)
        need(Manifest.permission.READ_CONTACTS)
        need(Manifest.permission.CAMERA)
        need(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33) {
            need(Manifest.permission.POST_NOTIFICATIONS)
            need(Manifest.permission.READ_MEDIA_IMAGES)
        } else {
            need(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        if (missing.isNotEmpty()) {
            PermissionManager.request(this, missing.toTypedArray(), REQ_ALL)
        } else {
            guideSpecialPermissions()
        }
    }

    /** 引导开启无障碍服务与通知监听（特殊权限，需跳系统设置页手动开）。 */
    private fun guideSpecialPermissions() {
        val needAccessibility = !isAccessibilityEnabled()
        val needNotification = !isNotificationListenerEnabled()
        if (!needAccessibility && !needNotification) return

        val items = buildString {
            if (needAccessibility) append("· 无障碍服务（识别广告）\n")
            if (needNotification) append("· 消息朗读（通知监听）")
        }
        AlertDialog.Builder(this)
            .setTitle("还需开启服务")
            .setMessage("为了识别广告和朗读消息，请开启：\n$items")
            .setPositiveButton("去开启") { _, _ ->
                if (needAccessibility) {
                    PermissionManager.openAccessibilitySettings(this)
                } else if (needNotification) {
                    PermissionManager.openNotificationListenerSettings(this)
                }
            }
            .setNegativeButton("暂不", null)
            .show()
    }

    private fun isAccessibilityEnabled(): Boolean {
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        return enabled.split(':').any { it.contains(packageName) }
    }

    private fun isNotificationListenerEnabled(): Boolean {
        val enabled = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: return false
        return enabled.split(':').any { it.contains(packageName) }
    }

    /** 构建 2×3 彩色卡通图标卡片网格。 */
    private fun buildCards() {
        val grid: GridLayout = binding.homeGrid
        grid.removeAllViews()

        cards.forEach { card ->
            val view = LayoutInflater.from(this).inflate(R.layout.item_home_card, grid, false)
            val icon = view.findViewById<ImageView>(R.id.home_card_icon)
            icon.setImageResource(card.iconRes)
            if (card.target == Target.FLASHLIGHT) flashlightIconView = icon
            view.findViewById<View>(R.id.home_card_chip).backgroundTintList =
                ColorStateList.valueOf(ContextCompat.getColor(this, card.chipColor))
            view.findViewById<TextView>(R.id.home_card_label).text = card.label
            view.contentDescription = card.desc
            view.setOnClickListener { onCardClick(card.target) }
            view.layoutParams = GridLayout.LayoutParams().apply {
                width = 0
                height = dp(148)
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
            }
            grid.addView(view)
        }
    }

    private fun onCardClick(target: Target) {
        if (target == Target.FLASHLIGHT) {
            toggleFlashlight()
            return
        }
        val intent = when (target) {
            Target.CALL -> Intent(this, CallActivity::class.java)
            Target.MESSAGE -> Intent(this, MessageActivity::class.java)
            Target.AI -> Intent(this, AssistantActivity::class.java)
            Target.MEDICINE -> Intent(this, MedicationActivity::class.java)
            Target.SETTINGS -> Intent(this, SettingsActivity::class.java)
            Target.FLASHLIGHT -> return
        }
        startActivity(intent)
    }

    /** 手电筒开关：用 CameraManager 控制闪光灯。 */
    private fun toggleFlashlight() {
        if (!PermissionManager.has(this, Manifest.permission.CAMERA)) {
            PermissionManager.request(this, arrayOf(Manifest.permission.CAMERA), REQ_CAMERA)
            return
        }
        val cm = getSystemService(CameraManager::class.java)
        val cameraId = runCatching {
            cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: cm.cameraIdList.firstOrNull()
        }.getOrNull() ?: run {
            Toast.makeText(this, "没有可用的闪光灯", Toast.LENGTH_SHORT).show()
            return
        }
        runCatching {
            val target = !flashlightOn
            cm.setTorchMode(cameraId, target)
            flashlightOn = target
            flashlightIconView?.setImageResource(
                if (target) R.drawable.ic_home_flashlight_on else R.drawable.ic_home_flashlight
            )
        }.onFailure {
            Toast.makeText(this, "手电筒打开失败", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_CAMERA && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            toggleFlashlight()
        }
        if (requestCode == REQ_ALL) {
            guideSpecialPermissions()
        }
    }

    /** 加载本机可启动的应用（排除自己与隐藏名单），置顶名单排最前，其余按名称排序。 */
    private fun loadApps(): List<AppInfo> {
        val pm = packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val seen = mutableSetOf<String>()
        val apps = pm.queryIntentActivities(intent, 0).mapNotNull { ri ->
            val pkg = ri.activityInfo.packageName
            if (pkg == packageName || pkg in HIDDEN_PACKAGES || !seen.add(pkg)) null
            else AppInfo(pkg, ri.loadLabel(pm).toString(), ri.loadIcon(pm))
        }
        return orderApps(apps)
    }

    /** 在首页下方竖排列出所有应用（真实图标）。 */
    private fun buildAppList() {
        val list = binding.homeAppList
        list.removeAllViews()
        loadApps().forEach { app ->
            val row = LayoutInflater.from(this).inflate(R.layout.item_app_row, list, false)
            row.findViewById<ImageView>(R.id.app_icon).setImageDrawable(app.icon)
            row.findViewById<TextView>(R.id.app_label).text = app.label
            row.contentDescription = app.label
            row.setOnClickListener {
                packageManager.getLaunchIntentForPackage(app.pkg)?.let { startActivity(it) }
            }
            list.addView(row)
        }
    }

    /** 长按退出：先弹确认框，防止误触退出。 */
    private fun showExitConfirm() {
        AlertDialog.Builder(this)
            .setTitle("退出桌面")
            .setMessage("确定要退出安心桌面吗？\n退出后会回到手机原来的桌面。")
            .setPositiveButton("退出") { _, _ ->
                ElderShellApp.app.exitLockPaused = true
                moveTaskToBack(true)
            }
            .setNegativeButton("取消", null)
            .show()
    }

    /** 有新消息时在首页顶部亮黑色横幅，点击进入消息页。 */
    private fun observeMessages() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                ElderShellApp.app.messageRepository.messages().collect { msgs ->
                    val unread = msgs.count { !it.read }
                    if (unread > 0) {
                        binding.homeBanner.visibility = View.VISIBLE
                        binding.homeBanner.text = "有 $unread 条新消息，点开看看"
                        binding.homeBanner.setOnClickListener {
                            startActivity(Intent(this@MainActivity, MessageActivity::class.java))
                        }
                    } else {
                        binding.homeBanner.visibility = View.GONE
                    }
                }
            }
        }
    }

    /** 加载天气并显示到首页天气栏。 */
    private fun loadWeather() {
        binding.homeWeather.setOnClickListener { announceWeather() }
        lifecycleScope.launch {
            runCatching {
                QWeatherClient(apiKey = QWEATHER_API_KEY, apiHost = QWEATHER_API_HOST).now(DEFAULT_LOCATION)
            }.onSuccess { weather ->
                showWeather(weather)
            }.onFailure {
                // 云端失败：显示占位文案，点击可语音提示
                binding.homeWeatherText.text = "点击查看天气"
            }
        }
    }

    /** 更新天气栏 UI。 */
    private fun showWeather(weather: WeatherData) {
        val w = weather.copy(city = DEFAULT_CITY)
        lastWeather = w
        binding.homeWeatherIcon.setImageResource(weatherIcon(w.kind))
        binding.homeWeatherTemp.text = "${w.temp}°"
        binding.homeWeatherText.text = "${w.text} · ${w.city}"
    }

    /** 天气类型 → 本地图标。 */
    private fun weatherIcon(kind: WeatherKind): Int = when (kind) {
        WeatherKind.SUNNY -> R.drawable.ic_weather_sunny
        WeatherKind.CLOUDY -> R.drawable.ic_weather_cloudy
        WeatherKind.OVERCAST -> R.drawable.ic_weather_overcast
        WeatherKind.RAINY -> R.drawable.ic_weather_rainy
        WeatherKind.SNOWY -> R.drawable.ic_weather_snowy
        WeatherKind.FOGGY -> R.drawable.ic_weather_foggy
        WeatherKind.UNKNOWN -> R.drawable.ic_weather_sunny
    }

    /** 点击天气栏 → 语音播报天气。 */
    private fun announceWeather() {
        val weather = lastWeather
        val text = weather?.spokenText() ?: "天气还没加载出来，请稍后再试"
        ElderShellApp.app.speechManager.enqueue(text, SpeechPriority.FEEDBACK, owner = speechOwner)
    }

    private fun updateClock() {
        val now = Date()
        binding.homeClock.text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
        binding.homeDate.text = SimpleDateFormat("M月d日 · EEEE", Locale.CHINA).format(now)
        val hour = SimpleDateFormat("HH", Locale.getDefault()).format(now).toIntOrNull() ?: 12
        binding.homeGreet.text = when {
            hour in 5..10 -> "早上好"
            hour in 11..13 -> "中午好"
            hour in 14..17 -> "下午好"
            else -> "晚上好"
        }
        // 整点报时
        val minute = SimpleDateFormat("mm", Locale.getDefault()).format(now).toIntOrNull() ?: 0
        if (minute == 0 && hour != lastChimeHour) {
            lastChimeHour = hour
            ElderShellApp.app.speechManager.enqueue(
                spokenTime(hour, 0),
                SpeechPriority.FEEDBACK,
                dedupeKey = "chime_$hour",
                owner = speechOwner,
            )
        }
    }

    private fun currentHour(): Int =
        SimpleDateFormat("HH", Locale.getDefault()).format(Date()).toIntOrNull() ?: 12

    /** 点击时间 → 语音播报当前时间。 */
    private fun announceTime() {
        val now = Date()
        val hour = SimpleDateFormat("HH", Locale.getDefault()).format(now).toIntOrNull() ?: 12
        val minute = SimpleDateFormat("mm", Locale.getDefault()).format(now).toIntOrNull() ?: 0
        ElderShellApp.app.speechManager.enqueue(spokenTime(hour, minute), SpeechPriority.FEEDBACK, owner = speechOwner)
    }

    /** 点击日期 → 语音播报今天日期和星期。 */
    private fun announceDate() {
        val date = SimpleDateFormat("M月d日，EEEE", Locale.CHINA).format(Date())
        ElderShellApp.app.speechManager.enqueue("今天是${date}", SpeechPriority.FEEDBACK, owner = speechOwner)
    }

    /** 口语化时间：现在是下午3点25分 / 现在是上午10点整。 */
    private fun spokenTime(hour: Int, minute: Int): String {
        val (part, h) = when (hour) {
            in 0..5 -> "凌晨" to (if (hour == 0) 12 else hour)
            in 6..8 -> "早上" to hour
            in 9..11 -> "上午" to hour
            12 -> "中午" to 12
            in 13..17 -> "下午" to (hour - 12)
            else -> "晚上" to (hour - 12)
        }
        return if (minute == 0) "现在是${part}${h}点整" else "现在是${part}${h}点${minute}分"
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    companion object {
        private const val REQ_CAMERA = 3001
        private const val REQ_ALL = 3002
        /** 和风天气 API Key（需到 https://dev.qweather.com 注册，免费版即可）。 */
        private const val QWEATHER_API_KEY = "7cc384cf90cf43a89ff5f63d648c143b"
        /** 和风天气专属 API Host（控制台「设置」里查看）。 */
        private const val QWEATHER_API_HOST = "mw6x8bjkn9.re.qweatherapi.com"
        /** 默认城市（显示名）。 */
        private const val DEFAULT_CITY = "广州"
        /** 默认城市经纬度（用于 API 查询，广州）。 */
        private const val DEFAULT_LOCATION = "113.26,23.13"
    }
}
