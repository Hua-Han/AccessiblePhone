package com.eldershell.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.widget.GridLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.eldershell.app.ElderShellApp
import com.eldershell.app.R
import com.eldershell.app.databinding.ActivityCallBinding
import com.eldershell.app.perm.PermissionManager
import com.eldershell.app.service.VideoGuideService
import com.eldershell.core.domain.Contact
import com.eldershell.core.domain.SpeechPriority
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
        binding.callScroll.visibility = if (empty) View.GONE else View.VISIBLE
        if (empty) return
        contacts.forEachIndexed { index, c -> grid.addView(makeContactCard(c, index)) }
    }

    private fun makeContactCard(c: Contact, index: Int): View {
        val view = LayoutInflater.from(this).inflate(R.layout.item_contact_card, binding.callGrid, false)
        val avatar = view.findViewById<TextView>(R.id.contact_avatar)
        avatar.text = c.placeholderChar.toString()
        avatar.backgroundTintList = ColorStateList.valueOf(avatarColor(index))
        view.findViewById<TextView>(R.id.contact_name).text = c.name
        view.findViewById<TextView>(R.id.contact_phone).text = c.phone?.takeIf { it.isNotBlank() } ?: "没存电话"
        val badge = view.findViewById<TextView>(R.id.contact_badge)
        badge.visibility = if (c.isEmergency) View.VISIBLE else View.GONE
        view.contentDescription = "给${c.name}打电话"
        view.setOnClickListener { onContactTap(c) }
        view.layoutParams = GridLayout.LayoutParams().apply {
            width = 0
            height = dp(158)
            columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
        }
        return view
    }

    /** 给不同联系人轮换头像底色，方便一眼区分。 */
    private fun avatarColor(index: Int): Int {
        val palette = intArrayOf(
            0xFF2E5BFF.toInt(), // 蓝
            0xFF17B26A.toInt(), // 绿
            0xFF7A5CFF.toInt(), // 紫
            0xFFE8A23B.toInt(), // 橙
            0xFFE03C41.toInt(), // 红
            0xFF12A5A5.toInt(), // 青
        )
        return palette[index % palette.size]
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
        confirmCall(c, phone)
    }

    /** 打电话前先确认，避免误触：弹窗 + 语音播报，绿勾拨号、红叉取消。 */
    private fun confirmCall(c: Contact, phone: String) {
        ElderShellApp.app.speechManager.enqueue(
            "打电话给${c.name}，确定吗？",
            SpeechPriority.FEEDBACK,
            owner = speechOwner,
        )

        val view = LayoutInflater.from(this).inflate(R.layout.dialog_call_confirm, null)
        view.findViewById<TextView>(R.id.confirm_name).text = c.name
        view.findViewById<TextView>(R.id.confirm_phone).text = phone

        val dialog = AlertDialog.Builder(this).setView(view).create()
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        view.findViewById<View>(R.id.confirm_ok).setOnClickListener {
            dialog.dismiss()
            requestDial(phone)
        }
        view.findViewById<View>(R.id.confirm_cancel).setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    private fun requestDial(phone: String) {
        if (PermissionManager.has(this, Manifest.permission.CALL_PHONE)) {
            dial(phone)
        } else {
            pendingDial = phone
            PermissionManager.request(this, PermissionManager.CALL_PHONE, REQ_CALL)
        }
    }

    override fun onResume() {
        super.onResume()
        // 回到本页时，若已授权，自动同步系统通讯录（删改后及时更新）。
        if (PermissionManager.has(this, Manifest.permission.READ_CONTACTS)) {
            syncFromSystem(showToast = false)
        }
    }

    private fun importFromSystemContacts() {
        if (!PermissionManager.has(this, Manifest.permission.READ_CONTACTS)) {
            PermissionManager.request(this, PermissionManager.READ_CONTACTS, REQ_CONTACTS)
            return
        }
        syncFromSystem(showToast = true)
    }

    private fun syncFromSystem(showToast: Boolean) {
        val system = readSystemContacts()
        ElderShellApp.app.applicationScope.launch {
            val manual = repo.contacts().first().filter { !it.fromSystem }
            repo.replaceAll(manual + system)
            if (showToast) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@CallActivity, "已同步 ${system.size} 个联系人", Toast.LENGTH_LONG).show()
                }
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
                result.add(Contact(id = 0L, name = name, photoUri = null, phone = phone, wxId = null, isEmergency = false, fromSystem = true, sortOrder = 0))
            }
        }
        return result
    }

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
            REQ_CONTACTS -> if (granted) syncFromSystem(showToast = true)
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    companion object {
        private const val REQ_CALL = 1001
        private const val REQ_CONTACTS = 1002
        private const val WECHAT_PKG = "com.tencent.mm"
    }
}
