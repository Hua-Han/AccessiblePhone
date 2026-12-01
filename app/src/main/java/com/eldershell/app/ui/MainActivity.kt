package com.eldershell.app.ui

import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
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

    /** 首页 6 个卡片的定义（文案, 读屏名, 目标页面, 图标, 图标底色）。 */
    private data class HomeCard(
        val label: String,
        val desc: String,
        val target: Target,
        val iconRes: Int,
        val chipColor: Int,
    )

    private enum class Target { CALL, VIDEO, MESSAGE, AI, MEDICINE, SETTINGS }

    private val cards = listOf(
        HomeCard("打电话", "打电话，点开看联系人照片拨号", Target.CALL, R.drawable.ic_home_call, R.color.chip_call),
        HomeCard("视频通话", "视频通话，和亲人开视频", Target.VIDEO, R.drawable.ic_home_video, R.color.chip_video),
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
        binding.homeExit.setOnClickListener {
            Toast.makeText(this, "请长按退出按钮才能退出桌面", Toast.LENGTH_SHORT).show()
        }
        binding.homeExit.setOnLongClickListener {
            showExitConfirm()
            true
        }
        observeMessages()
    }

    /** 构建 2×3 彩色卡通图标卡片网格。 */
    private fun buildCards() {
        val grid: GridLayout = binding.homeGrid
        grid.removeAllViews()

        cards.forEach { card ->
            val view = LayoutInflater.from(this).inflate(R.layout.item_home_card, grid, false)
            view.findViewById<ImageView>(R.id.home_card_icon).setImageResource(card.iconRes)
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
        val intent = when (target) {
            Target.CALL -> Intent(this, CallActivity::class.java)
            Target.VIDEO -> Intent(this, CallActivity::class.java).putExtra("video", true)
            Target.MESSAGE -> Intent(this, MessageActivity::class.java)
            Target.AI -> Intent(this, AssistantActivity::class.java)
            Target.MEDICINE -> Intent(this, MedicationActivity::class.java)
            Target.SETTINGS -> Intent(this, SettingsActivity::class.java)
        }
        startActivity(intent)
    }

    /** 加载本机可启动的应用（排除自己），按名称排序。 */
    private fun loadApps(): List<AppInfo> {
        val pm = packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val seen = mutableSetOf<String>()
        return pm.queryIntentActivities(intent, 0).mapNotNull { ri ->
            val pkg = ri.activityInfo.packageName
            if (pkg == packageName || !seen.add(pkg)) null
            else AppInfo(pkg, ri.loadLabel(pm).toString(), ri.loadIcon(pm))
        }.sortedBy { it.label }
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
            .setPositiveButton("退出") { _, _ -> moveTaskToBack(true) }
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
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
