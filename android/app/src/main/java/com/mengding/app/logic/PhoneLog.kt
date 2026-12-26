package com.mengding.app.logic

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import com.mengding.app.data.ConfigState
import com.mengding.app.data.Store
import com.mengding.app.logic.HealthData.Span
import java.time.LocalDate

/**
 * 手机自己就能记的两样东西：今天走了几步（计步传感器）、夜里多久没亮屏。都默认关，用户打开才记，只存在本机。
 * 给神秘任务和「昨晚的睡觉时间」建议用；睡眠要用户点了「记下来」才变成记录。
 */
object PhoneLog {
    // ---------- 纯计算（单测覆盖） ----------

    /** 计步器上次读到多少、什么时候读的。它报的是「开机以来一共多少步」 */
    data class Mark(val total: Long, val at: Long)

    /**
     * 这次读数让今天多了几步。昨天读的不知道有几步是今天走的，从现在开始算；关过机的从 0 重新数；
     * 人一秒走不了 5 步，超过的当成读数乱跳（换手机、恢复备份）不算。
     */
    fun stepsAdded(last: Mark?, now: Mark, boot: Long): Int {
        if (last == null || now.at <= last.at || Time.dateOf(last.at) != Time.dateOf(now.at)) return 0
        val restarted = now.total < last.total || boot > last.at
        val add = if (restarted) now.total else now.total - last.total
        val seconds = (now.at - if (restarted) maxOf(boot, last.at) else last.at) / 1000
        return if (add in 0..(seconds + 2) * 5) add.toInt() else 0
    }

    /** offAt = 屏幕灭了还没亮，从什么时候开始；0 = 亮着 */
    data class Screen(val offAt: Long = 0, val spans: List<Span> = emptyList())

    /** 灭屏。刚亮了不到 2 分钟又灭（看一眼时间、来条通知）接着算同一段 */
    fun off(s: Screen, now: Long): Screen {
        if (s.offAt > 0) return s
        val last = s.spans.lastOrNull()
        return if (last != null && now - last.to in 0..120_000L) Screen(last.from, s.spans.dropLast(1)) else s.copy(offAt = now)
    }

    /** 亮屏。只留最近 3 天、3 小时以上的，加上最后一段（可能还要接上） */
    fun on(s: Screen, now: Long): Screen {
        if (s.offAt <= 0) return s
        val all = if (now > s.offAt) s.spans + Span(s.offAt, now) else s.spans
        return Screen(0, all.filterIndexed { i, it -> now - it.to < 3 * 86_400_000L && (i == all.lastIndex || it.to - it.from >= 3 * 3_600_000L) })
    }

    /**
     * 后台服务刚起来，中间可能漏掉了亮屏：灭屏之后重新开过机的，算到开机那一刻（关机的时间也算没用手机）；
     * 没重启、屏幕却亮着，不知道几点亮的，这段不要
     */
    fun resume(s: Screen, now: Long, boot: Long, lit: Boolean): Screen = when {
        s.offAt <= 0 || !lit -> s
        boot > s.offAt -> on(s, boot.coerceAtMost(now))
        else -> s.copy(offAt = 0)
    }

    /** 昨晚（或哪一晚）手机歇得最久的那段 */
    fun night(s: Screen, night: LocalDate): Span? = HealthData.nights(s.spans)[night]

    fun pack(s: Screen) = (listOf("${s.offAt}") + s.spans.map { "${it.from},${it.to}" }).joinToString(";")
    fun unpack(t: String?): Screen = runCatching {
        val p = t!!.split(";")
        Screen(p[0].toLong(), p.drop(1).map { x -> x.split(",").let { Span(it[0].toLong(), it[1].toLong()) } })
    }.getOrDefault(Screen())

    // ---------- 存和读 ----------

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("phone_log", Context.MODE_PRIVATE)
    private fun boot() = Time.now() - SystemClock.elapsedRealtime()

    fun hasSteps(ctx: Context) = ctx.getSystemService(SensorManager::class.java)?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null
    fun canCount(ctx: Context) = ctx.checkSelfPermission(android.Manifest.permission.ACTIVITY_RECOGNITION) == android.content.pm.PackageManager.PERMISSION_GRANTED

    private fun screen(ctx: Context) = unpack(prefs(ctx).getString("screen", null))
    private fun change(ctx: Context, f: (Screen) -> Screen) {
        if (!Store.cfg.settings.phoneNight) return
        val a = screen(ctx); val b = f(a)
        if (a != b) prefs(ctx).edit().putString("screen", pack(b)).commit()   // 关机前后也要存得住
    }
    fun screenChanged(ctx: Context, lit: Boolean) = change(ctx) { if (lit) on(it, Time.now()) else off(it, Time.now()) }
    fun serviceStarted(ctx: Context, lit: Boolean) = change(ctx) { resume(it, Time.now(), boot(), lit) }
    fun lastNight(ctx: Context): Span? = if (Store.cfg.settings.phoneNight) night(screen(ctx), Time.today().minusDays(1)) else null

    /** 关掉开关：记过的一起删掉 */
    fun forgetNights(ctx: Context) = prefs(ctx).edit().remove("screen").apply()
    fun forgetSteps(ctx: Context) {
        prefs(ctx).edit().remove("steps").remove("stepsAt").apply()
        Store.update { it.copy(daily = it.daily.copy(steps = 0)) }
    }

    private fun onTotal(ctx: Context, total: Long) {
        val p = prefs(ctx)
        val now = Mark(total, Time.now())
        val last = if (p.contains("steps")) Mark(p.getLong("steps", 0), p.getLong("stepsAt", 0)) else null
        val add = stepsAdded(last, now, boot())
        p.edit().putLong("steps", now.total).putLong("stepsAt", now.at).apply()
        if (add > 0) Store.update { st: ConfigState -> Economy.freshDaily(st).let { it.copy(daily = it.daily.copy(steps = it.daily.steps + add)) } }
    }

    /** 开始听计步器；返回停止的办法。batch = 后台攒一分钟报一次省电 */
    fun listen(ctx: Context, batch: Boolean): (() -> Unit)? {
        if (!Store.cfg.settings.phoneSteps || !canCount(ctx)) return null
        val app = ctx.applicationContext
        val sm = app.getSystemService(SensorManager::class.java) ?: return null
        val sensor = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: return null
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) { e.values.firstOrNull()?.let { onTotal(app, it.toLong()) } }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        return if (sm.registerListener(l, sensor, SensorManager.SENSOR_DELAY_NORMAL, if (batch) 60_000_000 else 0)) ({ sm.unregisterListener(l) }) else null
    }
}
