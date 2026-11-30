package com.eldershell.core.domain

/**
 * 误触判定器（设计文档第 2.3 节「误触判定」）。
 *
 * 规则：
 * 1. 触点停留 < [tapDurationThresholdMs] 视为误碰，不响应；
 * 2. 同一按钮 [debounceWindowMs] 内重复触发只算一次；
 * 3. 连续 [rapidTapCount] 次快速点击不同位置 → 提示「您是不是不小心碰到了？」
 *
 * 纯逻辑、无状态依赖外部时钟，所有时间由调用方传入 [nowMs]，便于单元测试。
 */
class MisTouchDetector(
    private val tapDurationThresholdMs: Long = 80L,
    private val debounceWindowMs: Long = 800L,
    private val rapidTapCount: Int = 3,
    private val rapidTapWindowMs: Long = 1500L,
) {
    /** 记录每个控件最近一次有效触发的时间，用于去重。 */
    private val lastTriggerAt = mutableMapOf<Any, Long>()

    /** 最近一次「快速点击」序列的起始时间与计数。 */
    private var rapidSeqStart = 0L
    private var rapidSeqCount = 0

    /**
     * 处理一次按下（ACTION_DOWN）与抬起（ACTION_UP）之间的完整点击。
     *
     * @param controlId 控件标识（用于去重）
     * @param downMs    按下时间
     * @param upMs      抬起时间
     * @return 判定结果
     */
    fun onTap(controlId: Any, downMs: Long, upMs: Long): TapResult {
        val duration = upMs - downMs

        // 规则 1：触点停留太短，视为误碰
        if (duration < tapDurationThresholdMs) {
            return TapResult.Ignored(reason = TapResult.IgnoreReason.TOO_SHORT)
        }

        // 规则 2：同一按钮在去抖窗口内重复触发
        val last = lastTriggerAt[controlId]
        if (last != null && upMs - last < debounceWindowMs) {
            return TapResult.Ignored(reason = TapResult.IgnoreReason.DUPLICATE)
        }

        // 记录本次触发
        lastTriggerAt[controlId] = upMs

        // 规则 3：连续快速点击不同位置
        if (upMs - rapidSeqStart > rapidTapWindowMs) {
            rapidSeqStart = upMs
            rapidSeqCount = 1
        } else {
            rapidSeqCount++
        }

        if (rapidSeqCount >= rapidTapCount) {
            rapidSeqCount = 0
            return TapResult.Triggered(rapidTapsDetected = true)
        }

        return TapResult.Triggered(rapidTapsDetected = false)
    }
}

/**
 * 点击判定结果。
 */
sealed class TapResult {
    /** 被忽略的点击，附原因。 */
    data class Ignored(val reason: IgnoreReason) : TapResult()

    /** 正常触发；[rapidTapsDetected] 为 true 时表示检测到连续快速点击。 */
    data class Triggered(val rapidTapsDetected: Boolean) : TapResult()

    enum class IgnoreReason { TOO_SHORT, DUPLICATE }
}
