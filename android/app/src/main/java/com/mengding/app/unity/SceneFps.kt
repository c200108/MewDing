package com.mengding.app.unity

import android.app.Activity
import android.os.Build
import android.os.PowerManager
import com.mengding.app.data.Store
import java.lang.ref.WeakReference
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * 立体场景的帧率（我的 → 界面主题）。这里管三件事：手机屏幕支持哪几档、要高帧率时请系统把屏幕刷新率调上去、
 * 把用户选的档位和手机发热等级告诉 Unity。什么时候真的跑到那么高、什么时候降下来，在 Unity 的 FramePacer。
 */
object SceneFps {
    val ALL = listOf(30, 60, 90, 120)

    /** 一档：名义帧率、这块屏幕上实际能跑到多少、要把屏幕调到多少赫兹 */
    data class Step(val fps: Int, val real: Int, val hz: Float)

    // ---------- 纯计算（单测覆盖） ----------

    /** 屏幕每刷新 n 次换一张图，只能整数次：不超过想要的、最接近的那档 */
    fun real(fps: Int, hz: Float): Float = hz / ceil(hz / fps - .06f).coerceAtLeast(1f)

    /** 屏幕支持的刷新率 → 能选的档位。跑不到、或者和低一档实际一样的不列出来；30 一直在 */
    fun steps(rates: List<Float>): List<Step> {
        val out = ArrayList<Step>()
        for (f in ALL) {
            val best = rates.filter { it > 20f }.maxWithOrNull(compareBy({ real(f, it).roundToInt() }, { it })) ?: 60f   // 一样能跑到就挑高的，页面滚动照样顺
            val r = real(f, best).roundToInt()
            if (f == 30 || (r > (out.last().real * 1.1f) && r > f * .7f)) out += Step(f, r, best)
        }
        return out
    }

    /** 存的档位这台手机没有（换了手机、恢复备份）：用不超过它的最高一档 */
    fun pick(steps: List<Step>, want: Int): Step = steps.lastOrNull { it.fps <= want } ?: steps.first()

    /** 要不要请系统调屏幕刷新率：屏幕现在就跑得到就不动它，返回 0 */
    fun ask(s: Step, idleHz: Float): Float = if (real(s.fps, idleHz) >= s.real - 1.5f) 0f else s.hz

    // ---------- 接到系统上 ----------

    private var act = WeakReference<Activity>(null)
    private var heat = 0
    private var listening: Any? = null
    private var idleHz = 60f
    private var asked = 0f
    private var shown = false

    @Suppress("DEPRECATION")
    private fun display(a: Activity) = if (Build.VERSION.SDK_INT >= 30) a.display else a.windowManager.defaultDisplay

    fun steps(a: Activity): List<Step> {
        val d = display(a) ?: return steps(listOf(60f))
        val now = d.mode
        return steps(d.supportedModes.filter { it.physicalWidth == now.physicalWidth && it.physicalHeight == now.physicalHeight }.map { it.refreshRate })
    }

    /** 场景露出来 / 藏起来：露出来才占着高刷新率、才听发热 */
    fun visible(a: Activity?, on: Boolean) {
        if (a != null) act = WeakReference(a)
        shown = on
        val pm = act.get()?.getSystemService(PowerManager::class.java)
        if (Build.VERSION.SDK_INT >= 29 && pm != null) {
            val l = listening as? PowerManager.OnThermalStatusChangedListener
            if (on && l == null) {
                heat = pm.currentThermalStatus
                val n = PowerManager.OnThermalStatusChangedListener { s -> heat = s; UnityHost.sceneFps(current(), heat) }
                runCatching { pm.addThermalStatusListener(act.get()!!.mainExecutor, n); listening = n }
            } else if (!on && l != null) { runCatching { pm.removeThermalStatusListener(l) }; listening = null }
        }
        apply()
    }

    private fun current(): Int = act.get()?.let { pick(steps(it), Store.cfg.settings.sceneFps).fps } ?: 30

    /** 设置改了、场景露出或藏起时调 */
    fun apply() {
        val a = act.get() ?: return
        val d = display(a) ?: return
        if (asked == 0f) idleHz = d.refreshRate
        val s = pick(steps(a), Store.cfg.settings.sceneFps)
        val want = if (shown) ask(s, idleHz) else 0f
        if (want != asked) {
            val now = d.mode
            val id = if (want == 0f) 0 else d.supportedModes.firstOrNull { it.physicalWidth == now.physicalWidth && it.physicalHeight == now.physicalHeight && it.refreshRate == want }?.modeId ?: 0
            a.window.attributes = a.window.attributes.apply { preferredDisplayModeId = id }
            asked = want
        }
        UnityHost.sceneFps(s.fps, heat)
    }
}
