package com.mengding.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mengding.app.R
import com.mengding.app.data.Store
import com.mengding.app.logic.Actions
import com.mengding.app.logic.Economy
import com.mengding.app.logic.Period
import com.mengding.app.logic.PetSim
import com.mengding.app.logic.Time
import com.mengding.app.notify.Reminders
import com.mengding.app.unity.UnityHost
import com.mengding.app.widget.Refresh
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.runtime.DisposableEffect
import com.mengding.app.pet.PetFx
import com.mengding.app.pet.PetVoice
import com.mengding.app.pet.Outfits
import com.mengding.app.pet.Speech
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.unit.Dp

@Composable
fun HomeScreen() {
    val ctx = LocalContext.current
    val toast = toaster()
    val cfg by Store.config.collectAsState()
    val priv by Store.private.collectAsState()
    val fx by PetFx.transient.collectAsState()
    var now by remember { mutableLongStateOf(Time.now()) }
    LaunchedEffect(fx) {
        // 临时动作结束后刷新一下
        while (true) { delay(1000); now = Time.now() }
    }
    val pet = PetSim.outing(cfg)
    val action = remember(cfg, priv, fx, now / 2000) { PetFx.actionFor(pet, cfg) }
    var menu by remember { mutableStateOf(false) }
    var bubble by remember { mutableStateOf<String?>(null) }
    var inventory by remember { mutableStateOf<String?>(null) }
    val homeScroll = rememberScrollState()
    LaunchedEffect(inventory) { homeScroll.animateScrollTo(0) }
    // 本地天气：用户没同意之前不读位置，只显示一个"看本地天气"的入口
    var weather by remember { mutableStateOf<String?>(null) }
    var askLocation by remember { mutableStateOf(false) }
    val locationLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) Store.update { it.copy(settings = it.settings.copy(localWeather = true)) }
        else toast("没有位置权限，就不显示本地天气了")
    }
    val weatherOn = cfg.settings.localWeather && Weather.permitted(ctx)
    LaunchedEffect(weatherOn) {
        weather = if (weatherOn) { weather ?: "定位中…" ; Weather.local(ctx) } else null
    }
    LaunchedEffect(bubble) { if (bubble != null) { delay(3500); bubble = null } }
    // 宠物隔 1～3 分钟（随机）按当前状态冒一个像素表情：开心 → 大笑 / 爱心，饿了渴了 → 生气，累了难过 → 哭……睡着时不冒
    val petIdForEmote = pet?.id
    LaunchedEffect(petIdForEmote) {
        while (petIdForEmote != null) {
            delay(kotlin.random.Random.nextLong(60_000, 180_001))
            val p = PetSim.outing(Store.cfg) ?: continue
            if (p.sleeping || bubble != null || !com.mengding.app.pet.Emotes.has(ctx, p.species)) continue
            bubble = com.mengding.app.logic.BubbleText.encode("", com.mengding.app.logic.PetMood.emotes(com.mengding.app.logic.PetMood.of(p)).random())
        }
    }
    // 完成自定义提醒等：宠物冒一句夸奖
    val said by PetFx.said.collectAsState()
    LaunchedEffect(said) { said?.let { (text, at) -> if (Time.now() - at < 5000) bubble = text } }
    // 记录、萌点、宠物、衣服变了就看看有没有新徽章（停一下再结算，连点时不重复弹）
    val notesNow by Store.notes.collectAsState()
    LaunchedEffect(cfg.economy, cfg.pets.size, priv.water.size, priv.meals.size, priv.sleeps, notesNow.notes.size) {
        delay(800)
        BadgeFx.queue += Actions.settleBadges(ctx)
    }
    val missed by Reminders.missedNotice.collectAsState()
    // 新手轻提示：3D / HD-2D 首页多两条（缩放拖动、展开横屏）
    val use3dTips = UnityHost.supported && cfg.settings.home3d
    CoachFor("home", buildList {
        add(Coach.Tip("home_stage", "点一下宠物摸摸它；按住不放会弹出更多玩法"))
        if (use3dTips) {
            add(Coach.Tip("home_stage", "两根手指捏合可以缩放，拖动看看整个小镇"))
            add(Coach.Tip("home_more", "点「更多 ›」展开横屏，逛逛全屋"))
        } else add(Coach.Tip("home_stage", "宠物脖子上的小铃铛点一下会「叮」，它会抬头看你"))
        add(Coach.Tip("home_tasks", "这里是今日小任务：做完点「领取」，3 条全完成再送全勤奖"))
    })

    // 首页 3D 小屋：Kotlin 管数据，Unity 管场景（JSON 协议见 unity/UnityHost.kt）。
    // 首页 UI ↔ 房间家具：体力 ↔ 床，喂食 / 饮水 / 喝水打卡 ↔ 食盆水碗，换装 ↔ 衣柜，时间天气 ↔ 窗外和院子的天空，便签 / 解压游戏 ↔ 书桌电脑。
    // 场景数据都在 Unity 自己的资源里；万一读不出来（Unity 报 scene_failed），退回 2D 动态场景
    val use3d = UnityHost.supported && cfg.settings.home3d && !UnityHost.sceneBroken
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { com.mengding.app.unity.DioramaPack.cleanOld(ctx.applicationContext) } }
    var deskChooser by remember { mutableStateOf(false) }
    // 3D 小屋里换装要先去衣柜：小蜜走到衣柜前、打开衣柜（Unity 回 wardrobe_opened）后才弹衣柜面板，穿上 / 脱下都在衣柜前完成；
    // 面板关上时衣柜也关上，小蜜出来转一圈。喂食 / 饮水打开面板时它先走到食盆边等着。
    var wardrobeWaiting by remember { mutableStateOf(false) }
    val openPanel: (String) -> Unit = { cat ->
        when {
            !use3d || pet == null || !UnityHost.ready -> inventory = cat
            cat == "outfit" -> if (inventory != "outfit" && !wardrobeWaiting) { wardrobeWaiting = true; UnityHost.command("wardrobe_open") }
            else -> { inventory = cat; UnityHost.goTo("food_bowl") }
        }
    }
    LaunchedEffect(wardrobeWaiting) {
        // Unity 那边万一没回话（没起来、被打断），别让按钮点了没反应
        if (wardrobeWaiting) { delay(12_000); if (wardrobeWaiting) { wardrobeWaiting = false; inventory = "outfit" } }
    }
    var lastPanel by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(inventory) {
        if (use3d && lastPanel == "outfit" && inventory != "outfit") UnityHost.wardrobeClose()
        lastPanel = inventory
    }
    // HD-2D 小镇的背景音乐（小喇叭开关在相框左下角）
    val hd2dHome = use3d   // 特殊场景只剩 HD-2D 小镇
    if (hd2dHome) HomeMusic(cfg.settings.homeMusic)
    if (use3d) {
        val ctxB = androidx.compose.ui.platform.LocalContext.current
        LaunchedEffect(cfg.settings.bubbleStyle, UnityHost.ready) { UnityHost.bubbleSkin(ctxB, cfg.settings.bubbleStyle) }
    }
    // 没有宠物出门（都在宠物部屋里）：场景照常显示，只是不能操作 —— 告诉小镇「都在家」，它就把宠物放进部屋、只展示
    val homePet = cfg.pets.firstOrNull()
    if (use3d && pet == null && homePet != null) {
        val owned = remember(cfg.pets) { cfg.pets.map { it.species } }
        // HD-2D 场景（小镇、宠物部屋）暂时不显示宠物服装：发空列表；服装数据、商店和其他场景不受影响
        val homeWorn = if (hd2dHome) emptyList() else homePet.worn
        LaunchedEffect(homePet.species, homeWorn, owned, UnityHost.ready) { UnityHost.setPet(homePet.species, "idle", homeWorn, owned, outing = false) }
    }
    if (use3d && pet != null) {
        val mood = remember(cfg, priv, now / 2000) { PetFx.actionFor(pet, cfg, isOuting = false) }
        // 一并告诉小镇：已拥有哪些宠物、这只是不是带出门的（只有带出门的能在场景里操作，其余已拥有的在宠物部屋里待着）
        val owned = remember(cfg.pets) { cfg.pets.map { it.species } }
        val outing = cfg.outingId == pet.id
        // HD-2D 场景暂时不显示宠物服装（同上）：换装面板照常可用，只是不把衣服发给 HD-2D 场景
        val sceneWorn = if (hd2dHome) emptyList() else pet.worn
        LaunchedEffect(pet.species, mood, sceneWorn, owned, outing, UnityHost.ready) { UnityHost.setPet(pet.species, mood, sceneWorn, owned, outing) }
        val coins = cfg.economy.points
        LaunchedEffect(pet.stamina.toInt(), pet.satiety.toInt(), pet.hydration.toInt(), coins, UnityHost.ready) {
            UnityHost.stats(pet.stamina.toInt(), pet.satiety.toInt(), pet.hydration.toInt(), coins)
        }
        // 金币涨了：房间里从食盆飞出金币（金币已经在 Kotlin 这边记好账，Unity 只演）
        var lastCoins by remember { mutableStateOf(coins) }
        LaunchedEffect(coins) { if (coins > lastCoins) UnityHost.coins(coins - lastCoins, UnityHost.nextId("coins")); lastCoins = coins }
        LaunchedEffect(now / 60_000, Weather.code, Weather.tempC, UnityHost.ready) {
            val t = Time.dateTimeOf(now)
            val code = Weather.code
            UnityHost.env(t.hour, t.minute, t.hour >= 19 || t.hour < 6, code?.let { Weather.name(it) } ?: "晴",
                Weather.tempC, Weather.rainy(code), Weather.snowy(code))
        }
        LaunchedEffect(fx) {
            val f = fx ?: return@LaunchedEffect
            val id = "fx-${f.start}" // 同一个临时动作只演一次，页面重建也不会重播
            when (f.action) {
                "eat" -> UnityHost.command("feed", id)
                "drink" -> UnityHost.command("drink", id)
                "spin", "roll", "bow", "easter" -> UnityHost.command("spin", id)
            }
        }
        // 换了衣服不用再单独发指令：setPet 带着 outfits 过去，Unity 发现变了就在衣柜前换（衣柜没开会先走过去开）
        // 3D 小屋的气泡由 Unity 画；HD-2D 小镇的气泡由 App 自己画在场景上面（Hd2dBubbles），不用发过去
        LaunchedEffect(bubble) { if (!hd2dHome) bubble?.let { com.mengding.app.logic.BubbleText.plain(it).takeIf { s -> s.isNotBlank() }?.let { s -> UnityHost.say(s) } } }
        LaunchedEffect(pet.species) {
            UnityHost.events.collect { evt ->
                when (evt.optString("evt")) {
                    // 在房间里被摸醒 / 点地面叫醒：App 这边也把「沉睡」状态解除，首页文字跟着变
                    "woken" -> Actions.wakeByTouch(ctx)
                    // 小镇里宠物自己说的话（被叫醒、衣柜开了……）：HD-2D 由 App 画气泡
                    "say" -> if (hd2dHome && evt.optString("source") == "pet") evt.optString("text").takeIf { it.isNotBlank() }?.let { bubble = it }
                    "wardrobe_opened" -> if (wardrobeWaiting) { wardrobeWaiting = false; inventory = "outfit" }
                    "petted" -> {
                        Actions.petPet(ctx)
                        PetVoice.play(ctx, pet.species)
                        if (hd2dHome) bubble = Speech.bubble(pet, com.mengding.app.pet.Emotes.has(ctx, pet.species))
                        else UnityHost.say(Speech.phrase())
                    }
                    // 点房间里的家具 = 点首页对应的按钮
                    "prop_tap" -> when (evt.optString("prop")) {
                        "food_bowl" -> openPanel("food")
                        "water_bowl" -> openPanel("drink")
                        "wardrobe" -> openPanel("outfit")
                        "desk" -> deskChooser = true
                        "bed" -> toast(Actions.lull(ctx))
                        "window", "sky" -> if (weather == null) askLocation = true else toast("现在 ${Time.hm(Time.now())} · $weather")
                    }
                }
            }
        }
    }
    BackHandler(use3d && UnityHost.expanded) { UnityHost.collapse() }
    // 全屋展开时横屏铺满（顺手藏掉状态栏），收起或离开首页恢复竖屏
    // 4.0.27：手机收起后直接转回竖屏（以前交给系统，手机还横着拿时首页会一直横着）；平板和折叠屏内屏照旧跟随系统，离开首页也放开
    val activity = ctx as? android.app.Activity
    val roomExpanded = use3d && UnityHost.expanded
    val isPhone = androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp < 600
    var wasExpanded by remember { mutableStateOf(false) }
    LaunchedEffect(roomExpanded) {
        val a = activity ?: return@LaunchedEffect
        if (roomExpanded) wasExpanded = true
        a.requestedOrientation = when {
            roomExpanded -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            wasExpanded && isPhone -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            else -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        val bars = androidx.core.view.WindowCompat.getInsetsController(a.window, a.window.decorView)
        bars.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (roomExpanded) bars.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        else bars.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
    }
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose {
            activity?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            activity?.let { androidx.core.view.WindowCompat.getInsetsController(it.window, it.window.decorView).show(androidx.core.view.WindowInsetsCompat.Type.systemBars()) }
        }
    }
    BackHandler(inventory != null) { inventory = null }

    BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding()) {
    val expanded = use3d && UnityHost.expanded
    LaunchedEffect(expanded) { if (expanded) homeScroll.scrollTo(0) }
    val frameHeight = if (expanded) maxHeight - 16.dp else if (inventory != null) maxHeight * 0.39f else 286.dp
    Column(Modifier.fillMaxSize().verticalScroll(homeScroll, enabled = inventory == null && !expanded).padding(horizontal = 16.dp)) {
        // 顶部：有提醒该响没响（手机把闹钟清了）→ 提示去体检；打开 App 时已经顺手重排了
        if (missed && inventory == null && !expanded) {
            Row(Modifier.fillMaxWidth().padding(top = 10.dp, end = 2.dp).mdBlock(P.pink)
                .clickable { Reminders.missedNotice.value = false; Nav.go("health") }.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Ic.Bell, null, Modifier.size(18.dp), tint = P.pink)
                Spacer(Modifier.width(8.dp))
                Text("刚才有提醒没响，去体检一下", Modifier.weight(1f), fontSize = 14.sp, color = P.ink)
                Icon(Ic.Close, "关掉", Modifier.size(18.dp).clickable { Reminders.missedNotice.value = false }, tint = P.sub)
            }
        }
        // 顶部：时间、天气与问候
        if (inventory == null && !expanded) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                val h = Time.dateTimeOf(now).hour
                val hello = when (h) { in 5..10 -> "早上好"; in 11..13 -> "中午好"; in 14..17 -> "下午好"; else -> "晚上好" }
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(Time.hm(now), fontSize = 25.sp, fontWeight = FontWeight.Bold, color = P.ink)
                    Spacer(Modifier.width(12.dp))
                    val scope = androidx.compose.runtime.rememberCoroutineScope()
                    Text(weather ?: "☁ 看本地天气", fontSize = 12.sp, color = if (weather == null) P.mintDeep else P.sub,
                        modifier = Modifier.padding(bottom = 3.dp).clip(RoundedCornerShape(8.dp)).clickable {
                            if (weatherOn) scope.launch { weather = "刷新中…"; weather = Weather.local(ctx, force = true) }
                            else askLocation = true
                        }.padding(horizontal = 4.dp))
                }
                Text("$hello，${cfg.profile.nickname.ifBlank { "朋友" }} · ${Time.today().monthValue}月${Time.today().dayOfMonth}日", fontSize = 13.sp, color = P.sub)
            }
            Row(
                Modifier.mdTag(P.pink).padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PointsIcon(20.dp)
                Spacer(Modifier.width(4.dp))
                Text("${cfg.economy.points}", fontWeight = FontWeight.Bold, color = P.ink)
            }
            Spacer(Modifier.width(8.dp))
            val can = Economy.canCheckIn(cfg)
            MdButton({ toast(Actions.checkIn(ctx)) }, Modifier.height(36.dp), enabled = can, role = MdRole.SOLID,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 2.dp)) { Text(if (can) "签到" else "已签到", fontSize = 14.sp) }
        }
        Gap(10.dp)
        Box(Modifier.coachTarget("home_tasks")) { TodayTasksCard() }
        Gap(10.dp)
        } else Gap(8.dp)

        // 宠物舞台
        if (pet != null) PetStage(pet.name, pet.species, action, PetSim.describe(pet, now < PetFx.wokenUntil), bubble, pet.worn, Outfits.cuteness(ctx, pet.worn),
            onPress = { PetVoice.play(ctx, pet.species) },
            onTap = { Actions.petPet(ctx); bubble = Speech.bubble(pet, com.mengding.app.pet.Emotes.has(ctx, pet.species)) }, onLong = { menu = true }, stageHeight = frameHeight, use3d = use3d,
            expanded = expanded, onInventory = openPanel)
        // 宠物都召回了：相框和场景照样在，只能看不能操作；提示去宠物部屋带一只出门
        else if (homePet != null) PetStage("没有宠物出门", homePet.species, "sleep", "都在宠物部屋，去部屋带一只出门吧", null, emptyList(), 0,
            onPress = {}, onTap = { toast("现在没有宠物出门，去宠物部屋选一只带出门才能互动") }, onLong = {}, stageHeight = frameHeight, use3d = use3d,
            expanded = expanded, onInventory = {}, showPet = false)
        // 体力 / 饱食 / 水分 和 食物 / 饮料 / 服装 快捷按钮包在同一个框里
        Gap(10.dp)
        MCard(padding = 14.dp) {
            pet?.let {
                HRow(gap = 12.dp) {
                    StatBar("体力", it.stamina, P.mint, Modifier.weight(1f))
                    StatBar("饱食", it.satiety, P.gold, Modifier.weight(1f))
                    StatBar("水分", it.hydration, P.blue, Modifier.weight(1f))
                }
                Gap(12.dp)
            }
            QuickShopRow(openPanel)
        }
        Gap(8.dp)
        ModuleRow()

        SectionTitle("今天")
        WaterCard(ctx)
        Gap(10.dp)
        MealCard(ctx)
        OtherRemindersCard()
        Gap(10.dp)
        SleepCard(ctx)
        if (Period.enabled(cfg)) {
            Gap(10.dp)
            val f = Period.forecast(priv)
            MCard(Modifier.clickable { Nav.tab = "period" }) {
                HRow {
                    Icon(Ic.Calendar, null, Modifier.size(22.dp), tint = P.pink)
                    Text(
                        when {
                            f.current != null -> "经期第 ${java.time.temporal.ChronoUnit.DAYS.between(f.current.start, Time.today()) + 1} 天，注意保暖休息"
                            f.nextStart == null -> "还没有经期记录，点这里开始记录"
                            else -> "距离下次经期大约 ${Period.daysUntil(f.nextStart)} 天"
                        }, fontSize = 15.sp, color = P.ink,
                    )
                }
            }
        }
        Gap(10.dp)
        Reminders.nextTime()?.let {
            Text("下一次提醒：${Time.hm(it)}", fontSize = 13.sp, color = P.sub, modifier = Modifier.padding(start = 4.dp))
        }
        Gap(24.dp)
    }
    val panelHeight = maxHeight * 0.5f
    AnimatedVisibility(inventory != null, Modifier.align(Alignment.BottomCenter),
        enter = slideInVertically { it }, exit = slideOutVertically { it }) {
        InventoryPanel(inventory ?: "food", Modifier.fillMaxWidth().height(panelHeight),
            onCategory = { if (it == "outfit" && inventory != "outfit") { inventory = null; openPanel(it) } else inventory = it }, onClose = { inventory = null },
            onFeedback = { bubble = it })
    }
    }

    if (deskChooser) {
        AlertDialog(
            onDismissRequest = { deskChooser = false },
            title = { Text("书桌电脑") },
            text = {
                Column {
                    listOf("写便签" to "notes", "玩解压游戏" to "games").forEach { (label, page) ->
                        Text(label, Modifier.fillMaxWidth().clickable { deskChooser = false; UnityHost.collapse(); Nav.go(page) }
                            .padding(vertical = 12.dp), fontSize = 16.sp, color = P.ink)
                    }
                }
            },
            confirmButton = { TextButton({ deskChooser = false }) { Text("收起") } },
        )
    }

    if (askLocation) {
        AlertDialog(
            onDismissRequest = { askLocation = false },
            title = { Text("看看你那里的天气") },
            text = {
                Text("萌叮需要知道你的大致位置（精确到约 1 公里）来查当地天气。\n" +
                    "· 位置只用来查天气，发给公开天气服务 Open-Meteo，不保存、不上传到别处\n" +
                    "· 接下来手机会弹出位置权限提示，选「仅在使用该应用时允许」就够了\n" +
                    "· 随时可以在「我的 → 隐私与数据」里关掉")
            },
            confirmButton = {
                TextButton({
                    askLocation = false
                    if (Weather.permitted(ctx)) Store.update { it.copy(settings = it.settings.copy(localWeather = true)) }
                    else locationLauncher.launch(android.Manifest.permission.ACCESS_COARSE_LOCATION)
                }) { Text("同意，获取位置") }
            },
            dismissButton = { TextButton({ askLocation = false }) { Text("暂不") } },
        )
    }

    if (menu && pet != null) {
        AlertDialog(
            onDismissRequest = { menu = false },
            title = { Text("和 ${pet.name} 玩") },
            text = {
                Column {
                    listOf(
                        "喝水打卡（记录自己）" to { toast(Actions.drink(ctx)) },
                        "吃饭打卡（记录自己）" to { toast(Actions.currentMeal()?.let { Actions.eat(ctx, it) } ?: "今天三餐都记过啦") },
                        "哄睡" to { toast(Actions.lull(ctx)) },
                        "摸摸它" to { toast(Actions.petPet(ctx)) },
                        "去玩解压游戏" to { Nav.go("games") },
                    ).forEach { (label, run) ->
                        Text(label, Modifier.fillMaxWidth().clickable { menu = false; run() }.padding(vertical = 12.dp),
                            fontSize = 16.sp, color = P.ink)
                    }
                }
            },
            confirmButton = { TextButton({ menu = false }) { Text("收起") } },
        )
    }
}

@Composable
fun PetStage(
    name: String, species: String, action: String, desc: String, bubble: String?, outfits: List<String>, cuteness: Int,
    onPress: () -> Unit, onTap: () -> Unit, onLong: () -> Unit,
    stageHeight: Dp = 286.dp,
    use3d: Boolean = false,
    expanded: Boolean = false,
    onInventory: (String) -> Unit = {},
    showPet: Boolean = true,
) {
    val cfg by Store.config.collectAsState()
    // 场景每分钟看一次该不该换（按时间 / 下雨下雪 / 12 月）
    var minute by remember { mutableStateOf(java.time.LocalDateTime.now()) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(30_000); minute = java.time.LocalDateTime.now() } }
    val code = if (cfg.settings.localWeather) Weather.code else null
    val key = cfg.settings.homeScene.takeIf { it in Scenes.ALL } ?: Scenes.auto(minute, Weather.snowy(code))
    val ctx = LocalContext.current
    val light = remember(key) { Scenes.load(ctx, key).lightText }
    val sceneTap = remember { SceneTap() }
    var showMap by remember { mutableStateOf(false) }   // 世界地图（点场景名 / 宠物走进光圈）
    // 相框式场景：外层负责稳定比例、边缘和阴影，内层才接收场景触摸。
    // 这样滚动首页时不会把边框误判成宠物操作区域。
    Box(
        Modifier.fillMaxWidth().height(stageHeight).coachTarget("home_stage")
            .clip(RoundedCornerShape(30.dp))
            .background(FrameWood)
            .border(2.dp, Color(0xFFE8B477), RoundedCornerShape(30.dp))
            .padding(7.dp),
    ) {
        Box(
            Modifier.fillMaxSize()
                .clip(RoundedCornerShape(InnerRadius))
                .then(if (use3d) Modifier else Modifier.pointerInput(species, showPet) {
                    detectTapGestures(onPress = { onPress() }, onLongPress = { onLong() }, onTap = { off ->
                        // 点到项圈铃铛附近：叮一声，宠物抬头看你；其余地方照旧是摸摸
                        if (showPet && sceneTap.bell.contains(off.x, off.y)) {
                            com.mengding.app.pet.Ding.ring(ctx)
                            PetFx.play("lift", 1600)
                        } else onTap()
                    })
                }),
        ) {
        // 3D 小屋自己处理点击（摸宠物、点地板走过去）；2D 场景还是原来的点按 / 长按
        // 场景直接铺满相框内区，不再垫深色底和内边距（0.3.11 那圈深色就是"黑条"）；展开全屋时相框原地铺满首页
        if (use3d) UnityStage(Modifier.fillMaxSize())
        // HD-2D 小镇：气泡用和 2D 场景同一套画法画在 Unity 画面上面，跟着 Unity 报上来的头顶位置走
        if (use3d) Hd2dBubbles(bubble, species, cfg.settings.bubbleStyle, Modifier.matchParentSize())
        // 2D 场景没有宠物出门时，画家里那只在睡觉（只展示）
        else LiveScene(key, species, action, outfits, rain = Weather.rainy(code), modifier = Modifier.fillMaxSize(), bubble = bubble,
            bubbleStyle = cfg.settings.bubbleStyle, tap = sceneTap)
        FrameMask(Modifier.matchParentSize())
        // HD-2D 小镇：小喇叭，开关首页背景音乐（4.0.24 从左下角挪到右上角：收起时在「萌度」下面，展开时在右上角原来「互动」的位置）
        // 4.0.27：收起时再往下挪一点，不压住「萌度」
        if (use3d) {
            val musicOn = cfg.settings.homeMusic
            Box(Modifier.align(Alignment.TopEnd).padding(top = if (expanded) 12.dp else 58.dp, end = if (expanded) 12.dp else 10.dp).size(34.dp)
                .clip(androidx.compose.foundation.shape.CircleShape).background(Color(0xCCFFFFFF))
                .clickable { Store.update { it.copy(settings = it.settings.copy(homeMusic = !musicOn)) } },
                contentAlignment = Alignment.Center) {
                Icon(if (musicOn) Ic.Sound else Ic.Mute, if (musicOn) "关掉背景音乐" else "打开背景音乐", Modifier.size(20.dp),
                    tint = if (musicOn) P.mintDeep else P.sub)
            }
            // 4.0.22：左下角的「地图」按钮去掉，改成点场景名（收起时底部铭牌、展开时顶上「某某的家」）打开世界地图，见下面 SceneName
            // 宠物走进小镇边上的光圈（去其他大场景的入口）：也打开世界地图，其他地方在地图上是「敬请期待」
            val mapReq = UnityHost.worldMapRequests
            var seenReq by remember { mutableStateOf(mapReq) }
            LaunchedEffect(mapReq) { if (mapReq != seenReq) { seenReq = mapReq; showMap = true } }
            if (showMap) WorldMapDialog(current = UnityHost.scene, onDismiss = { showMap = false }, onGo = { UnityHost.gotoScene(it) })
            // 4.0.24 小地图（我的 → 界面主题 → 特殊场景 → 显示小地图）：左上角，收起时在名字牌下面，展开时在「收起」下面
            // 4.0.25：相框里（没展开）不显示小地图和遥控杆，展开后才有；小地图贴着左上角（只让开挖孔）
            LaunchedEffect(cfg.settings.minimap, expanded) { UnityHost.setMiniMap(cfg.settings.minimap && expanded) }
            if (cfg.settings.minimap && expanded) SceneMiniMap(Modifier.align(Alignment.TopStart)
                .windowInsetsPadding(WindowInsets.displayCutout).padding(start = 4.dp, top = 4.dp),
                maxW = 132.dp, maxH = 92.dp)
            // 遥控杆（我的 → 界面主题 → 特殊场景 → 开启遥控杆）：左下角小喇叭上面；没带宠物出门时灰掉，按下提示
            if (cfg.settings.joystick && expanded) {
                val toast = toaster()
                Joystick(Modifier.align(Alignment.BottomStart).padding(start = 10.dp, bottom = 14.dp),
                    size = 120.dp, enabled = showPet,
                    onDisabledPress = { toast("先去宠物部屋带一只宠物出门，才能用遥控杆") }) { x, y -> UnityHost.stick(x, y) }
            }
        }
        // 4.0.27：展开后顶上写现在在哪（以前不管在哪都写「某某的家」），提示也按场景来
        if (expanded) ExpandedChrome(
            title = when { !use3d -> "${name}的家"; UnityHost.inPetRoom && showPet -> "${name}的宠物屋"; else -> UnityHost.sceneTitle() },
            tip = when {
                !showPet -> "单指拖动看四周 · 双指放大"
                UnityHost.inPetRoom -> "点地面走过去 · 走到门口的光圈回小镇 · 双指放大"
                else -> "点地面走过去 · 走进光圈去别的地方 · 双指放大"
            },
            onInventory = onInventory, onMap = if (use3d) ({ showMap = true }) else null)
        else {
        // 名字和状态放在半透明小底上，什么背景都看得清
        Column(Modifier.align(Alignment.TopStart).padding(10.dp).clip(RoundedCornerShape(14.dp))
            .background(if (light) Color(0x66141432) else Color(0x99FFFFFF)).padding(horizontal = 10.dp, vertical = 5.dp)) {
            Text(name, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = if (light) Color.White else P.ink)
            Text(desc, fontSize = 12.sp, color = if (light) Color(0xFFDDE2F6) else P.sub)
        }
        Text("萌度 $cuteness", Modifier.align(Alignment.TopEnd).padding(12.dp)
            .clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = .82f)).padding(horizontal = 10.dp, vertical = 5.dp),
            fontSize = 12.sp, fontWeight = FontWeight.Bold, color = P.pink)
        // 2D 场景的说话气泡由 LiveScene 跟着宠物头顶画（SceneBubble），这里不再固定摆放
        if (use3d && showPet) Text("更多 ›", Modifier.align(Alignment.BottomEnd).padding(8.dp).coachTarget("home_more").clip(RoundedCornerShape(10.dp))
            .background(Color(0xCCFFFFFF)).clickable { UnityHost.expand("more") }.padding(horizontal = 10.dp, vertical = 4.dp),
            fontSize = 12.sp, color = P.sub)
        else if (!use3d) Text("轻点摸摸 · 长按更多", Modifier.align(Alignment.BottomEnd).padding(8.dp).clip(RoundedCornerShape(10.dp))
            .background(if (light) Color(0x55141432) else Color(0x88FFFFFF)).padding(horizontal = 8.dp, vertical = 2.dp),
            fontSize = 11.sp, color = if (light) Color(0xFFDDE2F6) else P.sub)
        }
        }
        // 相框铭牌把场景和首页其它卡片分开，也让当前场景始终可识别（全屋横屏时顶上已经有场景名，不再挂）。
        // HD-2D：铭牌就是地图入口（带小地图图标），点它打开世界地图
        if (!expanded) Row(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp)
                .clip(RoundedCornerShape(8.dp)).background(Color(0xDDFFF3D8))
                .then(if (use3d) Modifier.clickable { showMap = true } else Modifier)
                .padding(horizontal = 12.dp, vertical = if (use3d) 4.dp else 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (use3d) { Icon(Ic.Map, "打开地图", Modifier.size(13.dp), tint = Color(0xFF704636)); Spacer(Modifier.width(4.dp)) }
            Text(if (use3d) UnityHost.sceneTitle() else Scenes.ALL[key] ?: key,
                fontSize = if (use3d) 11.sp else 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF704636))
            if (use3d) Text(" ›", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF704636))
        }
    }
}

@Composable
private fun WaterCard(ctx: android.content.Context) {
    val toast = toaster()
    val cfg by Store.config.collectAsState()
    Store.private.collectAsState().value
    val total = Actions.todayWater()
    val goal = cfg.settings.waterGoalMl
    var drinking by remember { mutableStateOf(false) }
    if (drinking) DrinkDialog { drinking = false }
    MCard {
        HRow {
            Icon(Ic.Drop, null, Modifier.size(24.dp), tint = P.blue)
            Column(Modifier.weight(1f)) {
                Text("喝水", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = P.ink)
                Text("$total / ${goal}ml" + if (total >= Actions.waterCap(cfg)) "（今天已到上限）" else "", fontSize = 13.sp, color = P.sub)
            }
            PrimaryButton("喝水", icon = Ic.Plus, enabled = total < Actions.waterCap(cfg)) { drinking = true }
        }
        Gap(10.dp)
        MdMeter(total * 100f / goal.coerceAtLeast(1), P.blue, warnBelow = 0f)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MealCard(ctx: android.content.Context) {
    val toast = toaster()
    val cfg by Store.config.collectAsState()
    val priv by Store.private.collectAsState()
    var noteFor by remember { mutableStateOf<String?>(null) }
    var editTimes by remember { mutableStateOf(false) }
    if (editTimes) AlertDialog(
        onDismissRequest = { editTimes = false; Refresh.all(ctx) },
        title = { Text("吃饭提醒时间") },
        // 和提醒设置页同一个编辑器：改完马上重排闹钟
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { MealTimesEditor() } },
        confirmButton = { TextButton({ editTimes = false; Refresh.all(ctx) }) { Text("好了") } },
    )
    MCard {
        HRow {
            Icon(Ic.Bowl, null, Modifier.size(24.dp), tint = P.gold)
            Text("吃饭", Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = P.ink)
            Text("改提醒时间", Modifier.mdTag()
                .clickable { editTimes = true }.padding(horizontal = 10.dp, vertical = 4.dp), fontSize = 12.sp, color = P.mintDeep)
        }
        Gap(4.dp)
        Text("点一下记录这一餐，可以写一句吃了什么", fontSize = 12.sp, color = P.sub)
        Gap(10.dp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            cfg.profile.meals.forEach { m ->
                val log = priv.meals.firstOrNull { it.day == Time.todayStr() && it.label == m.label }
                Pill(if (log != null) "${m.label} 已吃" else "${m.label} ${m.time}", log != null) {
                    if (log == null) noteFor = m.label else toast(log.note.ifBlank { "${m.label} 在 ${Time.hm(log.t)} 记过了" })
                }
            }
        }
    }
    noteFor?.let { label ->
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { noteFor = null },
            title = { Text("记录$label") },
            text = { OutlinedTextField(note, { note = it.take(40) }, label = { Text("吃了什么（可不填）") }, singleLine = true) },
            confirmButton = { TextButton({ toast(Actions.eat(ctx, label, note.trim())); noteFor = null }) { Text("记下") } },
            dismissButton = { TextButton({ noteFor = null }) { Text("取消") } },
        )
    }
}

@Composable
private fun SleepCard(ctx: android.content.Context) {
    val toast = toaster()
    val cfg by Store.config.collectAsState()
    val priv by Store.private.collectAsState()
    val night = Actions.tonight()
    val tonight = priv.sleeps.firstOrNull { it.day == night }
    val lastNight = priv.sleeps.firstOrNull { it.day == Time.today().minusDays(1).toString() }
    val hour = Time.dateTimeOf(Time.now()).hour
    MCard {
        HRow {
            Icon(Ic.Moon, null, Modifier.size(24.dp), tint = P.purple)
            Column(Modifier.weight(1f)) {
                Text("睡觉", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = P.ink)
                Text(
                    when {
                        tonight?.bedAt != null -> "今晚 ${Time.hm(tonight.bedAt)} 睡下，晚安"
                        hour in 5..14 && lastNight?.wakeAt == null -> "早上好，昨晚睡得怎么样？"
                        else -> "计划 ${cfg.profile.sleep} 睡觉，按时睡有奖励"
                    }, fontSize = 13.sp, color = P.sub,
                )
            }
        }
        if (hour in 5..14 && lastNight?.wakeAt == null) {
            Gap(10.dp)
            HRow {
                Pill("睡得好", false) { toast(Actions.wakeUp(ctx, 3)) }
                Pill("一般", false) { toast(Actions.wakeUp(ctx, 2)) }
                Pill("没睡好", false) { toast(Actions.wakeUp(ctx, 1)) }
            }
        } else if (tonight?.bedAt == null) {
            Gap(10.dp)
            GhostButton("我去睡了", icon = Ic.Moon) { toast(Actions.goSleep(ctx)) }
        }
    }
}

/** 功能模块按钮：便签、解压、部屋、提醒设置。图标跟着界面主题换 */
@Composable
private fun ModuleRow() {
    val ui = LocalUiTheme.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        ModuleButton("便签", ui.notes, Ic.Note) { Nav.go("notes") }
        ModuleButton("解压游戏", ui.games, Ic.Game) { Nav.go("games") }
        // 「宠物部屋」始终进原来的部屋页；全屋场景从相框的「更多 ›」进
        ModuleButton("宠物部屋", ui.pet, Ic.Room) { Nav.go("room") }
        ModuleButton("提醒设置", ui.remind ?: ui.today, Ic.Bell) { Nav.go("reminders") }
    }
}

@Composable
private fun QuickShopRow(onOpen: (String) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val ctx = LocalContext.current
        listOf("喂食" to "food", "饮水" to "drink", "换装" to "outfit").forEach { (label, cat) ->
            // 专属像素按钮：底图左边是小图标，文字放在右半边
            val img = remember(cat) {
                ctx.assets.open("shop/home_$cat.png").use { s ->
                    android.graphics.BitmapFactory.decodeStream(s, null, android.graphics.BitmapFactory.Options().apply { inScaled = false })!!
                }.asImageBitmap()
            }
            // 和其他按钮一样：按下缩小回弹，长按灰色涟漪——这里用像素方块拼的涟漪，贴合像素按钮
            Box(Modifier.weight(1f).height(36.dp).mdPressable(androidx.compose.ui.graphics.RectangleShape, pixelBlockDp = 3f) { onOpen(cat) }) {
                Image(img, label, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds,
                    filterQuality = androidx.compose.ui.graphics.FilterQuality.None)
                Text(label, Modifier.align(Alignment.CenterEnd).padding(end = 14.dp, bottom = 2.dp),
                    fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = P.ink)
            }
        }
    }
}

@Composable
private fun ModuleButton(label: String, art: Int?, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Column(
        Modifier.width(78.dp).clip(RoundedCornerShape(18.dp)).mdPressable(RoundedCornerShape(18.dp), onClick = onClick).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (art != null) androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(art), label, Modifier.size(54.dp))
        else MdRowIcon(icon, size = 54.dp)
        Gap(4.dp)
        Text(label, fontSize = 12.sp, color = P.ink)
    }
}

/** 首页 3D 小屋：把 Unity 的画面挂进相框（或展开后的全屏层）；离开首页时摘下并暂停，省电。 */
@Composable
fun UnityStage(modifier: Modifier) {
    DisposableEffect(Unit) {
        UnityHost.setVisible(true)
        onDispose { UnityHost.setVisible(false) }
    }
    // Unity 画面是独立的 SurfaceView：刚挂上时第一帧还没画出来会是黑的，先用房间底色盖住，画出来后再揭开
    var cover by remember { mutableStateOf(true) }
    LaunchedEffect(UnityHost.ready) { if (UnityHost.ready) { delay(350); cover = false } }
    Box(modifier) {
        // 包一层自己的容器：视口在相框和全屏之间搬家时，旧容器释放只会摘自己身上的画面
        AndroidView(
            factory = { c -> PinchFrame(c).also { it.addView(UnityHost.view(c), android.widget.FrameLayout.LayoutParams(-1, -1)) } },
            modifier = Modifier.fillMaxSize(),
            onRelease = { UnityHost.detach(it) },
        )
        if (cover) Box(Modifier.fillMaxSize().background(Color(0xFFBFDDF2)))
        // 4.0.25：换大场景时的等待动画、传送扣萌点提示
        TravelOverlay(Modifier.fillMaxSize())
        TravelNotice(Modifier.fillMaxSize())
    }
}

/**
 * 装 Unity 画面的容器：第二根手指按下（双指缩放）时让外层的首页滚动别抢手势，两根手指的移动完整交给场景；
 * 4.0.24 单指拖动视角：手指横着划（横向位移先超过触摸阈值、且比竖向大）就整段交给场景拖镜头；竖着划照旧滚动首页
 * （全屏展开时外面没有滚动，单指怎么划都是拖镜头）。判断规则见 DragIntent，单测覆盖。
 */
private class PinchFrame(c: android.content.Context) : android.widget.FrameLayout(c) {
    private val slop = android.view.ViewConfiguration.get(c).scaledTouchSlop.toFloat()
    private var downX = 0f; private var downY = 0f; private var decided = false
    override fun dispatchTouchEvent(e: android.view.MotionEvent): Boolean {
        when (e.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> { downX = e.x; downY = e.y; decided = false }
            android.view.MotionEvent.ACTION_POINTER_DOWN -> { decided = true; parent?.requestDisallowInterceptTouchEvent(true) }
            android.view.MotionEvent.ACTION_MOVE -> if (!decided) when (DragIntent.of(e.x - downX, e.y - downY, slop)) {
                DragIntent.Camera -> { decided = true; parent?.requestDisallowInterceptTouchEvent(true) }
                DragIntent.Scroll -> decided = true
                DragIntent.Undecided -> {}
            }
            android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> { decided = false; parent?.requestDisallowInterceptTouchEvent(false) }
        }
        return super.dispatchTouchEvent(e)
    }
}

/** 单指在相框场景里划动：拖镜头还是滚首页（纯计算，单测覆盖） */
enum class DragIntent { Undecided, Camera, Scroll;
    companion object {
        fun of(dx: Float, dy: Float, slop: Float): DragIntent {
            val ax = kotlin.math.abs(dx); val ay = kotlin.math.abs(dy)
            if (ax < slop && ay < slop) return Undecided
            return if (ax > ay) Camera else Scroll
        }
    }
}

private val InnerRadius = 18.dp
private val FrameWood = Color(0xFF9B613F)
private val FrameLip = Color(0xFFD89469)

/**
 * 相框内沿：画在场景上面。Unity 的 SurfaceView 不吃 Compose 的圆角裁剪，四个角会是直角戳出圆角框；
 * 这里把圆角外面用木框色涂实、再描一圈内沿，场景边缘就完整收进框里，不留缝也不出界。
 */
@Composable
private fun FrameMask(modifier: Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        val r = InnerRadius.toPx()
        val lip = 3.dp.toPx()
        val corners = androidx.compose.ui.graphics.Path().apply {
            fillType = androidx.compose.ui.graphics.PathFillType.EvenOdd
            addRect(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height))
            addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, size.width, size.height,
                androidx.compose.ui.geometry.CornerRadius(r)))
        }
        drawPath(corners, FrameWood)
        drawRoundRect(FrameLip, topLeft = androidx.compose.ui.geometry.Offset(lip / 2, lip / 2),
            size = androidx.compose.ui.geometry.Size(size.width - lip, size.height - lip),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(r - lip / 2),
            style = androidx.compose.ui.graphics.drawscope.Stroke(lip))
    }
}

/** 全场景：卧室 + 客厅 + 庭院 / 露台的控件层。竖屏下一次看到一两个房间，左右拖动看全屋，双指缩放。 */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.ExpandedChrome(title: String, tip: String, onInventory: (String) -> Unit,
                                                                       onMap: (() -> Unit)? = null) {
    var hint by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { delay(4000); hint = false }
    Row(Modifier.fillMaxWidth().align(Alignment.TopCenter).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        // 4.0.25：「收起」挪到右下角并缩小，左上角留给小地图；这里留同宽的空位让场景名居中
        Spacer(Modifier.width(if (onMap != null) 34.dp else 0.dp))
        Spacer(Modifier.weight(1f))
        // 顶上的场景名：HD-2D 下点它打开世界地图（左边小地图图标 + 右边 › 提示能点）
        Row(Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xCCFFFFFF))
            .then(if (onMap != null) Modifier.clickable { onMap() } else Modifier)
            .padding(horizontal = 12.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onMap != null) { Icon(Ic.Map, "打开地图", Modifier.size(16.dp), tint = P.mintDeep); Spacer(Modifier.width(5.dp)) }
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = P.ink)
            if (onMap != null) Text(" ›", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = P.sub)
        }
        Spacer(Modifier.weight(1f))
        // 4.0.24：去掉右上角「互动」；这里留出小喇叭的位置，场景名保持居中
        Spacer(Modifier.width(if (onMap != null) 34.dp else 0.dp))
    }
    Text("收起", Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 14.dp).clip(RoundedCornerShape(10.dp))
        .background(Color(0xCCFFFFFF)).clickable { UnityHost.collapse() }.padding(horizontal = 9.dp, vertical = 4.dp),
        fontSize = 11.sp, color = P.ink)
    if (hint) Text(tip, Modifier.align(Alignment.TopCenter).padding(top = 60.dp)
        .clip(RoundedCornerShape(10.dp)).background(Color(0x99141432)).padding(horizontal = 10.dp, vertical = 4.dp),
        fontSize = 12.sp, color = Color.White)
}

@Composable
private fun RoomChip(label: String, onClick: () -> Unit) {
    Text(label, Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xE6FFFFFF)).clickable(onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 6.dp), fontSize = 13.sp, color = P.ink)
}

/**
 * HD-2D 小镇的说话气泡：宠物（App 这边的 bubble，可带像素表情）和正在说话的居民各一个。
 * 尺寸、换行、内边距、最大宽度都和 2D 场景一样（SceneBubble），位置用 Unity 每秒最多 20 次报上来的头顶坐标。
 */
@Composable
private fun Hd2dBubbles(bubble: String?, species: String, bubbleStyle: String, modifier: Modifier) {
    val ctx = LocalContext.current
    val petTalk = remember { SceneBubble() }
    val resTalk = remember { SceneBubble() }
    val emoteSheet = remember(species) { com.mengding.app.pet.Emotes.sheet(ctx, species) }
    val parts = remember(bubble) { com.mengding.app.logic.BubbleText.parse(bubble) }
    val res = UnityHost.resSay
    // 居民的话显示 3.5 秒
    var resText by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(res) { res?.let { resText = it.first; delay(3500); resText = null } }
    var t by remember { mutableStateOf(0.0) }
    val active = bubble != null || resText != null
    // 时钟只往前走（气泡用它算弹出动画和表情帧，倒回去会让新气泡一直「还没弹出来」）
    val t0 = remember { System.nanoTime() }
    LaunchedEffect(active) {
        while (active) androidx.compose.runtime.withFrameNanos { t = (it - t0) / 1e9 }
    }
    val skin = BubbleSkins.of(ctx, bubbleStyle)
    val density = androidx.compose.ui.platform.LocalDensity.current
    val d = density.density; val sp = density.fontScale * d
    val bounds = remember { android.graphics.RectF() }
    androidx.compose.foundation.Canvas(modifier) {
        @Suppress("UNUSED_EXPRESSION") t
        val nc = drawContext.canvas.nativeCanvas
        // 左上名字牌、右上萌度牌那一条不放气泡；底下留出喇叭和「更多」
        bounds.set(6 * d, 50 * d, size.width - 6 * d, size.height - 26 * d)
        val ph = UnityHost.petHead
        if (bubble != null && ph != null) {
            val petH = ph.h * size.height
            val emo = parts.first?.takeIf { emoteSheet != null }
            // 气泡大小跟宠物在屏幕上的身高走（拉远变小、拉近稍大，显示期间缩放也实时跟着变）：d、sp 一起乘倍数，字号、内边距、表情、尾巴同比
            val k = BubbleScale.of(petH, d)
            petTalk.draw(nc, parts.second, t, ph.x * size.width, ph.y * size.height, maxOf(petH * .85f, 64 * d * k), petH, ph.right, bounds, d * k, sp * k, skin,
                emote = if (emo != null) emoteSheet else null, emoteCol = emo?.col ?: 0)
        } else petTalk.draw(nc, null, t, 0f, 0f, 0f, 0f, false, bounds, d, d)
        val rh = UnityHost.resHead
        val rt = resText
        if (rt != null && rh != null) {
            val h = rh.h * size.height
            val k = BubbleScale.of(h, d)
            resTalk.draw(nc, rt, t, rh.x * size.width, rh.y * size.height, maxOf(h * .85f, 64 * d * k), h, rh.right, bounds, d * k, sp * k, skin)
        } else resTalk.draw(nc, null, t, 0f, 0f, 0f, 0f, false, bounds, d, d)
    }
}
