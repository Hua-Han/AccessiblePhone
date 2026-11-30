package com.eldershell.app.ui

import android.content.Intent
import android.graphics.drawable.Drawable
import android.os.Bundle
import androidx.recyclerview.widget.GridLayoutManager
import com.eldershell.app.databinding.ActivityAllAppsBinding

/** 已安装应用信息。 */
data class AppInfo(val pkg: String, val label: String, val icon: Drawable)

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
        return pm.queryIntentActivities(intent, 0).mapNotNull { ri ->
            val pkg = ri.activityInfo.packageName
            if (pkg == packageName || !seen.add(pkg)) null
            else AppInfo(pkg, ri.loadLabel(pm).toString(), ri.loadIcon(pm))
        }.sortedBy { it.label }
    }

    private fun launch(pkg: String) {
        packageManager.getLaunchIntentForPackage(pkg)?.let { startActivity(it) }
    }
}
