package com.eldershell.app.ui

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.Button
import android.widget.GridLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.eldershell.app.R
import com.eldershell.app.databinding.ActivityMainBinding
import com.eldershell.core.domain.FontScale
import com.eldershell.core.domain.HomeCardHeight
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 替换式桌面（Launcher）：开机默认桌面。
 *
 * 首页只放 6 个超大按钮（2×3）+ 一个「所有软件」入口，一屏不滚动。
 * 所有卡片都有 contentDescription，支持 TalkBack 读屏。
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var fontScale: FontScale = FontScale.DEFAULT

    /** 首页 6 个卡片的（文案, 读屏名, 目标页面）定义。 */
    private data class HomeCard(val label: String, val desc: String, val target: Target)

    private enum class Target { CALL, VIDEO, MESSAGE, AI, MEDICINE, SETTINGS }

    private val cards = listOf(
        HomeCard("打电话", "打电话，点开看联系人照片拨号", Target.CALL),
        HomeCard("视频通话", "视频通话，和亲人开视频", Target.VIDEO),
        HomeCard("看消息", "看消息，听微信消息", Target.MESSAGE),
        HomeCard("问 AI", "问 AI，按住说话问问题", Target.AI),
        HomeCard("吃药提醒", "吃药提醒，到点提醒吃药", Target.MEDICINE),
        HomeCard("设置", "设置，调字号和联系人家属", Target.SETTINGS),
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        buildCards()
        updateClock()
        binding.homeAllApps.setOnClickListener { openAllApps() }
    }

    /** 按字号档 + 首页卡片高度策略构建 2×3 卡片网格。 */
    private fun buildCards() {
        val grid: GridLayout = binding.homeGrid
        grid.removeAllViews()
        val cardHeightDp = HomeCardHeight.forScale(fontScale)

        cards.forEach { card ->
            val view = LayoutInflater.from(this)
                .inflate(R.layout.item_home_card, grid, false) as Button
            val lp = GridLayout.LayoutParams()
            lp.width = 0
            lp.height = dp(cardHeightDp)
            lp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
            view.layoutParams = lp
            view.text = card.label
            view.contentDescription = card.desc
            view.setOnClickListener { onCardClick(card.target) }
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

    private fun openAllApps() {
        // 打开系统应用列表（所有软件）
        val intent = Intent(Intent.ACTION_MAIN)
        intent.addCategory(Intent.CATEGORY_LAUNCHER)
        startActivity(intent)
    }

    private fun updateClock() {
        val sdf = SimpleDateFormat("HH:mm", Locale.getDefault())
        binding.homeClock.text = sdf.format(Date())
    }

    private fun dp(v: Int): Int =
        (v * resources.displayMetrics.density).toInt()
}
