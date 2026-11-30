package com.eldershell.app.tts

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.eldershell.core.domain.SpeechItem
import com.eldershell.core.domain.SpeechPriority
import com.eldershell.core.domain.SpeechQueue
import java.util.Locale

/**
 * 统一语音播报管理器：把 core 的 [SpeechQueue] 接到安卓 [TextToSpeech] 上。
 * 来电/用药/拦截/消息等各处只需 enqueue()，由本类按优先级顺序发声。
 */
class SpeechManager(context: Context) : TextToSpeech.OnInitListener {

    private val appContext = context.applicationContext
    private val queue = SpeechQueue()
    private var tts: TextToSpeech? = null

    @Volatile private var ready = false
    @Volatile private var speaking = false

    init {
        tts = TextToSpeech(appContext, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val engine = tts ?: return
            engine.language = Locale.CHINA
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) = finishAndNext()
                @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
                override fun onError(utteranceId: String?) = finishAndNext()
            })
            ready = true
            speakNext()
        } else {
            ready = false
        }
    }

    /** 加入一条待播报语音，按 [SpeechPriority] 排队。 */
    fun enqueue(text: String, priority: SpeechPriority, dedupeKey: String? = null) {
        if (text.isBlank()) return
        val item = SpeechItem(
            id = "${System.currentTimeMillis()}_${text.hashCode()}",
            text = text,
            priority = priority,
            dedupeKey = dedupeKey,
            createdAtMs = System.currentTimeMillis(),
        )
        queue.enqueue(item)
        speakNext()
    }

    private fun finishAndNext() {
        queue.ack()
        speaking = false
        speakNext()
    }

    private fun speakNext() {
        if (!ready || speaking) return
        val item = queue.peek() ?: return
        speaking = true
        tts?.speak(item.text, TextToSpeech.QUEUE_FLUSH, null, item.id)
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        ready = false
    }
}
