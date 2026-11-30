package com.eldershell.core.domain

/**
 * 全屏浮层调度器（设计文档硬规则：屏幕上同时最多一个全屏浮层）。
 *
 * 优先级（高到低）：来电 > 用药 > 拦截 > 防诈 > AI > 消息。
 *
 * 当更高优先级的浮层需要弹出时，当前较低优先级浮层让位；
 * 低优先级浮层不能抢占当前显示的高优先级浮层。
 */
enum class OverlayKind(val rank: Int) {
    CALL(6),      // 来电接听
    MEDICATION(5),// 用药提醒
    INTERCEPT(4), // 广告拦截确认
    SCAM(3),      // 防诈骗提示
    AI(2),        // AI 对话
    MESSAGE(1),   // 消息朗读
}

class OverlayDispatcher {

    /** 当前正在显示的浮层，null 表示没有浮层。 */
    private var current: OverlayKind? = null

    /** 当前显示的是哪个浮层。 */
    fun current(): OverlayKind? = current

    /**
     * 请求显示一个浮层。
     * @return 是否允许显示（true 表示该浮层成为当前浮层）。
     */
    fun requestShow(kind: OverlayKind): Boolean {
        val cur = current
        // 没有浮层，直接显示
        if (cur == null) {
            current = kind
            return true
        }
        // 已有浮层：只有更高优先级才能抢占
        if (kind.rank > cur.rank) {
            current = kind
            return true
        }
        // 同优先级：允许刷新（例如来电后再次来电）
        if (kind == cur) return true
        // 低优先级不能抢占
        return false
    }

    /**
     * 关闭一个浮层。只有关闭的是当前显示的浮层才真正清空，
     * 否则（例如被抢占后）调用方关闭已让位的浮层不应影响当前浮层。
     */
    fun dismiss(kind: OverlayKind) {
        if (current == kind) current = null
    }

    /** 关闭所有浮层。 */
    fun dismissAll() {
        current = null
    }
}
