package com.mengding.app.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.mengding.app.R
import com.mengding.app.data.Store
import com.mengding.app.logic.Focus
import com.mengding.app.logic.Time
import com.mengding.app.logic.tr
import com.mengding.app.widget.Refresh
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * 专注的倒计时。结束时间存在本机，通知栏的倒数由系统自己走，到点由闹钟叫醒，
 * 所以切到后台、进程被收走、重启手机都不影响，也不用常驻服务。
 */
object FocusTimer {
    const val END = "com.mengding.app.FOCUS_END"
    private const val NID = 41
    private const val DONE = 42

    class Result(val minutes: Int, val points: Int)

    /** 刚结束的那一次，专注页用来显示「陪你专注完了」 */
    val finished = MutableStateFlow<Result?>(null)

    fun start(ctx: Context, minutes: Int) {
        finished.value = null
        Store.update { Focus.start(it, minutes, Time.now()) }
        Store.flush()
        NotificationManagerCompat.from(ctx).cancel(DONE)
        resume(ctx)
    }

    fun cancel(ctx: Context) {
        Store.update { Focus.cancel(it) }
        ctx.getSystemService(AlarmManager::class.java).cancel(pending(ctx))
        NotificationManagerCompat.from(ctx).cancel(NID)
    }

    /** 重排闹钟和通知（开始、开机、打开 App 时）；已经到点的直接结算 */
    fun resume(ctx: Context) {
        if (settle(ctx)) return
        val f = Store.cfg.focus ?: return
        val am = ctx.getSystemService(AlarmManager::class.java)
        if (Reminders.canExact(ctx)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, f.endAt, pending(ctx))
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, f.endAt, pending(ctx))
        post(ctx, NID, NotificationCompat.Builder(ctx, Notifier.CH_FOCUS).setContentTitle(tr("正在陪你专注"))
            .setContentText(tr("专心做事吧，时间到了我叫你")).setOngoing(true).setOnlyAlertOnce(true)
            .setWhen(f.endAt).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true)
            .setTimeoutAfter(Focus.left(f, Time.now()) + 60_000L))
    }

    /** 到点了：发萌点、换成「完成」通知。返回这次有没有结算 */
    fun settle(ctx: Context): Boolean {
        val minutes = Store.cfg.focus?.minutes ?: return false
        var gain: Int? = null
        Store.update { st -> Focus.settle(st, Time.now())?.let { (s, g) -> gain = g; s } ?: st }
        val g = gain ?: return false
        Store.flush()
        finished.value = Result(minutes, g)
        NotificationManagerCompat.from(ctx).cancel(NID)
        post(ctx, DONE, NotificationCompat.Builder(ctx, Notifier.reminderChannel()).setContentTitle(tr("专注完成，辛苦啦"))
            .setContentText(if (g > 0) tr("一起待了 {0} 分钟，萌点 +{1}", minutes, g) else tr("一起待了 {0} 分钟，起来活动一下吧", minutes)).setAutoCancel(true))
        Refresh.all(ctx)
        return true
    }

    private fun post(ctx: Context, id: Int, b: NotificationCompat.Builder) {
        val nm = NotificationManagerCompat.from(ctx)
        if (!nm.areNotificationsEnabled()) return
        runCatching { nm.notify(id, b.setSmallIcon(R.drawable.ic_stat_pet).setColor(0xFF2FB38C.toInt()).setContentIntent(Notifier.openApp(ctx, "focus")).build()) }
    }

    private fun pending(ctx: Context) = PendingIntent.getBroadcast(ctx, 41, Intent(ctx, AlarmReceiver::class.java).setAction(END),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}
