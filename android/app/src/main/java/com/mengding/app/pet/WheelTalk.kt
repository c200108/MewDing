package com.mengding.app.pet

import android.graphics.Rect
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeProvider
import com.mengding.app.logic.tr

/** 转盘是画出来的，给读屏（TalkBack）每一格报名字、能点。用系统自带的虚拟节点，不另加库 */
@Suppress("DEPRECATION")
class WheelTalk(
    private val host: View, private val wheel: () -> WheelLayout.Wheel?, private val items: () -> List<WheelMenu.Item>,
    private val density: Float, private val onPick: (Int) -> Unit,
) : View.AccessibilityDelegate() {
    /** 读屏现在停在哪一格 */
    private var focused = -1
    private var hovered = -1

    private val nodes = object : AccessibilityNodeProvider() {
        override fun createAccessibilityNodeInfo(id: Int): AccessibilityNodeInfo? {
            if (id == HOST_VIEW_ID) return AccessibilityNodeInfo.obtain(host).also { n ->
                host.onInitializeAccessibilityNodeInfo(n)
                if (wheel() != null) items().indices.forEach { n.addChild(host, it) }
            }
            val w = wheel() ?: return null
            val it = items().getOrNull(id) ?: return null
            return AccessibilityNodeInfo.obtain(host, id).apply {
                setParent(host); packageName = host.context.packageName; className = "android.widget.Button"
                contentDescription = label(it)
                val (x, y) = w.center(id); val r = 22 * w.k
                val box = Rect(((x - r) * density).toInt(), ((y - r) * density).toInt(), ((x + r) * density).toInt(), ((y + r) * density).toInt())
                setBoundsInParent(box)
                val at = IntArray(2); host.getLocationOnScreen(at); box.offset(at[0], at[1]); setBoundsInScreen(box)
                isEnabled = true; isVisibleToUser = true; isClickable = true; isFocusable = true
                isAccessibilityFocused = focused == id
                addAction(AccessibilityNodeInfo.ACTION_CLICK)
                addAction(if (focused == id) AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS else AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)
            }
        }

        override fun performAction(id: Int, action: Int, args: Bundle?): Boolean {
            if (id == HOST_VIEW_ID) return host.performAccessibilityAction(action, args)
            when (action) {
                AccessibilityNodeInfo.ACTION_CLICK -> onPick(id)
                AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS -> { if (focused == id) return false; focused = id; send(id, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED) }
                AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS -> { if (focused != id) return false; focused = -1; send(id, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUS_CLEARED) }
                else -> return false
            }
            return true
        }
    }

    private fun label(it: WheelMenu.Item) = if (it.lock != null) tr("{0}，还没学会，要 {1}", it.label, it.lock) else if (it.more) tr("{0}，点开还有更多", it.label) else it.label

    private fun on() = host.context.getSystemService(AccessibilityManager::class.java)?.isEnabled == true

    private fun send(id: Int, type: Int) {
        if (!on()) return
        val e = AccessibilityEvent.obtain(type)
        e.packageName = host.context.packageName; e.className = "android.widget.Button"
        items().getOrNull(id)?.let { e.contentDescription = label(it) }
        e.setSource(host, id)
        host.parent?.requestSendAccessibilityEvent(host, e)
    }

    /** 转盘开了或收了：让读屏重新看有哪些格子 */
    fun refresh() {
        focused = -1; hovered = -1
        if (!on()) return
        val e = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED)
        e.contentChangeTypes = AccessibilityEvent.CONTENT_CHANGE_TYPE_SUBTREE
        host.sendAccessibilityEventUnchecked(e)
    }

    /** 读屏开着时手指在屏幕上摸：摸到哪格报哪格 */
    fun hover(e: MotionEvent): Boolean {
        val w = wheel() ?: return false
        if (!on()) return false
        val id = if (e.action == MotionEvent.ACTION_HOVER_EXIT) -1 else w.hit(e.x / density, e.y / density).let { if (it < items().size) it else -1 }
        if (id != hovered) {
            if (hovered >= 0) send(hovered, AccessibilityEvent.TYPE_VIEW_HOVER_EXIT)
            if (id >= 0) send(id, AccessibilityEvent.TYPE_VIEW_HOVER_ENTER)
            hovered = id
        }
        return id >= 0
    }

    override fun getAccessibilityNodeProvider(v: View): AccessibilityNodeProvider? = if (wheel() != null) nodes else null
}
