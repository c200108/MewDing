package com.mengding.app.pet

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.AccelerateInterpolator
import android.view.animation.OvershootInterpolator
import com.mengding.app.data.Store
import com.mengding.app.logic.PetSim
import com.mengding.app.logic.tr
import com.mengding.app.ui.AppFonts
import com.mengding.app.ui.BubbleSkins
import com.mengding.app.ui.StyleTrial
import kotlin.math.ceil
import kotlin.math.hypot

/**
 * 桌面宠物长按打开的转盘，单独一个窗口，垫在宠物窗口下面。
 * 先加它、再加宠物，宠物就一直叠在上面；所以平时不拿掉，只缩成一个点、点不到，打开时才铺满屏幕（点转盘以外的地方就收起）。
 * 宠物窗口始终只有宠物那么大：按着宠物的那根手指归宠物窗口管，由它转交到 [touch]。
 */
@SuppressLint("ViewConstructor")
class WheelWindow(private val ctx: Context, private val wm: WindowManager, private val density: Float, private val petPx: Int, private val host: Host) : View(ctx) {
    interface Host {
        /** 整个屏幕（像素） */
        fun full(): Pair<Int, Int>
        /** 悬浮窗坐标的 (0,0) 在屏幕上的哪里 */
        fun origin(): Pair<Int, Int>
        fun insets(): WheelLayout.Insets
        /** 宠物窗口左上角，悬浮窗坐标 */
        val petAt: Pair<Int, Int>
        /** 宠物的脚踩着哪条边（0 下、90 左、180 上、270 右） */
        val petRot: Float
        /** 宠物现在这个动作的画面轮廓点：相对宠物中心，dp，x、y 挨着放 */
        fun shape(): FloatArray
        /** 选了一格，转盘已经收好 */
        fun choose(key: String)
        /** 转盘收好了 */
        fun closed()
    }

    private val lp = WindowManager.LayoutParams(1, 1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, IDLE, PixelFormat.TRANSLUCENT)
        .apply { gravity = Gravity.TOP or Gravity.START }
    private var attached = false
    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop

    /** 开着（收起的动画没放完也算） */
    var open = false
        private set
    private var wheel: WheelLayout.Wheel? = null
    private var items: List<WheelMenu.Item> = emptyList()
    /** 手指按着的那一格；-1 没有 */
    private var sel = -1
    /** 长按打开转盘的那一次触摸还没抬起；slid = 它已经滑开了 */
    private var gesture = false
    private var slid = false
    private var downX = 0f; private var downY = 0f
    private var lastX = 0f; private var lastY = 0f
    /** 打开时宠物在哪（开着的时候它不动）、屏幕坐标原点 */
    private var home = 0 to 0
    private var feet = 0f
    private var shape = FloatArray(0)
    private var origin = 0 to 0
    private var ins = WheelLayout.Insets()
    /** 现在在哪一层；换层时新的一层从小放大 */
    private var page = WheelMenu.ROOT
    /** 角落里放不下时分成几批，现在是第几批 */
    private var batch = 0
    private var pageT = 1f
    private var pageAnim: ValueAnimator? = null
    /** 打开的动画进度：转盘放大淡入，宠物不动 */
    private var t = 0f
    private var anim: ValueAnimator? = null

    private val art = WheelArt(ctx, density)
    private val talk: WheelTalk = WheelTalk(this, { wheel?.takeIf { open && t >= 1f } }, { items }, density) { tap(it) }
    init { accessibilityDelegate = talk; importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES }

    fun attach() { if (!attached) runCatching { wm.addView(this, lp); attached = true } }
    fun detach() { shut(); if (attached) runCatching { wm.removeView(this) }; attached = false }
    private fun update() { if (attached) runCatching { wm.updateViewLayout(this, lp) } }

    /** 长按宠物打开：x、y 是手指按下的地方，不松手可以直接滑到一格上选。读屏打开的没有手指 */
    fun show(finger: Pair<Float, Float>?) {
        if (open || !attached || PetSim.outing(Store.cfg) == null) return
        open = true; gesture = finger != null; slid = false
        finger?.let { downX = it.first; downY = it.second }
        origin = host.origin(); ins = host.insets(); home = host.petAt; feet = host.petRot; shape = host.shape()
        lay(WheelMenu.ROOT)
        t = 0f; pageT = 1f
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        // 从屏幕最上角铺起，状态栏后面也盖住，转盘不会被切掉一条
        val (w, h) = host.full()
        lp.width = w; lp.height = h; lp.x = -origin.first; lp.y = -origin.second
        // 要收得到返回键，开着的时候才拿焦点；键盘不受影响
        lp.flags = WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM
        update()
        animate(1f) { talk.refresh() }
    }

    fun close(then: () -> Unit = {}) {
        if (!open) return
        removeCallbacks(dwell); tip = null; sel = -1
        animate(0f) { rest(); talk.refresh(); host.closed(); then() }
    }

    /** 关屏、收起宠物：不放动画，直接收好，下次不会卡着一个铺满屏幕的窗口 */
    fun shut() {
        if (!open) return
        anim?.cancel(); pageAnim?.cancel(); removeCallbacks(dwell); removeCallbacks(hideTip); tip = null; sel = -1
        rest()
    }

    private fun rest() {
        open = false; gesture = false; wheel = null; art.recycle()
        lp.width = 1; lp.height = 1; lp.x = 0; lp.y = 0; lp.flags = IDLE
        update(); invalidate()
    }

    /** 摆好某一层的第 part 批格子。圆盘每层都一样，只有格子里的东西不同 */
    private fun lay(key: String, part: Int = 0) {
        val p = WheelMenu.PAGES[key] ?: return
        val (w, h) = host.full()
        val q = WheelLayout.place((home.first + origin.first + petPx / 2f) / density, (home.second + origin.second + petPx / 2f) / density, w / density, h / density, ins, shape)
        val all = WheelMenu.batches(p.keys, q.sectors.size)
        page = key; batch = part.coerceIn(0, all.size - 1)
        items = WheelMenu.items(Store.cfg, all[batch])
        wheel = q
        sel = -1
    }

    private val soft = WheelMenu.PAGES.values.flatMap { it.keys.drop(it.soft) }.toSet() + WheelMenu.MORE

    /** 在展开的下一层，或者「更多」那一批里：能退回去 */
    private val deep get() = page != WheelMenu.ROOT || batch > 0
    private fun back() { if (batch > 0) turn(page, batch - 1) else turn(parent()) }
    private fun into(key: String) = if (key == WheelMenu.MORE) turn(page, batch + 1) else turn(key)

    private fun parent() = WheelMenu.PAGES[page]?.parent ?: WheelMenu.ROOT

    private fun turn(key: String, part: Int = 0) {
        removeCallbacks(dwell); tip = null
        lay(key, part)
        // 手指还按着：重新等它滑开再算选，免得刚展开就松手点中底下那格
        slid = false; downX = lastX; downY = lastY
        if (gesture) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        pageAnim?.cancel()
        pageAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 220; interpolator = OvershootInterpolator(1.1f)
            addUpdateListener { pageT = it.animatedValue as Float; invalidate() }
            start()
        }
        talk.refresh()
    }

    private fun animate(to: Float, end: () -> Unit) {
        anim?.cancel()
        var stopped = false
        anim = ValueAnimator.ofFloat(t, to).apply {
            duration = if (to > 0) 200 else 130
            interpolator = if (to > 0) OvershootInterpolator(1.1f) else AccelerateInterpolator()
            addUpdateListener { t = it.animatedValue as Float; this@WheelWindow.invalidate() }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationCancel(a: Animator) { stopped = true }
                override fun onAnimationEnd(a: Animator) { if (!stopped) { t = to; this@WheelWindow.invalidate(); end() } }
            })
            start()
        }
    }

    /** 长按打开后不松手，滑到能展开的格子上停一下就展开 */
    private val dwell = Runnable {
        val it = items.getOrNull(sel)
        if (open && gesture && it != null && (it.more || it.key == WheelMenu.BACK)) if (it.more) into(it.key) else back()
    }

    /** 选了第 i 格（-1 = 点在转盘外面，收起）。还没学会的说一声要什么条件，转盘不收 */
    private fun tap(i: Int) {
        if (i >= items.size) return     // 空着的格位
        val it = items.getOrNull(i)
        when {
            it == null -> close()
            it.more -> into(it.key)
            it.key == WheelMenu.BACK -> back()
            it.lock == null -> close { host.choose(it.key) }
            it.key == "combo" -> tell(tr("亲密度到「形影不离」就会了"))
            else -> tell(tr("养到 {0} 就学会了", it.lock))
        }
    }

    /** 自己这个窗口和宠物窗口收到的触摸都到这里，按屏幕坐标算 */
    fun touch(e: MotionEvent): Boolean {
        val w = wheel ?: return true
        val at = IntArray(2); getLocationOnScreen(at)
        val x = (e.rawX - at[0]) / density; val y = (e.rawY - at[1]) / density
        // 长按打开的那根手指还没滑动时不算选：角落里转盘会挪开，手指底下可能正好是一格
        if (gesture && !slid) slid = hypot(e.rawX - downX, e.rawY - downY) > slop * 2
        val i = if (gesture && !slid) -1 else w.hit(x, y)
        when (e.actionMasked) {
            // 长按打开的那根手指：滑到哪格哪格亮，松手就选；没滑开就等下一次点
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                lastX = e.rawX; lastY = e.rawY
                if (i != sel) {
                    sel = i; invalidate(); removeCallbacks(dwell)
                    if (gesture && i >= 0) postDelayed(dwell, 420)
                }
            }
            MotionEvent.ACTION_UP -> {
                val first = gesture; gesture = false; sel = -1; removeCallbacks(dwell); invalidate()
                // 在下一层里点中间的宠物也是返回
                if (!first && deep && w.onPad(x, y)) back()
                else if (!first || i >= 0) tap(i)
            }
            MotionEvent.ACTION_CANCEL -> { gesture = false; sel = -1; removeCallbacks(dwell); invalidate() }
        }
        return true
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent) = touch(e)
    override fun dispatchHoverEvent(e: MotionEvent): Boolean = talk.hover(e) || super.dispatchHoverEvent(e)

    /** 开着转盘时系统返回键：先退回上一层，再收起 */
    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (!open || e.keyCode != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(e)
        if (e.action == KeyEvent.ACTION_UP && !e.isCanceled) { if (deep) back() else close() }
        return true
    }

    /** 转盘开着时的一句提示，画在转盘旁边。系统的提示条在悬浮窗下面，会被转盘盖住 */
    private var tip: StaticLayout? = null
    private val hideTip = Runnable { tip = null; invalidate() }
    private fun tell(s: String) {
        AppFonts.load(ctx)
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 13 * this@WheelWindow.density; color = BubbleSkins.of(ctx, Store.cfg.settings.bubbleStyle).textColor
            typeface = AppFonts.typeface ?: android.graphics.Typeface.DEFAULT
        }
        val w = ceil(tp.measureText(s)).toInt().coerceIn(1, ((if (width > height) 112 else 180) * density).toInt()) + 1   // 横屏放在转盘旁边，窄一点
        tip = StaticLayout.Builder.obtain(s, 0, s.length, tp, w).setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(false).build()
        removeCallbacks(hideTip); postDelayed(hideTip, 2500)
        announceForAccessibility(s)
        invalidate()
    }
    private fun drawTip(canvas: Canvas, w: WheelLayout.Wheel) {
        val l = tip ?: return
        val skin = BubbleSkins.of(ctx, Store.cfg.settings.bubbleStyle)
        val bw = l.width / density + (skin.padH + 3) * 2; val bh = l.height / density + (skin.padV + 3) * 2
        val (x, y) = WheelLayout.tip(w, bw, bh, width / density, height / density, ins)
        val box = RectF(x * density, y * density, (x + bw) * density, (y + bh) * density)
        skin.drawBody(canvas, box, density)
        canvas.save(); canvas.translate(box.centerX() - l.width / 2f, box.centerY() - l.height / 2f); l.draw(canvas); canvas.restore()
    }

    override fun onDraw(canvas: Canvas) {
        val w = wheel ?: return
        val k = t.coerceIn(0f, 1.2f); val px = w.cx * density; val py = w.cy * density
        val layer = if (k < 1f) canvas.saveLayerAlpha(0f, 0f, width.toFloat(), height.toFloat(), (k * 255).toInt()) else canvas.save()
        val z = (.8f + .2f * k) * (.85f + .15f * pageT)
        canvas.scale(z, z, px, py)
        art.draw(canvas, w, items, soft, StyleTrial.effective(Store.cfg), sel, feet, AppFonts.typeface)
        canvas.restoreToCount(layer)
        drawTip(canvas, w)
    }

    private companion object {
        const val IDLE = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
    }
}
