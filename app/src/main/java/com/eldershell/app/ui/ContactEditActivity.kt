package com.eldershell.app.ui

import android.os.Bundle
import android.widget.Toast
import com.eldershell.app.ElderShellApp
import com.eldershell.app.databinding.ActivityContactEditBinding
import com.eldershell.core.domain.Contact
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 添加联系人（自主导入）：姓名 + 电话 + 是否紧急，保存到 DataStore。
 * 照片选图/拍照与系统通讯录批量导入在后续里程碑补齐。
 */
class ContactEditActivity : BaseActivity() {

    private lateinit var binding: ActivityContactEditBinding
    private val repo get() = ElderShellApp.app.contactRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityContactEditBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.editEmergency.setOnClickListener { toggleEmergency() }
        binding.editSave.setOnClickListener { save() }
        binding.editBack.setOnClickListener { finish() }
    }

    private fun toggleEmergency() {
        val selected = !binding.editEmergency.isSelected
        binding.editEmergency.isSelected = selected
        binding.editEmergency.text = if (selected) "★ 紧急联系人（排最前）" else "普通联系人"
    }

    private fun save() {
        val name = binding.editName.text?.toString()?.trim().orEmpty()
        if (name.isEmpty()) {
            Toast.makeText(this, "请填写姓名", Toast.LENGTH_LONG).show()
            return
        }
        val phone = binding.editPhone.text?.toString()?.trim().orEmpty()
        if (phone.isEmpty()) {
            Toast.makeText(this, "请填写电话", Toast.LENGTH_LONG).show()
            return
        }

        val contact = Contact(
            id = 0L,
            name = name,
            photoUri = null,
            phone = phone,
            wxId = null,
            isEmergency = binding.editEmergency.isSelected,
            sortOrder = 0,
        )

        ElderShellApp.app.applicationScope.launch {
            repo.add(contact)
            withContext(Dispatchers.Main) {
                Toast.makeText(this@ContactEditActivity, "已保存联系人", Toast.LENGTH_LONG).show()
                finish()
            }
        }
    }
}
