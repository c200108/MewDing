package com.mengding.app.ui

import android.os.SystemClock
import com.mengding.app.data.ConfigState
import com.mengding.app.data.Store
import com.mengding.app.logic.StyleShop
import com.mengding.app.logic.Time
import com.mengding.app.logic.tr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** 正在试用的界面风格。只在内存里，到点自动换回原来的 */
object StyleTrial {
    /** leftSec：还剩几秒，给界面倒计时用 */
    data class Run(val key: String, val leftSec: Int)

    private val scope = CoroutineScope(Dispatchers.Main.immediate)
    private var job: Job? = null
    private val _run = MutableStateFlow<Run?>(null)
    val run: StateFlow<Run?> = _run

    /** 现在界面上该用哪种风格 */
    fun effective(cfg: ConfigState, run: Run? = _run.value): String = run?.key ?: cfg.settings.uiStyle

    fun start(key: String): String {
        if (_run.value?.key == key) return tr("正在试用这种风格")
        var ok = false
        Store.update { st -> StyleShop.startTrial(st, key, Time.todayStr())?.also { ok = true } ?: st }
        if (!ok) return tr("今天的试用次数用完了，明天再来吧")
        job?.cancel()
        _run.value = Run(key, (StyleShop.TRIAL_MS / 1000).toInt())
        // 两个钟都看：睡眠时间也算进去；把手机时间往回拨不会变长
        val end = SystemClock.elapsedRealtime() + StyleShop.TRIAL_MS
        val wallEnd = System.currentTimeMillis() + StyleShop.TRIAL_MS
        job = scope.launch {
            while (true) {
                delay(1000)
                val left = minOf(end - SystemClock.elapsedRealtime(), wallEnd - System.currentTimeMillis())
                if (left <= 0) break
                _run.value = Run(key, ((left + 999) / 1000).toInt())
            }
            _run.value = null
            MdToasts.show(tr("「{0}」试用结束，已换回原来的风格", MdStyles.of(key).name))
        }
        return tr("开始试用「{0}」，10 分钟后自动换回来", MdStyles.of(key).name)
    }

    fun stop() { job?.cancel(); job = null; _run.value = null }

    fun buy(key: String): String {
        var r = StyleShop.Buy.UNKNOWN
        var short = 0
        Store.update { st ->
            short = StyleShop.price(key) - st.economy.points
            val (next, res) = StyleShop.buy(st, key); r = res; next
        }
        val name = MdStyles.of(key).name
        return when (r) {
            StyleShop.Buy.OK -> { stop(); tr("买到了「{0}」，已经换上", name) }
            StyleShop.Buy.OWNED -> tr("已经有了")
            StyleShop.Buy.POOR -> tr("萌点不够了，还差 {0}", short)
            StyleShop.Buy.UNKNOWN -> ""
        }
    }

    fun use(key: String): String {
        stop()
        Store.update { StyleShop.use(it, key) }
        return tr("已换成「{0}」", MdStyles.of(key).name)
    }
}
