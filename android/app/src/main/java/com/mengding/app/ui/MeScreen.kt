package com.mengding.app.ui

import com.mengding.app.logic.tr

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mengding.app.R
import com.mengding.app.data.Gender
import com.mengding.app.data.Settings
import com.mengding.app.data.SoundMode
import com.mengding.app.data.Store
import com.mengding.app.logic.Backup
import com.mengding.app.logic.IconSwitcher
import com.mengding.app.logic.Perms
import com.mengding.app.logic.Time
import com.mengding.app.notify.Reminders
import com.mengding.app.pet.PetService
import com.mengding.app.widget.Refresh

private fun setS(f: (Settings) -> Settings) = Store.update { it.copy(settings = f(it.settings)) }

@Composable
fun MeScreen() {
    val cfg by Store.config.collectAsState()
    PageScaffold(tr("我的")) {
        MCard(Modifier.clickable { Nav.go("profile") }) {
            HRow(gap = 14.dp) {
                Image(painterResource(LocalUiTheme.current.logo), null, Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)))
                Column(Modifier.weight(1f)) {
                    Text(cfg.profile.nickname.ifBlank { tr("未设置昵称") }, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = P.ink)
                    Text(tr("{0} · 萌点 {1} · 签到连续 {2} 天 · 补签卡 {3} 张", cfg.profile.gender.label, cfg.economy.points, cfg.economy.checkInStreak, com.mengding.app.logic.Economy.makeupLeft(cfg)),
                        fontSize = 13.sp, color = P.sub)
                }
                androidx.compose.material3.Icon(Ic.Edit, null, Modifier.size(18.dp), tint = P.sub)
            }
        }
        // 没开过也放在这里，点了就打开；在提醒设置里关掉的人才不显示
        if (cfg.settings.careOn != false) {
            Gap(10.dp)
            MCard(padding = 12.dp) {
                NavRow(Ic.Heart, tr("关心 TA"), tr("帮在意的人记日子，到时提醒你多照顾")) {
                    if (cfg.settings.careOn == null) Store.update { it.copy(settings = it.settings.copy(careOn = true)) }
                    Nav.go("care")
                }
            }
        }
        SectionTitle(tr("设置"))
        MCard(padding = 12.dp) {
            NavRow(Ic.Speech, "语言 / Language", languageName(com.mengding.app.AppLang.setting(LocalContext.current))) { Nav.go("lang") }
            Divider()
            NavRow(Ic.Bell, tr("提醒设置"), if (cfg.profile.gender == Gender.FEMALE) tr("喝水、吃饭、睡觉、经期、勿扰时段、提示音")
                else tr("喝水、吃饭、睡觉、勿扰时段、提示音")) { Nav.go("reminders") }
            Divider()
            NavRow(Ic.Room, tr("宠物显示"), tr("通知栏宠物、桌面悬浮宠物、陪我走路")) { Nav.go("display") }
            Divider()
            NavRow(Ic.Speech, tr("宠物说话与叫声"), tr("气泡里的话、多久说一次、点宠物时叫一声")) { Nav.go("speech") }
            Divider()
            NavRow(Ic.Paint, tr("界面主题"), tr("当前：{0}", Themes.of(cfg.settings.uiTheme).name)) { Nav.go("theme") }
            NavRow(Ic.TextFmt, tr("显示字体"), tr("当前：{0} · 字号{1}", AppFonts.of(cfg.settings.fontKey).name, FontSizes.nameOf(cfg.settings.fontScale))) { Nav.go("font") }
            Divider()
            NavRow(Ic.Image, tr("换桌面图标"), tr("默认白猫，或 {0} 种像素宠物", IconSwitcher.options.size - 1)) { Nav.go("icon") }
            Divider()
            NavRow(Ic.Chart, tr("统计"), tr("趋势和周报、喝水日历、吃饭和睡觉")) { Nav.go("stats") }
            Divider()
            NavRow(Ic.Medal, tr("成就徽章"), tr("已点亮 {0} / {1} 个", cfg.economy.badges.count { it.value > 0 }, com.mengding.app.logic.Badges.all.size)) { Nav.go("badges") }
            Divider()
            NavRow(Ic.Speech, tr("重新显示新手提示"), tr("首页、便签、商店等页面的小提示再看一遍")) {
                Store.update { it.copy(settings = it.settings.copy(tipsSeen = emptyList())) }
                com.mengding.app.pet.PetService.instance?.applySettings()
                MdToasts.show(tr("好的，进到各个页面时会再提示一次"))
            }
        }
        SectionTitle(tr("安全"))
        MCard(padding = 12.dp) {
            NavRow(Ic.Lock, tr("隐私与数据"), tr("隐私锁、通知伪装、备份")) { Nav.go("privacy") }
            Divider()
            NavRow(Ic.Shield, tr("权限与提醒保障"), tr("提醒不准时、宠物消失看这里")) { Nav.go("perms") }
            Divider()
            NavRow(Ic.Heart, tr("关于萌叮"), tr("版本 {0}", com.mengding.app.BuildConfig.VERSION_NAME)) { Nav.go("about") }
            Divider()
            NavRow(Ic.Trash, tr("注销账号"), tr("删除本机全部数据，回到首次使用")) { Nav.go("erase") }
        }
    }
}

@Composable
fun ProfilePage() {
    val ctx = LocalContext.current
    val cfg by Store.config.collectAsState()
    val p = cfg.profile
    var editName by remember { mutableStateOf(false) }
    fun setP(f: (com.mengding.app.data.Profile) -> com.mengding.app.data.Profile) {
        Store.update { it.copy(profile = f(it.profile)) }
        Reminders.reschedule(ctx)
    }
    PageScaffold(tr("个人信息")) {
        MCard(padding = 12.dp) {
            ValueRow(tr("昵称"), p.nickname.ifBlank { tr("未设置") }) { editName = true }
            Divider()
            Text(tr("性别"), Modifier.padding(top = 12.dp), fontSize = 15.sp, color = P.ink)
            Gap(8.dp)
            HRow { listOf(Gender.FEMALE, Gender.MALE, Gender.PRIVATE).forEach { g -> Pill(g.label, p.gender == g) { setP { it.copy(gender = g) } } } }
            Gap(8.dp)
            Divider()
            BirthdayRow(p.birthday) { b -> setP { it.copy(birthday = b) } }
            Divider()
            StepperRow(tr("体重"), p.weightKg ?: 55, 1, 30, 150, "kg") { w -> setP { it.copy(weightKg = w) } }
            Divider()
            TimeRow(tr("起床时间"), p.wake) { t -> setP { it.copy(wake = t) } }
            Divider()
            TimeRow(tr("睡觉时间"), p.sleep) { t -> setP { it.copy(sleep = t) } }
        }
        SectionTitle(tr("三餐时间"))
        MealTimesEditor()
    }
    if (editName) {
        var name by remember { mutableStateOf(p.nickname) }
        AlertDialog(
            onDismissRequest = { editName = false },
            title = { Text(tr("昵称")) },
            text = { OutlinedTextField(name, { name = it.take(12) }, singleLine = true) },
            confirmButton = { TextButton({ setP { it.copy(nickname = name.trim()) }; editName = false }) { Text(tr("确定")) } },
            dismissButton = { TextButton({ editName = false }) { Text(tr("取消")) } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReminderSettingsPage() {
    val ctx = LocalContext.current
    val cfg by Store.config.collectAsState()
    val priv by Store.private.collectAsState()
    val s = cfg.settings
    fun set(f: (Settings) -> Settings) { setS(f); Reminders.reschedule(ctx); Refresh.all(ctx) }
    PageScaffold(tr("提醒设置")) {
        MCard(padding = 12.dp) {
            NavRow(Ic.Shield, tr("提醒体检"), tr("一项项查提醒为什么不响，还能发一条测试提醒")) { Nav.go("health") }
            Divider()
            NavRow(Ic.Pill, tr("自定义提醒"), priv.customs.takeIf { it.isNotEmpty() }?.joinToString(tr("、")) { it.name } ?: tr("吃药、久坐、护眼、护肤，或者自己建")) { Nav.go("customs") }
        }
        SectionTitle(tr("喝水"))
        MCard(padding = 12.dp) {
            ToggleRow(tr("喝水提醒"), checked = s.waterOn) { v -> set { it.copy(waterOn = v) } }
            StepperRow(tr("每天目标"), s.waterGoalMl, 100, 800, 5000, "ml") { v -> set { it.copy(waterGoalMl = v) } }
            StepperRow(tr("默认一杯"), s.cupMl.coerceIn(100, 400), 10, 100, 400, "ml") { v -> set { it.copy(cupMl = v) } }
            StepperRow(tr("间隔"), s.waterIntervalMin, 15, 30, 240, tr("分钟")) { v -> set { it.copy(waterIntervalMin = v) } }
            ToggleRow(tr("按进度提醒"), if (s.waterSmart) tr("从你上一杯起算；喝得慢会提醒得勤一点，喝够目标就不再提醒") else tr("关着时按固定间隔提醒，喝够目标就不再提醒"),
                s.waterSmart, enabled = s.waterOn) { v -> set { it.copy(waterSmart = v) } }
            Text(tr("每天最多记到目标的两倍（{0}ml），喝太多水对身体不好。", s.waterGoalMl * 2),
                fontSize = 12.sp, color = P.sub)
        }
        SectionTitle(tr("吃饭和睡觉"))
        MCard(padding = 12.dp) {
            ToggleRow(tr("吃饭提醒"), tr("到你设置的饭点提醒；宠物饿了也一起告诉你"), s.mealOn) { v -> set { it.copy(mealOn = v) } }
            Divider()
            ToggleRow(tr("饭点桌面气泡"), tr("到饭点桌面宠物做吃饭的动作、冒气泡提醒，点气泡就记下这一餐（要先打开桌面悬浮宠物）"),
                s.mealBubble, enabled = s.mealOn) { v -> set { it.copy(mealBubble = v) } }
            Divider()
            ToggleRow(tr("睡觉提醒"), tr("睡前 30 分钟预提醒 + 到点提醒 + 早上补记"), s.sleepOn) { v -> set { it.copy(sleepOn = v) } }
            Divider()
            NavRow(Ic.Me, tr("修改起床和睡觉时间")) { Nav.go("profile") }
        }
        SectionTitle(tr("关心 TA"))
        MCard(padding = 12.dp) {
            ToggleRow(tr("关心 TA"), tr("帮伴侣、家人、朋友记经期，到时提醒你多照顾 TA。「我的」和「便签」里都能找到它，不用就关掉"),
                com.mengding.app.logic.Period.careEnabled(cfg)) { v -> set { it.copy(careOn = v) } }
        }
        SectionTitle(tr("饭点"))
        MealTimesEditor()
        if (cfg.profile.gender == Gender.FEMALE) {
            SectionTitle(tr("经期"))
            MCard(padding = 12.dp) {
                ToggleRow(tr("我的经期记录和提醒"), tr("女性默认打开；关掉后底部的「经期」页也会收起"), s.periodOn ?: true) { v ->
                    set { it.copy(periodOn = v) }
                }
                if (s.periodOn != false) {
                    StepperRow(tr("提前几天提醒"), s.periodAdvanceDays, 1, 1, 7, tr("天")) { v -> set { it.copy(periodAdvanceDays = v) } }
                    ToggleRow(tr("经期每日关怀"), tr("经期中每天一条小建议"), s.careTips) { v -> set { it.copy(careTips = v) } }
                    ToggleRow(tr("显示排卵期和易孕期"), tr("默认不显示"), s.ovulationShown) { v -> set { it.copy(ovulationShown = v) } }
                }
            }
        }
        SectionTitle(tr("提示音和勿扰"))
        MCard(padding = 12.dp) {
            Text(tr("提示音"), Modifier.padding(top = 6.dp), fontSize = 15.sp, color = P.ink)
            Gap(8.dp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SoundMode.entries.forEach { m -> Pill(m.label, s.sound == m) { set { it.copy(sound = m) } } }
            }
            Text(tr("系统设置里还可以单独调每种提醒的声音。"), Modifier.padding(vertical = 8.dp), fontSize = 12.sp, color = P.sub)
            Divider()
            ToggleRow(tr("勿扰时段"), tr("这段时间不提醒喝水，其他提醒静音"), s.quietOn) { v -> set { it.copy(quietOn = v) } }
            if (s.quietOn) {
                TimeRow(tr("开始"), s.quietStart) { t -> set { it.copy(quietStart = t) } }
                TimeRow(tr("结束"), s.quietEnd) { t -> set { it.copy(quietEnd = t) } }
            }
        }
        Gap(10.dp)
        Text(tr("所有提醒按手机当地时间；出国或改时区后会自动重新安排。"), fontSize = 12.sp, color = P.sub)
    }
}

@Composable
fun PetDisplayPage() {
    val ctx = LocalContext.current
    val cfg by Store.config.collectAsState()
    val s = cfg.settings
    val activityLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        setS { it.copy(stepWalk = ok) }
        PetService.sync(ctx); PetService.instance?.applySettings()
    }
    fun apply() { PetService.sync(ctx); PetService.instance?.applySettings() }
    val runPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { apply() }
    PageScaffold(tr("宠物显示")) {
        MCard(padding = 12.dp) {
            ToggleRow(tr("通知栏宠物"), tr("下拉通知栏能看到会动的宠物和今日进度"), s.persistentPet) { v -> setS { it.copy(persistentPet = v) }; apply() }
            Divider()
            ToggleRow(tr("桌面悬浮宠物"), if (Perms.overlay(ctx)) tr("浮在桌面最上层，能拖动；长按弹出菜单") else tr("需要先允许「悬浮窗」权限"),
                s.floatingPet) { v ->
                if (v && !Perms.overlay(ctx)) runCatching { ctx.startActivity(Perms.overlayIntent(ctx)) }
                setS { it.copy(floatingPet = v) }; apply()
            }
            Divider()
            ToggleRow(tr("陪我走路"), tr("你走路时，宠物也跟着走（需要「身体活动」权限）"), s.stepWalk) { v ->
                if (v && !Perms.activity(ctx)) activityLauncher.launch(android.Manifest.permission.ACTIVITY_RECOGNITION)
                else { setS { it.copy(stepWalk = v) }; apply() }
            }
        }
        if (s.floatingPet) {
            SectionTitle(tr("桌面宠物跑步"))
            MCard(padding = 12.dp) {
                HRow {
                    listOf("off" to tr("不跑"), "cross" to tr("横穿屏幕"), "edges" to tr("绕四边跑")).forEach { (k, v) ->
                        Pill(v, s.petRunMode == k) {
                            setS { it.copy(petRunMode = k) }; apply()
                            if (k != "off" && !Perms.activity(ctx)) runPerm.launch(android.Manifest.permission.ACTIVITY_RECOGNITION)
                        }
                    }
                }
                if (s.petRunMode != "off") {
                    Text(when {
                        !s.stepWalk -> tr("要先打开上面的「陪我走路」：你走路或跑步时它才会这样跑。平时它待在原地，不乱跑。")
                        Perms.activity(ctx) -> tr("开了「陪我走路」：你走路或跑步时它才会跑；你停下来，它也停下歇着。")
                        else -> tr("宠物只在你走路时才跑，需要「身体活动」权限来知道你在走路（点上面的跑法会请求权限）。")
                    }, Modifier.padding(top = 8.dp), fontSize = 12.sp, color = if (s.stepWalk && Perms.activity(ctx)) P.sub else P.pink)
                }
                Gap(8.dp)
                when (s.petRunMode) {
                    "cross" -> {
                        Text(tr("方向"), fontSize = 14.sp, color = P.ink)
                        Gap(6.dp)
                        HRow {
                            listOf("auto" to tr("来回跑"), "left" to tr("一直向左"), "right" to tr("一直向右")).forEach { (k, v) ->
                                Pill(v, s.petRunDir == k) { setS { it.copy(petRunDir = k) } }
                            }
                        }
                        Text(tr("走路时从屏幕一边跑到另一边，到了就停下歇着。选单向时，它会从这边跑出屏幕、再从对面跑进来。"),
                            Modifier.padding(top = 8.dp), fontSize = 12.sp, color = P.sub)
                    }
                    "edges" -> {
                        Text(tr("方向"), fontSize = 14.sp, color = P.ink)
                        Gap(6.dp)
                        HRow {
                            listOf("cw" to tr("顺时针"), "ccw" to tr("逆时针")).forEach { (k, v) ->
                                Pill(v, s.petLapDir == k) { setS { it.copy(petLapDir = k) } }
                            }
                        }
                        Text(tr("走路时宠物站在屏幕边上，沿着四条边绕圈跑，过拐角时转身，脚始终踩着边；跑完一圈歇一会儿。"),
                            Modifier.padding(top = 8.dp), fontSize = 12.sp, color = P.sub)
                    }
                    else -> Text(tr("宠物待在原地不跑。"), fontSize = 12.sp, color = P.sub)
                }
            }
            SectionTitle(tr("随机动一动"))
            MCard(padding = 12.dp) {
                ToggleRow(tr("定时随机动一动"), tr("不走路的时候，也每隔一会儿自己跑一趟、蹦一蹦、打滚转圈"), s.petRandomMove) { v ->
                    setS { it.copy(petRandomMove = v) }
                }
                if (s.petRandomMove) {
                    Gap(8.dp)
                    Text(tr("多久动一次"), fontSize = 14.sp, color = P.ink)
                    Gap(6.dp)
                    HRow {
                        listOf(5, 10, 20, 30, 60).forEach { m ->
                            Pill(tr("{0}分", m), s.petRandomEveryMin == m) { setS { it.copy(petRandomEveryMin = m) } }
                        }
                    }
                    Text(tr("跑的时候按上面选的跑法跑一趟；跑法选「不跑」时只在原地蹦跳、打滚。"),
                        Modifier.padding(top = 8.dp), fontSize = 12.sp, color = P.sub)
                }
            }
            Text(tr("小技巧：长按桌面宠物 →「躲起来」，它会侧身躲到屏幕边上只露出耳朵，点一下耳朵就探出来。"),
                Modifier.padding(top = 8.dp), fontSize = 12.sp, color = P.sub)
        }
        Gap(10.dp)
        SectionTitle(tr("桌面小组件"))
        MCard { Text(tr("长按手机桌面空白处 → 小组件 → 萌叮，有三种：会动的宠物（放大后可以直接点「喝一杯」，缩到 1×1 就是一个会动的图标）、下次提醒、重要日子倒计时。\n下拉通知栏的快捷开关里也能加一个「喝一杯」。"), fontSize = 14.sp, color = P.sub) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IconPage() {
    val ctx = LocalContext.current
    val toast = toaster()
    val cfg by Store.config.collectAsState()
    PageScaffold(tr("换桌面图标")) {
        Text(tr("宠物图标是透明底，桌面上只显示宠物本身（个别手机桌面会强制加一块底板，这是系统行为）。") +
            tr("桌面图标本身没法动；想要会动的，可以放一个 1×1 的萌叮小组件。换图标后，部分手机桌面要过几秒才刷新。"),
            fontSize = 13.sp, color = P.sub)
        Gap()
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            IconSwitcher.options.forEach { (key, label) ->
                val sel = cfg.settings.iconAlias == key
                Column(
                    Modifier.width(100.dp).padding(end = 3.dp, bottom = 3.dp).mdTile(sel)
                        .clickable { IconSwitcher.apply(ctx, key); toast(tr("已换成「{0}」", label)) }.padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (key == "default") Image(painterResource(R.drawable.logo_cat), null, Modifier.size(64.dp).clip(RoundedCornerShape(16.dp)))
                    else Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                        PetSprite(key, "idle", 64.dp)
                    }
                    Gap(6.dp)
                    Text(label, fontSize = 12.sp, color = P.ink)
                }
            }
        }
    }
}

@Composable
fun StatsPage() {
    val priv by Store.private.collectAsState()
    val cfg by Store.config.collectAsState()
    val today = Time.today()
    val thisMonth = java.time.YearMonth.from(today)
    val days = (6 downTo 0).map { today.minusDays(it.toLong()) }
    // 喝水日历和吃饭清单共用一个月份，左右切换；最早能翻到有记录的那个月
    var month by remember { mutableStateOf(thisMonth) }
    val firstDay = listOfNotNull(
        priv.water.minOfOrNull { it.t }?.let { Time.dateOf(it) },
        priv.meals.mapNotNull { runCatching { java.time.LocalDate.parse(it.day) }.getOrNull() }.minOrNull(),
    ).minOrNull()
    val first = firstDay?.let { java.time.YearMonth.from(it) }?.coerceAtMost(thisMonth) ?: thisMonth
    PageScaffold(tr("统计")) {
        MCard(padding = 12.dp) {
            NavRow(Ic.Chart, tr("趋势和周报"), tr("这一周喝水、睡觉怎么样，让宠物讲给你听")) { Nav.go("report") }
            Divider()
            NavRow(Ic.Edit, tr("改记录"), tr("今天和昨天记错的、忘记的，在这里改")) { Nav.go("records") }
        }
        MonthSwitcher(month, canPrev = month > first, canNext = month < thisMonth) { month = it }
        SectionTitle(tr("喝水日历"))
        WaterCalendar(month, cfg.settings.waterGoalMl)
        SectionTitle(tr("吃饭记录"))
        MealDays(month)
        SectionTitle(tr("最近 7 晚睡觉"))
        MCard(padding = 12.dp) {
            days.forEach { d ->
                val s = priv.sleeps.firstOrNull { it.day == d.toString() }
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    Text("${d.monthValue}/${d.dayOfMonth}", Modifier.width(56.dp), fontSize = 14.sp, color = P.sub)
                    Text(
                        if (s?.bedAt == null) tr("没记录") else buildString {
                            append(tr("{0} 睡", Time.hm(s.bedAt)))
                            s.wakeAt?.let { append(tr(" · {0} 起", Time.hm(it))) }
                            if (s.quality > 0) append(" · " + listOf("", tr("没睡好"), tr("一般"), tr("睡得好"))[s.quality])
                        }, fontSize = 14.sp, color = P.ink,
                    )
                }
            }
        }
    }
}

@Composable
internal fun MonthSwitcher(month: java.time.YearMonth, canPrev: Boolean, canNext: Boolean, onChange: (java.time.YearMonth) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(tr("‹ 上个月"), Modifier.clip(RoundedCornerShape(12.dp)).clickable(enabled = canPrev) { onChange(month.minusMonths(1)) }
            .padding(horizontal = 10.dp, vertical = 6.dp), fontSize = 14.sp, color = if (canPrev) P.mintDeep else P.line)
        Text(tr("{0}年{1}月", month.year, month.monthValue), Modifier.weight(1f), fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
            color = P.ink, textAlign = TextAlign.Center)
        Text(tr("下个月 ›"), Modifier.clip(RoundedCornerShape(12.dp)).clickable(enabled = canNext) { onChange(month.plusMonths(1)) }
            .padding(horizontal = 10.dp, vertical = 6.dp), fontSize = 14.sp, color = if (canNext) P.mintDeep else P.line)
    }
}

/** 喝水月历：一格一天，写当天喝了多少毫升；达标的格子满蓝，没达标按喝的比例浅蓝，今天描粉边 */
@Composable
private fun WaterCalendar(month: java.time.YearMonth, goal: Int) {
    val priv by Store.private.collectAsState()
    val today = Time.today()
    val byDay = remember(priv.water, month) {
        priv.water.groupBy { Time.dateOf(it.t) }.filterKeys { java.time.YearMonth.from(it) == month }
            .mapValues { (_, l) -> l.sumOf { it.ml } }
    }
    val lead = month.atDay(1).dayOfWeek.value - 1      // 周一开头
    val cells = lead + month.lengthOfMonth()
    MCard(padding = 10.dp) {
        Row(Modifier.fillMaxWidth()) {
            listOf(tr("一"), tr("二"), tr("三"), tr("四"), tr("五"), tr("六"), tr("日")).forEach {
                Text(it, Modifier.weight(1f), fontSize = 12.sp, color = P.sub, textAlign = TextAlign.Center)
            }
        }
        Gap(4.dp)
        for (row in 0 until (cells + 6) / 7) {
            Row(Modifier.fillMaxWidth()) {
                for (col in 0..6) {
                    val i = row * 7 + col - lead
                    Box(Modifier.weight(1f).padding(2.dp)) {
                        if (i in 0 until month.lengthOfMonth()) {
                            val d = month.atDay(i + 1)
                            val ml = byDay[d] ?: 0
                            val future = d.isAfter(today)
                            val met = ml >= goal
                            val bg = when {
                                future -> Color.Transparent
                                met -> P.blue
                                ml > 0 -> P.blue.copy(alpha = 0.12f + 0.4f * ml / goal.coerceAtLeast(1))
                                else -> P.line.copy(alpha = 0.45f)
                            }
                            Column(
                                Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(8.dp)).background(bg)
                                    .then(if (d == today) Modifier.border(2.dp, P.pink, RoundedCornerShape(8.dp)) else Modifier),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text("${d.dayOfMonth}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                    color = if (met) Color.White else if (future) P.sub.copy(alpha = 0.5f) else P.ink)
                                if (!future) Text(if (ml > 0) "$ml" else "-", fontSize = 10.sp, maxLines = 1,
                                    color = if (met) Color.White else P.sub)
                            }
                        }
                    }
                }
            }
        }
        Gap(6.dp)
        val counted = if (month == java.time.YearMonth.from(today)) today.dayOfMonth else month.lengthOfMonth()
        Text(tr("格子里是当天喝了多少 ml，满格蓝色 = 达到每天目标 {0}ml。这个月达标 {1} 天，", goal, byDay.count { it.value >= goal }) +
            tr("日均 {0}ml", byDay.values.sum() / counted.coerceAtLeast(1)), fontSize = 12.sp, color = P.sub)
    }
}

/** 吃饭按天列：每一餐几点打的卡、记了吃什么（有备注才显示）；新的日子在上面 */
@Composable
private fun MealDays(month: java.time.YearMonth) {
    val cfg by Store.config.collectAsState()
    val priv by Store.private.collectAsState()
    val today = Time.today()
    val last = if (month == java.time.YearMonth.from(today)) today else month.atEndOfMonth()
    val dayList = (last.dayOfMonth downTo 1).map { month.atDay(it) }
    val byDay = remember(priv.meals) { priv.meals.groupBy { it.day } }
    val week = listOf(tr("一"), tr("二"), tr("三"), tr("四"), tr("五"), tr("六"), tr("日"))
    MCard(padding = 12.dp) {
        val total = dayList.sumOf { byDay[it.toString()]?.size ?: 0 }
        Text(tr("这个月记了 {0} 餐（按现在的饭点算，计划 {1} 餐）", total, cfg.profile.meals.size * dayList.size), fontSize = 13.sp, color = P.sub)
        dayList.forEach { d ->
            Gap(8.dp)
            Divider()
            Gap(8.dp)
            val logs = (byDay[d.toString()] ?: emptyList()).sortedBy { it.t }
            Text(tr("{0}月{1}日 周{2}", d.monthValue, d.dayOfMonth, week[d.dayOfWeek.value - 1]) + if (d == today) tr(" · 今天") else "",
                fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = P.ink)
            if (logs.isEmpty()) Text(tr("这天没有吃饭记录"), Modifier.padding(start = 8.dp, top = 3.dp), fontSize = 13.sp, color = P.sub)
            logs.forEach { m ->
                Row(Modifier.fillMaxWidth().padding(start = 8.dp, top = 4.dp)) {
                    Text(tr(m.label), Modifier.width(52.dp), fontSize = 13.sp, color = P.gold, fontWeight = FontWeight.SemiBold)
                    Text(tr("{0} 打卡", Time.hm(m.t)), Modifier.width(78.dp), fontSize = 13.sp, color = P.sub)
                    if (m.note.isNotBlank()) Text(m.note, Modifier.weight(1f), fontSize = 13.sp, color = P.ink)
                }
            }
        }
    }
}

@Composable
fun PrivacyPage() {
    val ctx = LocalContext.current
    val toast = toaster()
    val cfg by Store.config.collectAsState()
    val s = cfg.settings
    var pendingExportUri by remember { mutableStateOf<android.net.Uri?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) pendingExportUri = uri
    }
    val weatherLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) setS { it.copy(localWeather = true) }
    }
    val startImport = rememberBackupImport(tr("现在的宠物、萌点、设置和健康记录会被换掉，不能恢复；便签只补上手机里没有的。")) { p ->
        Backup.apply(p)
        toast(tr("导入成功"))
        Reminders.reschedule(ctx); PetService.sync(ctx); Refresh.all(ctx)
    }
    PageScaffold(tr("隐私与数据")) {
        MCard(padding = 12.dp) {
            ToggleRow(tr("隐私锁"), tr("打开萌叮要验证指纹、面容或锁屏密码"), s.privacyLock) { v -> setS { it.copy(privacyLock = v) } }
            Divider()
            ToggleRow(tr("通知伪装"), tr("经期和关心 TA 的通知显示成「该照顾自己啦」，锁屏不出现经期字样"), s.disguise) { v -> setS { it.copy(disguise = v) } }
            Divider()
            ToggleRow(tr("本地天气"), tr("首页显示你所在地的天气。需要「大致位置」权限，坐标约 1 公里精度、只发给公开天气服务 Open-Meteo，不保存"),
                s.localWeather && Weather.permitted(ctx)) { v ->
                if (!v) { setS { it.copy(localWeather = false) }; Weather.clear() }
                else if (Weather.permitted(ctx)) setS { it.copy(localWeather = true) }
                else weatherLauncher.launch(android.Manifest.permission.ACCESS_COARSE_LOCATION)
            }
        }
        SectionTitle(tr("数据存在哪里"))
        MCard {
            Text(tr("经期、喝水、吃饭、睡觉记录默认只存在这台手机上，并用手机系统的密钥加密；设置和宠物存在本机。"),
                fontSize = 14.sp, color = P.ink)
            Gap(8.dp)
            NavRow(Ic.Lock, tr("隐私政策"), tr("完整的信息收集、权限和第三方服务说明")) { Nav.go("policy") }
        }
        SectionTitle(tr("本地备份（换手机用）"))
        MCard {
            Text(tr("导出一个用你自己设的密码加密的备份文件，换手机后导入。忘了密码就打不开。便签里的图片、录音和视频不在备份里。"), fontSize = 13.sp, color = P.sub)
            Text(if (cfg.lastBackupAt > 0) tr("上次备份：{0}", Time.dateOf(cfg.lastBackupAt)) else tr("还没有备份过"), Modifier.padding(top = 4.dp), fontSize = 13.sp, color = P.ink)
            Gap(10.dp)
            HRow {
                GhostButton(tr("导出备份"), Modifier.weight(1f), icon = Ic.Box) { exportLauncher.launch(tr("萌叮备份-{0}.mdbk", Time.todayStr())) }
                GhostButton(tr("导入备份"), Modifier.weight(1f), icon = Ic.Box) { startImport() }
            }
        }
        SectionTitle(tr("注销账号"))
        MCard(padding = 12.dp) {
            NavRow(Ic.Trash, tr("注销账号"), tr("删除本机全部数据，停止所有提醒，回到首次使用")) { Nav.go("erase") }
        }
    }
    pendingExportUri?.let { uri ->
        var pw by remember(uri) { mutableStateOf("") }
        var error by remember(uri) { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { pendingExportUri = null },
            title = { Text(tr("给备份设个密码")) },
            text = {
                Column {
                    OutlinedTextField(pw, { pw = it; error = null }, singleLine = true, label = { Text(tr("密码（至少 4 位）")) },
                        visualTransformation = PasswordVisualTransformation())
                    DialogError(error)
                }
            },
            confirmButton = {
                TextButton({
                    if (pw.length < 4) { error = tr("密码至少 4 位"); return@TextButton }
                    val ok = runCatching {
                        ctx.contentResolver.openOutputStream(uri)!!.use { it.write(Backup.export(pw)) }
                    }.isSuccess
                    if (ok) Store.update { it.copy(lastBackupAt = Time.now()) }
                    toast(if (ok) tr("备份已导出，请记住密码") else tr("导出失败"))
                    pendingExportUri = null
                }) { Text(tr("确定")) }
            },
            dismissButton = { TextButton({ pendingExportUri = null }) { Text(tr("取消")) } },
        )
    }
}

@Composable
fun PermissionsPage() {
    PageScaffold(tr("权限与提醒保障")) {
        Text(tr("提醒不准时、宠物突然消失，大多是被手机省电功能关掉了。把下面的都打开就好。"), fontSize = 13.sp, color = P.sub)
        Gap()
        PermissionList(includeOptional = true)

    }
}

@Composable
fun AboutPage() {
    PageScaffold(tr("关于萌叮")) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Image(painterResource(LocalUiTheme.current.logo), null, Modifier.size(120.dp).clip(RoundedCornerShape(32.dp)))
        }
        Gap()
        // 开发版（BuildConfig.DEV_TOOLS）才有：连点版本号 7 下打开开发菜单（强制首页小镇的时间 / 天气）；test 版版本号不能点
        val ctx = LocalContext.current
        val toast = toaster()
        var taps by remember { mutableStateOf(0) }
        if (com.mengding.app.BuildConfig.DEV_TOOLS) androidx.compose.runtime.LaunchedEffect(Unit) { com.mengding.app.unity.DevScene.load(ctx) }
        val versionMod = if (!com.mengding.app.BuildConfig.DEV_TOOLS) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) {
                if (++taps >= 7 && !com.mengding.app.unity.DevScene.unlocked) { com.mengding.app.unity.DevScene.unlock(ctx); toast(tr("已打开开发菜单")) }
            }
        Text(tr("萌叮 {0}", com.mengding.app.BuildConfig.VERSION_NAME), versionMod, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = P.ink,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Gap()
        MCard {
            Text(tr("一只小宠物陪你按时喝水、吃饭、睡觉，照顾好自己。"), fontSize = 14.sp, color = P.ink)
            Gap(8.dp)
            Text(tr("经期预测仅供参考，不构成医疗建议。"), fontSize = 13.sp, color = P.sub)
        }
        // 卡片之间留够空：奶油风有柔和投影、漫画 / 像素风有硬投影，挨着放会叠在一起
        Gap(14.dp)
        UpdateCard()
        if (com.mengding.app.BuildConfig.DEV_TOOLS && com.mengding.app.unity.DevScene.unlocked) { Gap(14.dp); DevSceneCard() }
        Gap(14.dp)
        MCard {
            NavRow(Ic.Note, tr("用户服务协议"), tr("使用规则、账号与注销、原创素材版权")) { Nav.go("terms") }
            NavRow(Ic.Lock, tr("隐私政策"), tr("收集哪些信息、权限用途、第三方服务清单")) { Nav.go("policy") }
            NavRow(Ic.Shield, tr("开源许可"), tr("用到的开源项目和素材")) { Nav.go("licenses") }
            NavRow(Ic.Speech, tr("联系作者"), tr("问题反馈、合作、素材使用许可")) { Nav.go("contact") }
        }
        Spacer(Modifier.height(1.dp))
    }
}

/** 开发菜单：强制首页 HD-2D 小镇的时间 / 天气（只改发给 Unity 的环境，不改数据） */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun DevSceneCard() {
    val ctx = LocalContext.current
    val dev = com.mengding.app.unity.DevScene
    MCard {
        Text(tr("开发菜单（测试用）"), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = P.ink)
        Text(tr("强制首页小镇的时间和天气，看不同光照；不改任何数据。"), fontSize = 12.sp, color = P.sub)
        Gap(8.dp)
        Text(tr("时间"), fontSize = 13.sp, color = P.ink)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
            dev.HOURS.forEach { t ->
                Pill(t?.let { "%d:%02d".format(it.first, it.second) } ?: tr("跟随"), dev.time == t) { dev.setTime(ctx, t) }
            }
        }
        Gap(8.dp)
        Text(tr("天气"), fontSize = 13.sp, color = P.ink)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
            dev.WEATHERS.forEach { w -> Pill(w?.let { tr(it) } ?: tr("跟随"), dev.weather == w) { dev.setWeather(ctx, w) } }
        }
        Gap(8.dp)
        TextButton({ dev.lock(ctx) }) { Text(tr("关闭开发菜单（恢复跟随）"), fontSize = 13.sp) }
    }
}

/** 气泡样式预览：用场景里同一套画法画一个「你好呀」，尾巴指向下方中间 */
@Composable
private fun BubblePreview(style: String, modifier: Modifier) {
    val ctx = LocalContext.current
    val bubble = remember { SceneBubble() }
    val bounds = remember { android.graphics.RectF() }
    androidx.compose.foundation.Canvas(modifier) {
        drawContext.canvas.nativeCanvas.let { nc ->
            bounds.set(2f, 2f, size.width - 2f, size.height - 2f)
            bubble.draw(nc, tr("你好呀"), 0.0, size.width / 2, size.height - 2f, 12f * density, 12f * density, false,
                bounds, density, density * .85f, BubbleSkins.of(ctx, style), pop = false)
        }
    }
}

/** 宠物说话与叫声（需求：宠物文字气泡、点击叫声） */
@Composable
fun SpeechPage() {
    val ctx = LocalContext.current
    val toast = toaster()
    val cfg by Store.config.collectAsState()
    val s = cfg.settings
    var editing by remember { mutableStateOf<Int?>(null) }   // -1 = 新增
    PageScaffold(tr("宠物说话与叫声")) {
        MCard(padding = 12.dp) {
            ToggleRow(tr("点宠物时叫一声"), tr("点击或按住宠物，发出它独特的叫声"), s.petSoundOn) { v -> setS { it.copy(petSoundOn = v) } }
            Divider()
            ToggleRow(tr("桌面宠物说话"), tr("隔一段时间在宠物旁边冒一个文字气泡"), s.speechOn) { v -> setS { it.copy(speechOn = v) } }
            if (s.speechOn) {
                Text(tr("多久说一次"), Modifier.padding(top = 8.dp), fontSize = 13.sp, color = P.sub)
                Gap(6.dp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    listOf(15, 30, 60, 120).forEach { m ->
                        Pill(if (m < 60) tr("{0}分钟", m) else tr("{0}小时", m / 60), s.speechIntervalMin == m,
                            modifier = Modifier.weight(1f)) { setS { it.copy(speechIntervalMin = m) } }
                    }
                }
                Gap(8.dp)
            }
        }
        Gap(8.dp)
        Text(tr("需要打开「宠物显示 → 桌面悬浮宠物」才能在桌面上看到气泡；你设定的睡觉时段里不说话。"), fontSize = 12.sp, color = P.sub)
        SectionTitle(tr("气泡样式（首页场景、桌面宠物、提示里宠物说的话都用这一套）"))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            BubbleSkins.styles.forEach { (k, label) ->
                Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                    .border(2.dp, if (s.bubbleStyle == k) P.mint else P.line, RoundedCornerShape(14.dp))
                    .background(Color(0xFFDDEFD9)).clickable { setS { it.copy(bubbleStyle = k) } }.padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    BubblePreview(k, Modifier.fillMaxWidth().height(54.dp))
                    Text(label, fontSize = 11.sp, color = if (s.bubbleStyle == k) P.mintDeep else P.ink,
                        fontWeight = if (s.bubbleStyle == k) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
        SectionTitle(tr("气泡里的话（{0} 句，随机说）", s.phrases.size))
        MCard(padding = 12.dp) {
            s.phrases.forEachIndexed { i, ph ->
                Row(Modifier.fillMaxWidth().clickable { editing = i }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(ph, Modifier.weight(1f), fontSize = 15.sp, color = P.ink)
                    androidx.compose.material3.Icon(Ic.Edit, null, Modifier.size(16.dp), tint = P.sub)
                }
                if (i < s.phrases.lastIndex) Divider()
            }
        }
        Gap(10.dp)
        HRow {
            GhostButton(tr("加一句"), icon = Ic.Plus) { editing = -1 }
            GhostButton(tr("恢复默认")) { setS { it.copy(phrases = com.mengding.app.data.DEFAULT_PHRASES) }; toast(tr("已恢复默认的 9 句")) }
        }
        Gap(10.dp)
        PrimaryButton(tr("让它现在说一句"), icon = Ic.Speech) {
            val ok = PetService.instance?.speak(com.mengding.app.pet.Speech.phrase(), sound = false) ?: false
            if (!ok) toast(tr("桌面悬浮宠物没开，看不到气泡"))
            else toast(tr("看看桌面上的宠物"))
        }
    }
    editing?.let { idx ->
        var text by remember(idx) { mutableStateOf(if (idx >= 0) tr(s.phrases[idx]) else "") }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (idx >= 0) tr("改这句话") else tr("加一句话")) },
            text = { OutlinedTextField(text, { text = it.take(30) }, singleLine = true, label = { Text(tr("最多 30 个字")) }) },
            confirmButton = {
                TextButton({
                    val t = text.trim()
                    if (t.isNotEmpty()) setS { st ->
                        st.copy(phrases = if (idx >= 0) st.phrases.toMutableList().also { it[idx] = t } else st.phrases + t)
                    }
                    editing = null
                }) { Text(tr("保存")) }
            },
            dismissButton = {
                if (idx >= 0) TextButton({
                    if (s.phrases.size > 1) setS { st -> st.copy(phrases = st.phrases.filterIndexed { i, _ -> i != idx }) }
                    else toast(tr("至少留一句"))
                    editing = null
                }) { Text(tr("删除"), color = P.danger) }
                else TextButton({ editing = null }) { Text(tr("取消")) }
            },
        )
    }
}

/** 界面主题选择：6 套（经典 + 5 套插画主题），点一下立即生效 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ThemePage() {
    val toast = toaster()
    val cfg by Store.config.collectAsState()
    PageScaffold(tr("界面主题")) {
        SectionTitle(tr("首页动态背景"))
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val on3d = com.mengding.app.unity.UnityHost.supported && cfg.settings.home3d
            if (com.mengding.app.unity.UnityHost.supported) Pill(tr("特殊场景"), on3d) { setS { it.copy(home3d = true) } }
            (listOf("auto" to tr("自动")) + Scenes.ALL.toList()).forEach { (k, label) ->
                Pill(label, !on3d && cfg.settings.homeScene == k) { setS { it.copy(homeScene = k, home3d = false) } }
            }
        }
        // 「特殊场景」只有 HD-2D 一种风格，不再出风格选择；选了特殊场景才出「开启遥控杆」
        if (com.mengding.app.unity.UnityHost.supported && cfg.settings.home3d) {
            Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(tr("开启遥控杆"), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = P.ink)
                    Text(tr("在小镇和宠物部屋里用 360° 遥控杆控制带出门的宠物行走"), fontSize = 12.sp, color = P.sub)
                }
                MdSwitch(cfg.settings.joystick, onChange = { on -> setS { it.copy(joystick = on) }; toast(if (on) tr("遥控杆已开启，在场景左下角") else tr("遥控杆已关闭")) })
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(tr("显示小地图"), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = P.ink)
                    Text(tr("场景左上角显示整张地图缩略图、宠物位置、光圈和当前镜头框"), fontSize = 12.sp, color = P.sub)
                }
                MdSwitch(cfg.settings.minimap, onChange = { on -> setS { it.copy(minimap = on) }; toast(if (on) tr("小地图已开启，在场景左上角") else tr("小地图已关闭")) })
            }
        }
        StylePicker(cfg.settings.uiStyle)
        SectionTitle(tr("界面主题"))
        Themes.all.forEach { t ->
            val sel = cfg.settings.uiTheme == t.key
            Column(
                Modifier.fillMaxWidth().padding(bottom = 12.dp, end = 3.dp).mdTile(sel, t.primary, radius = 22.dp)
                    .clickable { setS { it.copy(uiTheme = t.key) }; toast(tr("已换成「{0}」", t.name)) }.padding(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(painterResource(t.logo), null, Modifier.size(64.dp).clip(RoundedCornerShape(18.dp)))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(t.name, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = P.ink)
                            Spacer(Modifier.width(8.dp))
                            Box(Modifier.size(14.dp).clip(RoundedCornerShape(7.dp)).background(t.primary))
                            if (sel) { Spacer(Modifier.width(8.dp)); Text(tr("使用中"), fontSize = 12.sp, color = tagInk(t.primaryDeep)) }
                        }
                    }
                }
                Gap(10.dp)
                // 预览：当前界面风格的图标配上这套主题的颜色，和首页看到的一样
                androidx.compose.runtime.CompositionLocalProvider(LocalUiTheme provides t) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround, verticalAlignment = Alignment.CenterVertically) {
                        PxOrIcon(PxArts.Today, StyleIcons.Today, null, 38.dp)
                        PxOrIcon(PxArts.Room, StyleIcons.Room, null, 38.dp)
                        PxOrIcon(PxArts.Notes, StyleIcons.Notes, null, 38.dp)
                        PxOrIcon(PxArts.Games, StyleIcons.Games, null, 38.dp)
                    }
                }
            }
        }
    }
}

/** 饭点编辑：改时间、点笔改名字、加一餐 / 去掉最后一餐。个人资料页和提醒设置页共用 */
@Composable
fun MealTimesEditor() {
    val ctx = LocalContext.current
    val cfg by Store.config.collectAsState()
    val meals = cfg.profile.meals
    fun setMeals(f: (List<com.mengding.app.data.Meal>) -> List<com.mengding.app.data.Meal>) {
        Store.update { it.copy(profile = it.profile.copy(meals = f(it.profile.meals))) }
        Reminders.reschedule(ctx)
    }
    var renaming by remember { mutableStateOf(-1) }
    MCard(padding = 12.dp) {
        meals.forEachIndexed { i, m ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    TimeRow(tr(m.label), m.time) { t -> setMeals { l -> l.toMutableList().also { it[i] = m.copy(time = t) } } }
                }
                RoundIcon(Ic.Edit, 30.dp) { renaming = i }
            }
            if (i < meals.lastIndex) Divider()
        }
    }
    Gap(8.dp)
    HRow {
        if (meals.size < 5) GhostButton(tr("加一餐"), icon = Ic.Plus) {
            setMeals { it + com.mengding.app.data.Meal(if (it.size == 3) "下午茶" else "夜宵", if (it.size == 3) "15:30" else "21:30") }
        }
        if (meals.size > 1) GhostButton(tr("去掉最后一餐"), icon = Ic.Minus) { setMeals { it.dropLast(1) } }
    }
    if (renaming in meals.indices) {
        var name by remember(renaming) { mutableStateOf(meals[renaming].label) }
        val taken = meals.withIndex().any { (j, m) -> j != renaming && m.label == name.trim() }
        AlertDialog(
            onDismissRequest = { renaming = -1 },
            title = { Text(tr("这一餐叫什么")) },
            text = {
                Column {
                    OutlinedTextField(name, { name = it.take(6) }, singleLine = true)
                    if (taken) Text(tr("已经有一餐叫这个名字了"), fontSize = 12.sp, color = P.pink)
                }
            },
            confirmButton = {
                TextButton({
                    val i = renaming
                    setMeals { l -> l.toMutableList().also { it[i] = it[i].copy(label = name.trim()) } }
                    renaming = -1
                }, enabled = name.isNotBlank() && !taken) { Text(tr("确定")) }
            },
            dismissButton = { TextButton({ renaming = -1 }) { Text(tr("取消")) } },
        )
    }
}

/** 界面风格：弹窗、提示、按钮、开关、输入框、日期时间选择的 4 套画风，每套画一个小弹窗当预览，点「试一下」弹出真的 */
@Composable
private fun StylePicker(current: String) {
    val toast = toaster()
    var demo by remember { mutableStateOf<String?>(null) }
    SectionTitle(tr("界面风格"))
    MdStyles.all.chunked(2).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            row.forEach { st ->
                val sel = st.key == current
                androidx.compose.runtime.CompositionLocalProvider(LocalMdStyle provides st) {
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(18.dp))
                            .border(if (sel) 2.dp else 1.dp, if (sel) P.mint else P.line, RoundedCornerShape(18.dp))
                            .background(P.cream).clickable { setS { it.copy(uiStyle = st.key) }; toast(tr("已换成「{0}」", st.name)) }
                            .padding(12.dp),
                    ) {
                        // 迷你弹窗
                        Column(Modifier.fillMaxWidth().padding(end = 5.dp, bottom = 5.dp).mdPanel(strong = true).padding(10.dp)) {
                            Text(tr("领取奖励？"), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = P.ink)
                            Gap(6.dp)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                MdSwitch(true, {})
                                Spacer(Modifier.weight(1f))
                                MdButton({ demo = st.key }, Modifier.height(30.dp), role = MdRole.SOLID,
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 2.dp)) {
                                    Text(tr("试一下"), fontSize = 12.sp)
                                }
                            }
                        }
                        Gap(8.dp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(st.name, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = P.ink)
                            if (sel) { Spacer(Modifier.width(6.dp)); Text(tr("使用中"), fontSize = 11.sp, color = P.mintDeep) }
                        }
                    }
                }
            }
        }
    }
    demo?.let { key ->
        androidx.compose.runtime.CompositionLocalProvider(LocalMdStyle provides MdStyles.of(key)) {
            var on by remember { mutableStateOf(true) }
            var name by remember { mutableStateOf("") }
            var pickDate by remember { mutableStateOf(false) }
            MdDialog(
                onDismissRequest = { demo = null },
                title = { Text(tr("领取奖励？")) },
                text = {
                    Column {
                        Text(tr("今天的喝水任务完成啦，可以领 20 萌点。"))
                        Gap(10.dp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(tr("同时提醒明天"), Modifier.weight(1f)); MdSwitch(on, { on = it })
                        }
                        Gap(8.dp)
                        OutlinedTextField(name, { name = it.take(12) }, Modifier.fillMaxWidth(), label = { Text(tr("给奖励起个名字")) },
                            placeholder = { Text(tr("比如：小鱼干")) }, singleLine = true)
                        Gap(8.dp)
                        TextButton({ pickDate = true }) { Text(tr("看看日期选择")) }
                    }
                },
                confirmButton = { TextButton({ demo = null; MdToasts.show(tr("领取成功，萌点 +20")) }) { Text(tr("领取")) } },
                dismissButton = { TextButton({ demo = null }) { Text(tr("取消")) } },
            )
            if (pickDate) DateDialog({ pickDate = false }) { pickDate = false; MdToasts.show(tr("选了 {0}", it)) }
        }
    }
}
