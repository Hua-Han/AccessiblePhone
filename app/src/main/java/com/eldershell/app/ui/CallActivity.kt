package com.eldershell.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.widget.GridLayout
import android.widget.TextView
import android.widget.Toast
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.eldershell.app.ElderShellApp
import com.eldershell.app.R
import com.eldershell.app.databinding.ActivityCallBinding
import com.eldershell.app.perm.PermissionManager
import com.eldershell.app.service.VideoGuideService
import com.eldershell.core.domain.Contact
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 照片拨号页：展示已导入的联系人（紧急优先），点头像一键拨号；
 * 支持从系统通讯录批量导入；视频模式调起微信并弹出悬浮引导层。
 */
class CallActivity : BaseActivity() {

    private lateinit var binding: ActivityCallBinding
    private val repo get() = ElderShellApp.app.contactRepository
    private var videoMode = false
    private var pendingDial: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCallBinding.inflate(layoutInflater)
        setContentView(binding.root)

        videoMode = intent.getBooleanExtra("video", false)
        binding.callTitle.text = if (videoMode) "和谁视频？" else "给谁打电话？"
        binding.callAdd.setOnClickListener {
            startActivity(Intent(this, ContactEditActivity::class.java))
        }
        binding.callImport.setOnClickListener { importFromSystemContacts() }
        binding.callBack.setOnClickListener { finish() }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                repo.contacts().collect { renderContacts(it) }
            }
        }
    }

    private fun renderContacts(contacts: List<Contact>) {
        val grid: GridLayout = binding.callGrid
        grid.removeAllViews()
        val empty = contacts.isEmpty()
        binding.callEmpty.visibility = if (empty) View.VISIBLE else View.GONE
        binding.callGrid.visibility = if (empty) View.GONE else View.VISIBLE
        if (empty) return
        contacts.forEach { c -> grid.addView(makeContactCard(c)) }
    }

    private fun makeContactCard(c: Contact): View {
        val view = LayoutInflater.from(this).inflate(R.layout.item_contact_card, binding.callGrid, false)
        view.findViewById<TextView>(R.id.contact_avatar).text = c.placeholderChar.toString()
        view.findViewById<TextView>(R.id.contact_name).text = c.name
        view.contentDescription = "给${c.name}打电话"
        view.setOnClickListener { onContactTap(c) }
        view.layoutParams = GridLayout.LayoutParams().apply {
            width = 0
            height = dp(150)
            columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
        }
        return view
    }

    private fun onContactTap(c: Contact) {
        if (videoMode) {
            startWeChatVideo(c)
            return
        }
        val phone = c.phone
        if (phone.isNullOrBlank()) {
            Toast.makeText(this, "这个联系人没有电话", Toast.LENGTH_LONG).show()
            return
        }
        if (PermissionManager.has(this, Manifest.permission.CALL_PHONE)) {
            dial(phone)
        } else {
            pendingDial = phone
            PermissionManager.request(this, PermissionManager.CALL_PHONE, REQ_CALL)
        }
    }

    private fun importFromSystemContacts() {
        if (!PermissionManager.has(this, Manifest.permission.READ_CONTACTS)) {
            PermissionManager.request(this, PermissionManager.READ_CONTACTS, REQ_CONTACTS)
            return
        }
        doImport()
    }

    private fun doImport() {
        val imported = readSystemContacts()
        if (imported.isEmpty()) {
            Toast.makeText(this, "系统通讯录里没有联系人", Toast.LENGTH_LONG).show()
            return
        }
        ElderShellApp.app.applicationScope.launch {
            val existing = repo.contacts().first().mapNotNull { normalize(it.phone) }.toSet()
            val toAdd = imported.filter { normalize(it.phone) !in existing }
            if (toAdd.isNotEmpty()) repo.addAll(toAdd)
            withContext(Dispatchers.Main) {
                Toast.makeText(this@CallActivity, "已导入 ${toAdd.size} 个联系人", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun readSystemContacts(): List<Contact> {
        val result = mutableListOf<Contact>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
        )
        contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection, null, null, null,
        )?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            while (cursor.moveToNext()) {
                val name = cursor.getString(nameIdx) ?: continue
                val phone = cursor.getString(numIdx) ?: continue
                result.add(Contact(id = 0L, name = name, photoUri = null, phone = phone, wxId = null, isEmergency = false, sortOrder = 0))
            }
        }
        return result
    }

    private fun normalize(phone: String?): String = phone?.filter { it.isDigit() } ?: ""

    private fun dial(number: String) {
        startActivity(Intent(Intent.ACTION_CALL, Uri.parse("tel:$number")))
    }

    /**
     * 微信半自动视频：先弹悬浮引导层（有悬浮窗权限时），再调起微信。
     * 微信无官方直连接口，这里是「把 6 步压到 2 步」的可靠实现。
     */
    private fun startWeChatVideo(c: Contact) {
        val launch = packageManager.getLaunchIntentForPackage(WECHAT_PKG)
        if (launch == null) {
            Toast.makeText(this, "还没安装微信，请先安装", Toast.LENGTH_LONG).show()
            return
        }
        if (Settings.canDrawOverlays(this)) {
            startService(Intent(this, VideoGuideService::class.java).putExtra(VideoGuideService.EXTRA_NAME, c.name))
        } else {
            Toast.makeText(this, "请在微信里点「${c.name}」→ 点绿色的「视频通话」按钮", Toast.LENGTH_LONG).show()
        }
        startActivity(launch)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        val granted = grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED
        when (requestCode) {
            REQ_CALL -> if (granted) { pendingDial?.let { dial(it) }; pendingDial = null }
            REQ_CONTACTS -> if (granted) doImport()
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    companion object {
        private const val REQ_CALL = 1001
        private const val REQ_CONTACTS = 1002
        private const val WECHAT_PKG = "com.tencent.mm"
    }
}
