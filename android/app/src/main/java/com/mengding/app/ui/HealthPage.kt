package com.mengding.app.ui

import com.mengding.app.logic.tr

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.mengding.app.data.SoundMode
import com.mengding.app.data.Store
import com.mengding.app.logic.Perms
import com.mengding.app.logic.Time
import com.mengding.app.notify.Notifier
import com.mengding.app.notify.Reminders
import com.mengding.app.notify.Reminders.Kind
import com.mengding.app.pet.PetService

/** 提醒类型的中文名（体检里「下一个闹钟是什么提醒」） */
internal fun kindName(k: Kind, extra: String): String = when (k) {
    Kind.WATER -> tr("喝水")
    Kind.MEAL -> tr(extra).ifBlank { tr("吃饭") }
    Kind.SLEEP_PRE -> tr("睡前 30 分钟")
    Kind.SLEEP -> tr("睡觉")
    Kind.MORNING -> tr("早上补记睡眠")
    Kind.PERIOD_SOON, Kind.PERIOD_CARE -> if (Store.cfg.settings.periodLock) tr("日程提醒") else tr("经期")
    Kind.CARE_SOON, Kind.CARE_TIP -> tr("关心 TA")
    Kind.NOTE -> tr("便签")
    Kind.TODO -> tr("待办")
    Kind.CUSTOM -> Store.priv.customs.firstOrNull { it.id == extra.substringBefore('|') }?.name ?: tr("自定义")
    Kind.TEST -> tr("测试")
}

/**
 * 提醒体检（需求 A）：逐项红绿灯 +「去打开」。能查的都现查；自启动 / 后台锁定系统不给查，只能让用户去设好后自己打勾。
 * 底部可以发一条测试提醒，走和真提醒完全一样的闹钟 + 通知 + 桌面气泡路径。
 */
@Composable
fun HealthPage() {
    val ctx = LocalContext.current
    val toast = toaster()
    val cfg by Store.config.collectAsState()
    // 从系统设置页回来时重新查一遍
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { tick++; Reminders.missedNotice.value = null; onPauseOrDispose { } }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    PageScaffold(tr("提醒体检")) { androidx.compose.runtime.key(tick) {
        Text(tr("红灯的点「去打开」修一下；全绿了提醒就能准时响。"), fontSize = 13.sp, color = P.sub)
        Gap(10.dp)
        MCard(padding = 12.dp) {
            val notif = Perms.notifications(ctx)
            Check(tr("通知权限"), if (notif) tr("已允许") else tr("关着的话所有提醒都看不到"), notif) {
                if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                else runCatching { ctx.startActivity(Perms.notifSettingsIntent(ctx)) }
            }
            // 喝水、吃饭、睡觉、经期、自定义提醒都走「提示音」选的那个渠道（安卓规定渠道建好后声音不能改，所以按提示音分渠道）
            val nm = ctx.getSystemService(NotificationManager::class.java)
            val chId = Notifier.reminderChannel()
            val ch = nm.getNotificationChannel(chId)
            val silentMode = cfg.settings.sound == SoundMode.SILENT
            val chOff = ch == null || ch.importance == NotificationManager.IMPORTANCE_NONE
            val chQuiet = !chOff && !silentMode && (ch!!.importance < NotificationManager.IMPORTANCE_DEFAULT || ch.sound == null)
            listOf(tr("喝水"), tr("吃饭"), tr("睡觉"), tr("经期"), tr("自定义")).forEach { k ->
                Divider()
                Check(tr("{0} 提醒渠道", k),
                    when {
                        chOff -> tr("「{0}」被关掉了", ch?.name ?: tr("提醒"))
                        chQuiet -> tr("「{0}」被设成静音或低优先级", ch!!.name)
                        else -> tr("「{0}」正常", ch!!.name) + if (silentMode) tr("（你选了静音，只震动）") else ""
                    }, !chOff && !chQuiet) {
                    runCatching {
                        ctx.startActivity(Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName).putExtra(Settings.EXTRA_CHANNEL_ID, chId))
                    }.onFailure { runCatching { ctx.startActivity(Perms.notifSettingsIntent(ctx)) } }
                }
            }
            Divider()
            // 便签的「叮叮叮」走自己的渠道；手机静音、通知音量为 0 时系统只震不响，这里说清楚
            val ringBad = Notifier.ringProblem(ctx)
            Check(tr("便签铃声"), ringBad ?: tr("正常，到点叮叮叮响"), ringBad == null) { Notifier.fixRing(ctx) }
            Divider()
            val exact = Perms.exactAlarm(ctx)
            Check(tr("精确闹钟"), if (exact) tr("已允许，提醒准点响") else tr("没开的话可能晚几分钟到十几分钟"), exact) {
                runCatching { ctx.startActivity(Perms.exactAlarmIntent(ctx)) }
            }
            Divider()
            val battery = Perms.battery(ctx)
            Check(tr("忽略电池优化"), if (battery) tr("已允许") else tr("省电时系统可能把提醒关掉"), battery) {
                runCatching { ctx.startActivity(Perms.batteryIntent(ctx)) }
            }
        }
        SectionTitle(tr("后台和闹钟"))
        MCard(padding = 12.dp) {
            val wanted = PetService.wanted()
            val running = PetService.instance != null
            Check(tr("常驻宠物服务"), when {
                !wanted -> tr("没开通知栏宠物 / 桌面宠物（不影响提醒）")
                running -> tr("正在运行")
                else -> tr("没在运行，桌面宠物和到点气泡出不来")
            }, if (!wanted) null else running, action = tr("一键重启")) {
                PetService.sync(ctx); tick++; toast(tr("已经重新启动"))
            }
            Divider()
            val pending = Reminders.alarmPending(ctx)
            val next = Reminders.upcoming(cfg, Store.priv, Time.now()).firstOrNull()
            val ok = pending && cfg.alarmAt > Time.now()
            Check(tr("下一个闹钟"), when {
                !ok -> tr("没排上（可能被系统清理了）")
                next != null && next.at <= cfg.alarmAt + 60_000L -> tr("{0} · {1}提醒", Time.hm(next.at), kindName(next.kind, next.extra))
                else -> tr("{0} 醒来检查一次（12 小时内没有提醒）", Time.hm(cfg.alarmAt))
            }, ok, action = tr("一键重排")) {
                Reminders.reschedule(ctx); tick++; toast(tr("已经重新排好"))
            }
            Divider()
            // 模拟器、部分小牌子读到的厂商是 unknown / 空，就只写「手机」
            val brand = Perms.vendorName().takeUnless { it.isBlank() || it.equals("unknown", true) } ?: tr("手机")
            Check(tr("{0} 自启动 / 后台锁定", brand), if (cfg.settings.autostartChecked) tr("你已确认设置好") else
                tr("系统不让 App 自己查，去设置页允许自启动、在最近任务里锁定萌叮，然后回来打勾"),
                cfg.settings.autostartChecked, action = tr("去设置")) {
                runCatching { ctx.startActivity(Perms.vendorAutostart(ctx) ?: Perms.appDetails(ctx)) }
                    .onFailure { runCatching { ctx.startActivity(Perms.appDetails(ctx)) } }
            }
            ToggleRow(tr("我已经设置好自启动和后台锁定"), checked = cfg.settings.autostartChecked) { v ->
                Store.update { it.copy(settings = it.settings.copy(autostartChecked = v)) }
            }
        }
        SectionTitle(tr("发一条测试提醒"))
        MCard(padding = 12.dp) {
            Text(tr("和真提醒走同一条路：排进系统闹钟 → 到点发通知、桌面宠物冒气泡。锁屏、切到桌面等它响，就知道提醒通不通。"),
                fontSize = 13.sp, color = P.sub)
            Gap(10.dp)
            HRow {
                Pill(tr("10 秒后"), false) { Reminders.test(ctx, 10); toast(tr("10 秒后响，可以先回到桌面")) }
                Pill(tr("1 分钟后"), false) { Reminders.test(ctx, 60); toast(tr("1 分钟后响，可以先锁屏")) }
            }
        }
        SectionTitle(tr("其他权限"))
        PermissionList(more = true)
        // 有程序开着无障碍时说一声（只读系统公开的名单）
        val others = remember(tick) { com.mengding.app.logic.A11yWatch.others(ctx) }
        if (others.isNotEmpty()) {
            Gap(14.dp)
            MCard {
                Text(tr("有程序开着无障碍"), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = P.ink)
                Text(others.joinToString("、"), Modifier.padding(vertical = 4.dp), fontSize = 14.sp, color = P.ink)
                Text(tr("它能看到屏幕上的字，也能替你点。不认识，或者是别人让你开的，就去关掉。萌叮自己不需要无障碍。"), fontSize = 13.sp, color = P.sub)
                Gap(8.dp)
                GhostButton(tr("去看看")) { runCatching { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } }
            }
        }
    } }
}

/** 一项检查：左边红 / 绿灯（null = 灰，不影响），右边「去打开」 */
@Composable
private fun Check(title: String, desc: String, ok: Boolean?, action: String = tr("去打开"), onFix: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(12.dp).clip(CircleShape).background(when (ok) { true -> Color(0xFF3CC08A); false -> Color(0xFFE5606F); null -> P.line }))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, color = P.ink)
            Text(desc, fontSize = 12.sp, color = if (ok == false) P.pink else P.sub)
        }
        Spacer(Modifier.width(8.dp))
        if (ok != true) Text(action, Modifier.mdTag(if (ok == false) P.pink else P.mint)
            .clickable(onClick = onFix).padding(horizontal = 10.dp, vertical = 5.dp),
            fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (ok == false) P.pink else P.mintDeep)
        else Text(if (action == tr("一键重启") || action == tr("一键重排")) action else tr("正常"), Modifier.clip(RoundedCornerShape(12.dp))
            .clickable(enabled = action == tr("一键重启") || action == tr("一键重排"), onClick = onFix).padding(horizontal = 10.dp, vertical = 5.dp),
            fontSize = 13.sp, color = P.mintDeep)
    }
}
