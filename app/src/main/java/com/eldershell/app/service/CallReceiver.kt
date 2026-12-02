package com.eldershell.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager
import com.eldershell.app.ElderShellApp
import com.eldershell.core.domain.SpeechPriority
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 来电监听：来电时语音播报来电者。
 * - 已知联系人：播报「{姓名}给您来电了」
 * - 陌生号码：播报「陌生号码给您来电了」
 */
class CallReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
        if (state != TelephonyManager.EXTRA_STATE_RINGING) return

        @Suppress("DEPRECATION")
        val number = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER) ?: return

        // 同一号码短时间重复 RINGING 去重，避免一次来电播两遍
        val now = System.currentTimeMillis()
        if (number == lastNumber && now - lastTime < DEDUPE_MS) return
        lastNumber = number
        lastTime = now

        val pending = goAsync()
        ElderShellApp.app.applicationScope.launch {
            try {
                val contacts = ElderShellApp.app.contactRepository.contacts().first()
                val matched = contacts.firstOrNull { normalize(it.phone) == normalize(number) }
                val text = if (matched != null) "${matched.name}给您来电了" else "陌生号码给您来电了"
                ElderShellApp.app.speechManager.enqueue(text, SpeechPriority.INCOMING_CALL)
            } finally {
                pending.finish()
            }
        }
    }

    private fun normalize(phone: String?): String = phone?.filter { it.isDigit() } ?: ""

    companion object {
        private const val DEDUPE_MS = 3000L
        private var lastNumber: String? = null
        private var lastTime = 0L
    }
}
