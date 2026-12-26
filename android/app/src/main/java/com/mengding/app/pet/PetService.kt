package com.mengding.app.pet

import com.mengding.app.logic.tr

import android.app.Notification
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.mengding.app.R
import com.mengding.app.data.Store
import com.mengding.app.logic.Actions
import com.mengding.app.logic.PetSim
import com.mengding.app.logic.Time
import com.mengding.app.notify.ActionReceiver
import com.mengding.app.notify.Notifier
import com.mengding.app.notify.Reminders
import com.mengding.app.widget.PetWidget

/**
 * 常驻服务（前台服务）：通知栏会动的宠物、桌面悬浮宠物、电量彩蛋、陪我走路。
 * 三个开关任意一个打开就运行；都关了就停。每分钟心跳一次补算宠物数值。
 */
class PetService : Service(), SensorEventListener {
    companion object {
        const val NID = 7
        @Volatile var instance: PetService? = null

        fun wanted(): Boolean = Store.cfg.settings.let { it.persistentPet || it.floatingPet || it.stepWalk } &&
            Store.cfg.pets.isNotEmpty()

        fun sync(ctx: Context) {
            val i = Intent(ctx, PetService::class.java)
            if (wanted()) runCatching { ContextCompat.startForegroundService(ctx, i) }
            else ctx.stopService(i)
        }

        val frameIds = intArrayOf(R.id.f0, R.id.f1, R.id.f2, R.id.f3, R.id.f4, R.id.f5, R.id.f6, R.id.f7)
    }

    private val handler = Handler(Looper.getMainLooper())
    private var floating: FloatingPet? = null
    private var lastSig = ""
    private var screenOn = true
    private var stepSensorOn = false
    /** 数今天步数的监听（和「陪我走路」分开，各开各的）：不为 null 就是正在听 */
    private var stopCount: (() -> Unit)? = null

    private var lastSpeech = 0L

    private val tick = object : Runnable {
        override fun run() {
            Store.update { PetSim.simulate(it, Time.now()) }
            refresh()
            maybeSpeak()
            handler.postDelayed(this, 60_000)
        }
    }

    /** 每隔一段时间说一句鼓励的话（屏幕亮着、不在你的睡觉时段） */
    private fun maybeSpeak() {
        val s = Store.cfg.settings
        val now = Time.now()
        if (!s.speechOn || !screenOn || floating == null) return
        if (Time.inWindow(now, Store.cfg.profile.sleep, Store.cfg.profile.wake)) return
        if (lastSpeech == 0L) { lastSpeech = now - s.speechIntervalMin * 60_000L + 30_000L; return }
        if (now - lastSpeech < s.speechIntervalMin * 60_000L) return
        lastSpeech = now
        floating?.speak(Speech.phrase())
    }

    /**
     * 让桌面宠物说话。便签提醒走这里：sound = true 时再叫一声、震一下。
     * 桌面宠物没显示时返回 false，由调用方改用通知提醒。
     */
    fun speak(text: String, sound: Boolean, noteId: String? = null, onTap: (() -> Unit)? = null,
              durationMs: Long? = null, action: String? = null): Boolean {
        val f = floating ?: return false
        val ok = f.speak(text, durationMs ?: if (noteId != null) 60_000 else 6000, noteId, onTap,
            popOut = noteId != null || onTap != null, action = action)
        if (ok && sound) {
            PetSim.outing(Store.cfg)?.let { PetVoice.play(this, it.species, force = true) }
            PetVoice.vibrate(this)
        }
        if (ok) lastSpeech = Time.now()
        return ok
    }

    private val battery = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 100)
            val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            val plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
            val pct = level * 100 / scale
            val changed = PetFx.charging != plugged || PetFx.batteryLow != (pct < 15 && !plugged)
            PetFx.charging = plugged
            PetFx.batteryLow = pct < 15 && !plugged
            if (changed) refresh()
        }
    }

    private val screen = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            screenOn = i.action != Intent.ACTION_SCREEN_OFF
            com.mengding.app.logic.PhoneLog.screenChanged(c, screenOn)
            floating?.setPaused(!screenOn)
            if (screenOn) refresh()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(com.mengding.app.AppLang.wrap(base))
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        Sprites.init(this)
        com.mengding.app.logic.PhoneLog.serviceStarted(this, getSystemService(android.os.PowerManager::class.java).isInteractive)
        registerReceiver(battery, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        registerReceiver(screen, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON)
        })
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val n = buildNotification()
        if (Build.VERSION.SDK_INT >= 34) startForeground(NID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(NID, n)
        handler.removeCallbacks(tick)
        handler.post(tick)
        applySettings()
        return START_STICKY
    }

    /**
     * 桌宠窗口现在该不该在：开关开着、没被「收起」、悬浮窗权限给了。
     * 没有宠物出门（都召回部屋了）也不放：否则屏幕上留一个看不见的窗口，点空白处还会冒气泡
     */
    private val float = FloatSync(
        shown = { floating != null },
        wanted = { Store.cfg.settings.floatingPet && !FloatingPet.hiddenByUser && PetSim.outing(Store.cfg) != null && Settings.canDrawOverlays(this) },
        apply = ::applyNow)

    /** 根据设置开关悬浮宠物和计步 */
    fun applySettings() = float.apply()

    private fun applyNow() {
        val s = Store.cfg.settings
        if (!wanted()) { stopSelf(); return }
        if (float.wanted()) {
            if (floating == null) floating = FloatingPet(this).also { it.show() }
            // 第一次打开桌面宠物：它自己冒三句小提示（轻点 / 拖动 / 长按），每句停 4 秒；「我的 → 重新显示新手提示」后会再说一遍
            if ("floating" !in s.tipsSeen) {
                Store.update { it.copy(settings = it.settings.copy(tipsSeen = (it.settings.tipsSeen + "floating").distinct())) }
                val h = android.os.Handler(android.os.Looper.getMainLooper())
                listOf(tr("轻点我一下，就是摸摸我～"), tr("按住我拖一拖，可以把我放到别的地方"), tr("长按我会弹出菜单：哄睡、躲起来、做动作……"))
                    .forEachIndexed { i, t -> h.postDelayed({ speak(t, sound = false, durationMs = 4000L) }, 1200L + i * 4300L) }
            }
        } else {
            floating?.hide(); floating = null
        }
        val sm = getSystemService(SensorManager::class.java)
        val granted = checkSelfPermission(android.Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED
        val sensor = sm.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
        // 只有开了「陪我走路」才听计步：桌宠跑步也只认这个开关
        val wantSteps = s.stepWalk
        if (wantSteps && granted && sensor != null) {
            if (!stepSensorOn) { sm.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL); stepSensorOn = true }
        } else if (stepSensorOn) {
            sm.unregisterListener(this); stepSensorOn = false
        }
        if (!s.phoneSteps) { stopCount?.invoke(); stopCount = null }
        else if (stopCount == null) stopCount = com.mengding.app.logic.PhoneLog.listen(this, batch = true)
        refresh(force = true)
    }

    /** 最近几次计步的时间：手机在手里晃一下也会报一两步，6 秒内连着走够 4 步才算「在走路 / 跑步」 */
    private val stepTimes = ArrayDeque<Long>()

    override fun onSensorChanged(event: SensorEvent) {
        val now = Time.now()
        stepTimes.addLast(now)
        while (stepTimes.isNotEmpty() && now - stepTimes.first() > 6000) stepTimes.removeFirst()
        if (stepTimes.size < 4) return
        val walkingBefore = PetFx.walkingUntil > now
        PetFx.walkingUntil = now + 4000
        if (!walkingBefore) refresh()
        handler.removeCallbacks(walkEnd)
        handler.postDelayed(walkEnd, 4500)
    }

    private val walkEnd = Runnable { refresh() }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    /** 刷新通知和悬浮宠物；内容没变就不重发通知 */
    fun refresh(force: Boolean = false) {
        // 召回 / 带出门之后桌宠窗口跟着收起 / 出来
        if (float.settle()) return
        floating?.refresh()
        if (!screenOn && !force) return
        val st = Store.cfg
        val pet = PetSim.outing(st) ?: return
        val action = PetFx.actionFor(pet, st)
        val sig = "${pet.species}|${pet.name}|${pet.worn}|$action|${line(st)}|${PetSim.describe(pet, Time.now() < PetFx.wokenUntil)}"
        if (sig == lastSig && !force) return
        lastSig = sig
        getSystemService(android.app.NotificationManager::class.java).notify(NID, buildNotification())
    }

    private fun line(st: com.mengding.app.data.ConfigState): String {
        val cups = Actions.todayWater() / st.settings.cupMl.coerceAtLeast(1)
        val goalCups = st.settings.waterGoalMl / st.settings.cupMl.coerceAtLeast(1)
        val next = Reminders.nextTime()?.let { tr(" · 下次提醒 {0}", Time.hm(it)) } ?: ""
        return tr("喝水 {0}/{1} 杯{2}", cups, goalCups, next)
    }

    private fun buildNotification(): Notification {
        val st = Store.cfg
        val pet = PetSim.outing(st)
        val b = NotificationCompat.Builder(this, Notifier.CH_PET)
            .setSmallIcon(R.drawable.ic_stat_pet)
            .setColor(0xFF2FB38C.toInt())
            .setOngoing(true)
            .setShowWhen(false)
            .setOnlyAlertOnce(true)
            .setContentIntent(Notifier.openApp(this))
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        if (pet == null) return b.setContentTitle(tr("萌叮")).build()
        val action = PetFx.actionFor(pet, st)
        val a = Sprites.action(action)
        val title = tr("{0} 正在陪你 · {1}", pet.name, PetSim.describe(pet, Time.now() < PetFx.wokenUntil))
        val rv = RemoteViews(packageName, R.layout.notif_pet)
        frameIds.forEachIndexed { i, id -> rv.setImageViewBitmap(id, Sprites.frame(this, pet.species, action, i, 2, pet.worn)) }
        rv.setInt(R.id.flipper, "setFlipInterval", a.delay)
        rv.setTextViewText(R.id.title, title)
        rv.setTextViewText(R.id.line, line(st))
        return b.setContentTitle(title)
            .setContentText(line(st))
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(rv)
            .addAction(0, tr("喝一杯"), Notifier.action(this, ActionReceiver.DRINK, 0, req = 7001))
            .addAction(0, tr("摸摸它"), Notifier.action(this, ActionReceiver.PET, 0, req = 7002))
            .build()
    }

    override fun onDestroy() {
        instance = null
        handler.removeCallbacksAndMessages(null)
        floating?.hide()
        runCatching { unregisterReceiver(battery) }
        runCatching { unregisterReceiver(screen) }
        if (stepSensorOn) getSystemService(SensorManager::class.java).unregisterListener(this)
        stopCount?.invoke()
        super.onDestroy()
    }
}

/**
 * 桌宠窗口「现在在不在」和「该不该在」对一次。applySettings 末尾会 refresh，refresh 发现对不上又要 applySettings：
 * 以前两边判断不一样（refresh 漏看了权限和「收起」），就来回互相调用，直到闪退，之后每次打开都闪退。
 * 现在只有一个判断，而且正在 apply 时不再回头调，窗口没放成也只是这次不显示。
 */
internal class FloatSync(private val shown: () -> Boolean, val wanted: () -> Boolean, private val apply: () -> Unit) {
    private var busy = false

    fun apply() {
        if (busy) return
        busy = true
        try { apply.invoke() } finally { busy = false }
    }

    /** 对不上就 apply 一次；返回是不是 apply 过（apply 里已经刷新过了） */
    fun settle(): Boolean {
        if (busy || shown() == wanted()) return false
        apply()
        return true
    }
}
