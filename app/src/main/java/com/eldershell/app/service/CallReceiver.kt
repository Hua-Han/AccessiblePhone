package com.eldershell.app.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.telephony.TelephonyManager
import androidx.core.app.NotificationCompat
import com.eldershell.app.ElderShellApp
import com.eldershell.app.R
import com.eldershell.core.domain.IncomingItem
import com.eldershell.core.domain.ScamDetector
import com.eldershell.core.domain.ScamRisk
import com.eldershell.core.domain.SpeechPriority
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 来电监听（防诈提示）：陌生号码来电时语音播报 + 通知提醒，不阻断长辈决定。
 * 已知联系人（本地导入的）默认无风险。
 */
class CallReceiver : BroadcastReceiver() {

    private val detector = ScamDetector()

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
        if (state != TelephonyManager.EXTRA_STATE_RINGING) return

        @Suppress("DEPRECATION")
        val number = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER) ?: return

        val pending = goAsync()
        ElderShellApp.app.applicationScope.launch {
            try {
                val known = ElderShellApp.app.contactRepository.contacts().first()
                    .any { normalize(it.phone) == normalize(number) }
                val risk = detector.assess(IncomingItem(number, "", known, isCall = true))
                if (risk != ScamRisk.NONE) warn(context.applicationContext, number, risk)
            } finally {
                pending.finish()
            }
        }
    }

    private fun normalize(phone: String?): String = phone?.filter { it.isDigit() } ?: ""

    private fun warn(context: Context, number: String, risk: ScamRisk) {
        val text = if (risk == ScamRisk.HIGH) {
            "陌生号码 $number 来电，可能是诈骗，先别信"
        } else {
            "陌生号码 $number 来电，先别信"
        }
        ElderShellApp.app.speechManager.enqueue(text, SpeechPriority.ANTI_FRAUD, "call_$number")
        postNotification(context, text)
    }

    private fun postNotification(context: Context, text: String) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "来电防诈提醒", NotificationManager.IMPORTANCE_HIGH)
            )
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("来电提醒")
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setAutoCancel(true)
            .build()
        nm.notify(NOTIFY_ID, notification)
    }

    companion object {
        private const val CHANNEL_ID = "call_fraud"
        private const val NOTIFY_ID = 1001
    }
}
