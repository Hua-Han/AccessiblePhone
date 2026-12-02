package com.eldershell.app.ui

import android.content.Intent
import android.graphics.drawable.Drawable
import android.os.Bundle
import androidx.recyclerview.widget.GridLayoutManager
import com.eldershell.app.databinding.ActivityAllAppsBinding

/** 已安装应用信息。 */
data class AppInfo(val pkg: String, val label: String, val icon: Drawable)

/** 不常用系统软件包名：在「全部应用 / 所有软件」里隐藏。 */
val HIDDEN_PACKAGES = setOf(
    "com.hihonor.appmarket",          // 应用市场
    "com.hihonor.android.thememanager", // 主题
    "com.hihonor.gamecenter",         // 游戏中心
    "com.hihonor.vmall",              // 荣耀商城
    "com.hihonor.email",              // 邮箱
    "com.hihonor.compass",            // 指南针
    "com.hihonor.screenrecorder",     // 录屏
    "com.hihonor.android.clone",      // 手机克隆
    "com.hihonor.parentcontrol",      // 家长控制
    "com.hihonor.tips",               // 玩机技巧
    "com.hihonor.privatespace",       // 隐私空间
    "com.hihonor.parallelspace",      // 平行空间
    "com.hihonor.dz.reader",          // 阅读
    "com.hihonor.videoeditor",        // 视频剪辑
    "com.hihonor.quickgame",          // 快游戏
    "com.hihonor.smartiot",           // 智慧生活
    "com.hihonor.wallet",             // 钱包
    "com.hihonor.hncloud",            // 云空间
    "com.hihonor.assistant",          // 智慧助手(YOYO)
    "com.hihonor.HnMultiScreenShot",  // 多屏协同
    "com.hihonor.health",             // 运动健康
    "com.android.stk",                // SIM卡应用
    "com.hihonor.id",                 // 我的荣耀
    "com.android.documentsui",        // 文件
    "com.hihonor.filemanager",        // 文件管理
    "cn.honor.qinxuan",               // 荣耀亲选
    "com.honor.quickgamecenter",      // 荣耀小游戏
    "com.hihonor.quickengine",        // 荣耀快服务
    "com.hihonor.hnoffice",           // 荣耀文档
    "com.hihonor.magichome",          // 荣耀智慧空间
    "com.hihonor.auto",               // 荣耀车联
    "com.hihonor.hnvideoplayer",      // 视频
)

/** 常用软件包名（置顶顺序，排最前）。 */
val PINNED_PACKAGES = listOf(
    "com.tencent.mm",                 // 微信
    "com.hihonor.camera",             // 相机
    "com.hihonor.photos",             // 图库
    "com.ss.android.ugc.aweme",       // 抖音
)

/** 置顶的按名单顺序排最前，其余按名称排序（隐藏的已在加载时过滤掉）。 */
fun orderApps(apps: List<AppInfo>): List<AppInfo> {
    val pinned = PINNED_PACKAGES.mapNotNull { pkg -> apps.firstOrNull { it.pkg == pkg } }
    val rest = apps.filterNot { it.pkg in PINNED_PACKAGES }.sortedBy { it.label }
    return pinned + rest
}

/**
 * 「所有软件」：列出本机可启动的应用（排除自己），点图标打开。
 */
class AllAppsActivity : BaseActivity() {

    private lateinit var binding: ActivityAllAppsBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAllAppsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.allAppsGrid.layoutManager = GridLayoutManager(this, 2)
        binding.allAppsGrid.adapter = AppAdapter(loadApps()) { launch(it.pkg) }
        binding.allAppsBack.setOnClickListener { finish() }
    }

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

    private fun launch(pkg: String) {
        packageManager.getLaunchIntentForPackage(pkg)?.let { startActivity(it) }
    }
}
