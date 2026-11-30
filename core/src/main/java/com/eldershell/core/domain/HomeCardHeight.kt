package com.eldershell.core.domain

/**
 * 首页卡片高度策略（设计文档第 2.1 / 2.2 节）。
 *
 * 首页必须保持一屏不滚动；字号档 3、4 时压缩卡片高度（104 → 96 → 88dp），
 * 而不是让首页变长。此对象负责「给定字号档 → 首页大卡片高度」的换算。
 */
object HomeCardHeight {
    private val map = mapOf(
        FontScale.STANDARD to 104,
        FontScale.LARGE to 104,
        FontScale.EXTRA_LARGE to 96,
        FontScale.HUGE to 88,
    )

    /** 最小卡片高度（dp），保证触控目标与可读性。 */
    const val MIN_CARD_HEIGHT = 88

    fun forScale(scale: FontScale): Int = map[scale] ?: MIN_CARD_HEIGHT

    /** 首页主按钮数量（设计文档 P01：2 列 × 3 行）。 */
    const val HOME_CARD_COUNT = 6

    /**
     * 首页内容是否能在给定画布高度内一屏放下。
     * 简化模型：状态栏 + 6 卡片(2×3) + 所有软件入口 + 间距。
     * 供 UI 层在极端小屏/超大字号时做兜底判断。
     */
    fun fitsOneScreen(canvasHeightDp: Int, scale: FontScale, statusBarDp: Int = 72, allAppsDp: Int = 72, gapsDp: Int = 64): Boolean {
        val cardH = forScale(scale)
        val total = statusBarDp + 3 * cardH + allAppsDp + gapsDp
        return total <= canvasHeightDp
    }
}
