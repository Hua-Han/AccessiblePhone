package com.eldershell.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager
import com.eldershell.core.domain.IncomingItem
import com.eldershell.core.domain.ScamDetector
import com.eldershell.core.domain.ScamRisk

/**
 * 来电监听（设计文档 F7 防诈提示）。
 *
 * 识别陌生号码来电，给出风险提醒（不阻断长辈决定）。
 * 已知联系人默认无风险。
 */
class CallReceiver : BroadcastReceiver() {

    private val detector = ScamDetector()

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return

        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
        val number = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER) ?: return

        if (state != TelephonyManager.EXTRA_STATE_RINGING) return

        // V1 简化：陌生号码一律 LOW 风险；已知联系人判断后续接通讯录
        val risk = detector.assess(
            IncomingItem(sender = number, content = "", isKnownContact = false, isCall = true)
        )
        if (risk != ScamRisk.NONE) {
            android.util.Log.d("CallReceiver", "陌生来电提醒: $number ($risk)")
        }
    }
}
