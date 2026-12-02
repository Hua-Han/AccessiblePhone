package com.eldershell.app.tts

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.eldershell.core.domain.SpeechItem
import com.eldershell.core.domain.SpeechPriority
import com.eldershell.core.domain.SpeechQueue
import java.util.Locale

/**
 * 统一语音播报管理器：把 core 的 [SpeechQueue] 接到安卓 [TextToSpeech] 上。
 * 来电/用药/拦截/消息等各处只需 enqueue()，由本类按优先级顺序发声。
 *
 * 支持「按页面归属中断」：页面退出或重新提问时调 [stopOwner]，
 * 只停掉那一页发起的播报，正在念的那句也会立刻被打断。
 */
class SpeechManager(context: Context) : TextToSpeech.OnInitListener {

    private val appContext = context.applicationContext
    private val queue = SpeechQueue()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null

    @Volatile private var ready = false
    @Volatile private var speaking = false

    /** 当前正在念的那条属于谁（null 表示系统级播报）。 */
    @Volatile private var currentOwner: String? = null

    /**
     * 代次。每次强制中断都 +1，挂在线程里的旧回调（onDone/onError）代次对不上就直接丢弃，
     * 否则被 stop() 打断的那句迟到的 onDone 会把下一条误当成已完成而从队列里删掉。
     */
    @Volatile private var generation = 0

    init {
        tts = TextToSpeech(appContext, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val engine = tts ?: return
            engine.language = Locale.CHINA
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}

                override fun onDone(utteranceId: String?) {
                    finishAndNext(utteranceId)
                }

                @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
                override fun onError(utteranceId: String?) {
                    finishAndNext(utteranceId)
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    finishAndNext(utteranceId)
                }

                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                    // 主动 stop 之后的收尾已经由 stopOwner 处理，这里不重复消费队列
                }
            })
            ready = true
            speakNext()
        } else {
            ready = false
        }
    }

    /**
     * 加入一条待播报语音，按 [SpeechPriority] 排队。
     *
     * @param owner 发起方（一般传页面类名）。页面退出时同 owner 的播报会被一起停掉；
     *              系统级播报（吃药、来电）传 null。
     */
    fun enqueue(
        text: String,
        priority: SpeechPriority,
        dedupeKey: String? = null,
        owner: String? = null,
    ) {
        if (text.isBlank()) return
        val item = SpeechItem(
            id = "${System.currentTimeMillis()}_${text.hashCode()}",
            text = text,
            priority = priority,
            dedupeKey = dedupeKey,
            createdAtMs = System.currentTimeMillis(),
            owner = owner,
        )
        queue.enqueue(item)
        speakNext()
    }

    /**
     * 停掉某个页面发起的播报：队列里属于它的全部撤掉，
     * 如果正在念的也是它的，立刻打断并接着播下一条（可能是别的页面的）。
     */
    fun stopOwner(owner: String) {
        queue.removeByOwner(owner)
        if (currentOwner != owner) return

        // 正在念的就是它，强制打断
        generation++
        tts?.stop()
        speaking = false
        currentOwner = null
        // TextToSpeech.stop() 是异步的，紧接着 speak() 有可能被这次 stop 一起吞掉，
        // 所以推迟一帧再开口。
        mainHandler.post { speakNext() }
    }

    /** 全部停掉（退出应用、或用户明确要求安静时）。 */
    fun stopAll() {
        generation++
        queue.clear()
        tts?.stop()
        speaking = false
        currentOwner = null
    }

    private fun finishAndNext(utteranceId: String?) {
        // 代次对不上 = 这是被主动打断的旧回调，忽略
        if (!belongsToCurrentGeneration(utteranceId)) return
        queue.ack()
        speaking = false
        currentOwner = null
        speakNext()
    }

    private fun belongsToCurrentGeneration(utteranceId: String?): Boolean {
        val prefix = utteranceId?.substringBefore('#') ?: return false
        return prefix.toIntOrNull() == generation
    }

    private fun speakNext() {
        if (!ready || speaking) return
        val item = queue.peek() ?: return
        speaking = true
        currentOwner = item.owner
        tts?.speak(item.text, TextToSpeech.QUEUE_FLUSH, null, "$generation#${item.id}")
    }

    fun shutdown() {
        stopAll()
        tts?.shutdown()
        tts = null
        ready = false
    }
}
