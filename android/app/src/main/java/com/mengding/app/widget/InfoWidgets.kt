package com.mengding.app.widget

import com.mengding.app.logic.tr

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.widget.RemoteViews
import com.mengding.app.R
import com.mengding.app.data.Store
import com.mengding.app.logic.Consent
import com.mengding.app.logic.Period
import com.mengding.app.logic.Time
import com.mengding.app.notify.Notifier
import com.mengding.app.notify.Reminders
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** 小组件上的字（纯计算）。桌面谁都能看到，所以经期一律写成「重要日子」「照顾自己」，不出现敏感字样 */
object WidgetText {
    data class Info(val title: String, val big: String, val sub: String)

    /** 开了隐私锁或通知伪装时，自定义提醒的名字也不写出来 */
    fun hidden(s: com.mengding.app.data.Settings) = s.privacyLock || s.disguise

    fun kindName(d: Reminders.Due, customName: (String) -> String?, hide: Boolean): String = when (d.kind) {
        Reminders.Kind.WATER -> tr("喝水")
        Reminders.Kind.MEAL -> tr(d.extra).ifBlank { tr("吃饭") }
        Reminders.Kind.SLEEP_PRE -> tr("准备睡觉")
        Reminders.Kind.SLEEP -> tr("睡觉")
        Reminders.Kind.MORNING -> tr("记起床")
        Reminders.Kind.PERIOD_SOON, Reminders.Kind.PERIOD_CARE, Reminders.Kind.CARE_SOON, Reminders.Kind.CARE_TIP -> tr("照顾自己")
        Reminders.Kind.NOTE -> tr("便签")
        Reminders.Kind.TODO -> tr("待办")
        Reminders.Kind.CUSTOM -> (if (hide) null else customName(d.extra.substringBefore('|'))) ?: tr("其他提醒")
        Reminders.Kind.TEST -> tr("测试提醒")
    }

    fun next(d: Reminders.Due?, today: LocalDate, customName: (String) -> String?, hide: Boolean): Info {
        if (d == null) return Info(tr("下次提醒"), tr("没有了"), tr("今天可以歇歇"))
        val day = Time.dateOf(d.at)
        val when_ = when (ChronoUnit.DAYS.between(today, day)) { 0L -> tr("今天"); 1L -> tr("明天"); else -> tr("{0}月{1}日", day.monthValue, day.dayOfMonth) }
        return Info(tr("下次提醒"), Time.hm(d.at), "$when_ · ${kindName(d, customName, hide)}")
    }

    fun countdown(enabled: Boolean, f: Period.Forecast?, today: LocalDate, hide: Boolean): Info = when {
        hide -> Info(tr("重要日子"), "♡", tr("点开萌叮查看"))
        !enabled || f?.nextStart == null -> Info(tr("重要日子"), "–", tr("还没有要倒数的"))
        f.current != null -> Info(tr("重要日子"), tr("第 {0} 天", ChronoUnit.DAYS.between(f.current.start, today) + 1), tr("多照顾自己"))
        else -> {
            val n = ChronoUnit.DAYS.between(today, f.nextStart)
            if (n <= 0) Info(tr("重要日子"), tr("就这几天"), tr("多照顾自己")) else Info(tr("重要日子"), tr("{0} 天", n), tr("{0}月{1}日前后", f.nextStart.monthValue, f.nextStart.dayOfMonth))
        }
    }
}

private fun views(ctx: Context, i: WidgetText.Info, tab: String) = RemoteViews(ctx.packageName, R.layout.widget_info).apply {
    setTextViewText(R.id.info_title, i.title)
    setTextViewText(R.id.info_big, i.big)
    setTextViewText(R.id.info_sub, i.sub)
    setOnClickPendingIntent(R.id.info_root, Notifier.openApp(ctx, tab))
}

private val locked = WidgetText.Info(tr("萌叮"), tr("点开看看"), tr("先打开一次萌叮"))

/** 桌面小组件：下一次提醒是几点、是什么 */
class NextWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) = InfoWidgets.update(ctx, mgr, ids, next = true)
}

/** 桌面小组件：离下一个重要日子（经期）还有几天 */
class CountdownWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) = InfoWidgets.update(ctx, mgr, ids, next = false)
}

object InfoWidgets {
    fun update(ctx: Context, mgr: AppWidgetManager, ids: IntArray, next: Boolean) {
        if (ids.isEmpty()) return
        val st = Store.cfg
        val hide = WidgetText.hidden(st.settings)
        val info = when {
            !Consent.allowsBackground(ctx) || !st.profile.onboarded -> locked
            next -> WidgetText.next(Reminders.upcoming(st, Store.priv, Time.now()).firstOrNull(), Time.today(),
                { id -> Store.priv.customs.firstOrNull { it.id == id }?.name }, hide)
            else -> Period.enabled(st).let { on -> WidgetText.countdown(on, if (on) com.mengding.app.logic.PeriodLog.forecast(Store.priv) else null, Time.today(), hide || st.settings.periodLock) }
        }
        val rv = views(ctx, info, if (next) "home" else "period")
        ids.forEach { mgr.updateAppWidget(it, rv) }
    }

    fun updateAll(ctx: Context) {
        val mgr = AppWidgetManager.getInstance(ctx)
        update(ctx, mgr, mgr.getAppWidgetIds(ComponentName(ctx, NextWidget::class.java)), next = true)
        update(ctx, mgr, mgr.getAppWidgetIds(ComponentName(ctx, CountdownWidget::class.java)), next = false)
    }
}
