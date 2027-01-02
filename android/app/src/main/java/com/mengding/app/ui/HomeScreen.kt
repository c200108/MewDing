package com.mengding.app.ui

import com.mengding.app.logic.tr

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mengding.app.R
import com.mengding.app.data.Store
import com.mengding.app.logic.Actions
import com.mengding.app.logic.Economy
import com.mengding.app.logic.Period
import com.mengding.app.logic.PetSim
import com.mengding.app.logic.Places
import com.mengding.app.logic.Meals
import com.mengding.app.logic.Records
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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first
import androidx.activity.compose.BackHandler
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen() {
    val ctx = LocalContext.current
    val toast = toaster()
    val cfg by Store.config.collectAsState()
    val priv by Store.private.collectAsState()
    val fx by PetFx.transient.collectAsState()
    var now by remember { mutableLongStateOf(Time.now()) }
    val signal by PetFx.signal.collectAsState()
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(fx, signal, owner) {
        // 平时整分钟才走一次；临时动作、叫醒、走路到点时提前看一眼。锁屏再回来马上对一次表
        owner.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            while (true) { now = Time.now(); delay(PetFx.nextLook(now) + 20) }
        }
    }
    TodayTasksWatch()
    val pet = PetSim.outing(cfg)
    val action = remember(cfg, priv, fx, signal, now) { PetFx.actionFor(pet, cfg) }
    var menu by remember { mutableStateOf(false) }
    var mealAsk by remember { mutableStateOf<String?>(null) }   // 长按菜单里的「吃饭打卡」：正在记哪一餐
    var bubble by remember { mutableStateOf<String?>(null) }
    var mealTalk by remember { mutableStateOf<Pair<String, String>?>(null) }   // 吃完那句话 to 食物，气泡里带上它的图
    var inventory by remember { mutableStateOf<String?>(null) }
    val homeScroll = rememberScrollState()
    BackToTop(homeScroll)
    LaunchedEffect(inventory) { homeScroll.animateScrollTo(0) }
    // 本地天气：用户没同意之前不读位置，只显示一个"看本地天气"的入口
    var weather by remember { mutableStateOf<String?>(null) }
    var askLocation by remember { mutableStateOf(false) }
    val locationLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) Store.update { it.copy(settings = it.settings.copy(localWeather = true)) }
        else toast(tr("没有位置权限，就不显示本地天气了"))
    }
    val weatherOn = cfg.settings.localWeather && Weather.permitted(ctx)
    LaunchedEffect(weatherOn) {
        weather = if (weatherOn) { weather ?: tr("定位中…") ; Weather.local(ctx) } else null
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
    // 节日当天第一次打开首页：宠物说一句祝福。睡着时不说，等它醒了再说
    val fest = festiveToday(cfg, Time.dateOf(now))
    LaunchedEffect(fest?.key, pet?.id, pet?.sleeping) {
        if (fest == null || pet == null || pet.sleeping || Store.cfg.festiveSaid == Time.todayStr()) return@LaunchedEffect
        if (UnityHost.supported && com.mengding.app.logic.ScenePack.on(cfg) && !UnityHost.sceneBroken) snapshotFlow { UnityHost.ready }.first { it }
        delay(2500)
        bubble = fest.title
        Store.update { it.copy(festiveSaid = Time.todayStr()) }
    }
    LaunchedEffect(said) { said?.let { (text, at) -> if (Time.now() - at < 5000) bubble = text } }
    // 记录、萌点、宠物、衣服变了就看看有没有新徽章（停一下再结算，连点时不重复弹）
    val notesNow by Store.notes.collectAsState()
    LaunchedEffect(cfg.economy, cfg.pets.size, priv.water.size, priv.meals.size, priv.sleeps, notesNow.notes.size) {
        delay(800)
        BadgeFx.queue += Actions.settleBadges(ctx)
        com.mengding.app.logic.CareActions.settleAlbum()
    }
    val missed by Reminders.missedNotice.collectAsState()
    // 新手轻提示：3D / HD-2D 首页多两条（缩放拖动、展开横屏）
    val packState by com.mengding.app.logic.ScenePack.state.collectAsState()   // 资源包装好 / 删掉时首页跟着换
    val on3d = UnityHost.supported && cfg.settings.home3d && packState == com.mengding.app.logic.ScenePack.State.Ready
    val use3dTips = on3d
    CoachFor("home", buildList {
        add(Coach.Tip("home_stage", tr("点一下宠物摸摸它；按住不放会弹出更多玩法")))
        if (use3dTips) {
            add(Coach.Tip("home_stage", tr("两根手指捏合可以缩放，拖动看看整个小镇")))
            add(Coach.Tip("home_more", tr("点「更多 ›」展开横屏，逛逛全屋")))
        } else add(Coach.Tip("home_stage", tr("宠物脖子上的小铃铛点一下会「叮」，它会抬头看你")))
    })

    // 首页 3D 小屋：Kotlin 管数据，Unity 管场景（JSON 协议见 unity/UnityHost.kt）。
    // 首页 UI ↔ 房间家具：体力 ↔ 床，喂食 / 饮水 / 喝水打卡 ↔ 食盆水碗，换装 ↔ 衣柜，时间天气 ↔ 窗外和院子的天空，便签 / 解压游戏 ↔ 书桌电脑。
    // 场景数据都在 Unity 自己的资源里；万一读不出来（Unity 报 scene_failed），退回 2D 动态场景
    val use3d = on3d && !UnityHost.sceneBroken
    // 立体场景第一次加载的这段：状态条先不流动、新手提示先不出，显卡留给它。坏了、没下载、没选立体场景都不算
    val loading = use3d && !com.mengding.app.unity.SceneStart.shown
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { com.mengding.app.unity.DioramaPack.cleanOld(ctx.applicationContext) } }
    var deskChooser by remember { mutableStateOf(false) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    // 点床、点「哄睡」：在场景里走到床边，跳上去睡。还不想睡就只提示一句
    fun lullPet() = toast(if (use3d) Actions.lullInScene(ctx) else Actions.lull(ctx))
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
    // 正在放睡前声音时，首页音乐先让开
    val soothing by com.mengding.app.pet.SootheService.playing.collectAsState()
    if (hd2dHome) HomeMusic(cfg.settings.homeMusic && soothing == null)
    if (use3d) {
        val ctxB = androidx.compose.ui.platform.LocalContext.current
        LaunchedEffect(cfg.settings.bubbleStyle, UnityHost.ready) { UnityHost.bubbleSkin(ctxB, cfg.settings.bubbleStyle) }
    }
    // 没有宠物出门（都在宠物部屋里）：场景照常显示，只是不能操作 —— 告诉小镇「都在家」，它就把宠物放进部屋、只展示
    val homePet = cfg.pets.firstOrNull()
    if (use3d && pet == null && homePet != null) {
        val owned = remember(cfg.pets) { cfg.pets.associate { it.species to Outfits.clothes(ctx, it.worn) } }
        LaunchedEffect(homePet.species, homePet.worn, owned, UnityHost.ready) { UnityHost.setPet(homePet.species, "idle", Outfits.clothes(ctx, homePet.worn), owned, outing = false) }
    }
    if (use3d && pet != null) {
        val mood = remember(cfg, priv, signal, now) { PetFx.actionFor(pet, cfg, isOuting = false) }
        // 一并告诉小镇：已拥有哪些宠物、各自穿着什么、这只是不是带出门的（只有带出门的能在场景里操作，其余已拥有的在宠物部屋里待着）
        val owned = remember(cfg.pets) { cfg.pets.associate { it.species to Outfits.clothes(ctx, it.worn) } }
        val outing = cfg.outingId == pet.id
        LaunchedEffect(pet.species, mood, pet.worn, owned, outing, UnityHost.ready) { UnityHost.setPet(pet.species, mood, Outfits.clothes(ctx, pet.worn), owned, outing, hold = if (outing) Outfits.held(ctx, pet.worn) else "") }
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
            UnityHost.env(t.hour, t.minute, Time.isNight(t.hour), code?.let { Weather.name(it) } ?: tr("晴"),
                Weather.tempC, Weather.rainy(code), Weather.snowy(code))
        }
        // 场景里刚喂的是哪一样；吃完那句话和它的图标；刚被叫醒的时刻
        var meal by remember { mutableStateOf<String?>(null) }
        var wokenAt by remember { mutableStateOf(0L) }
        LaunchedEffect(fx) {
            val f = fx ?: return@LaunchedEffect
            val id = "fx-${f.start}" // 同一个临时动作只演一次，页面重建也不会重播
            when (f.action) {
                "eat" -> { meal = f.foodKey; UnityHost.command("feed", id) }
                "drink" -> { meal = f.foodKey; UnityHost.command("drink", id) }
                "spin", "roll", "bow", "easter" -> UnityHost.command("spin", id)
            }
        }
        // 换了衣服不用再单独发指令：setPet 带着 outfits 过去，场景里的宠物当场换上
        // 3D 小屋的气泡由 Unity 画；HD-2D 小镇的气泡由 App 自己画在场景上面（Hd2dBubbles），不用发过去
        LaunchedEffect(bubble) { if (!hd2dHome) bubble?.let { com.mengding.app.logic.BubbleText.plain(it).takeIf { s -> s.isNotBlank() }?.let { s -> UnityHost.say(s) } } }
        LaunchedEffect(pet.species) {
            UnityHost.events.collect { evt ->
                when (evt.optString("evt")) {
                    // 在房间里被摸醒 / 点地面叫醒：App 这边也把「沉睡」状态解除，首页文字跟着变
                    "woken" -> { wokenAt = System.currentTimeMillis(); Actions.wakeByTouch(ctx) }
                    // 在场景里按住它不放：和 2D 场景一样弹出「和它玩」菜单
                    "pet_hold" -> { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); menu = true }
                    // 小镇里宠物自己说的话（被叫醒、衣柜开了……）：HD-2D 由 App 画气泡
                    "say" -> if (hd2dHome && evt.optString("source") == "pet") evt.optString("text").takeIf { it.isNotBlank() }?.let { said ->
                        // 吃完、喝完说的是刚才那一样，气泡里带上它的图
                        val f = meal?.takeIf { said.startsWith(tr("好吃")) || said.startsWith(tr("咕嘟")) }?.let { com.mengding.app.pet.Foods.of(ctx, it) }
                        bubble = if (f == null) said else if (f.drink) tr("{0}真好喝！", f.name) else tr("{0}真好吃！", f.name)
                        mealTalk = f?.let { bubble.orEmpty() to it.key }
                        if (f != null) meal = null
                    }
                    "wardrobe_opened" -> if (wardrobeWaiting) { wardrobeWaiting = false; inventory = "outfit" }
                    "petted" -> {
                        Actions.petPet(ctx)
                        PetVoice.play(ctx, pet.species)
                        // 刚被摸醒时它正说着「被叫醒啦」，别马上换掉那句话
                        if (hd2dHome) { if (System.currentTimeMillis() - wokenAt > 2500) bubble = Speech.bubble(pet, com.mengding.app.pet.Emotes.has(ctx, pet.species)) }
                        else UnityHost.say(Speech.phrase())
                    }
                    // 点房间里的家具 = 点首页对应的按钮
                    "prop_tap" -> when (evt.optString("prop")) {
                        "food_bowl" -> openPanel("food")
                        "water_bowl" -> openPanel("drink")
                        "wardrobe" -> openPanel("outfit")
                        "desk" -> deskChooser = true
                        "bed" -> lullPet()
                        "window", "sky" -> if (weather == null) askLocation = true else toast(tr("现在 {0} · {1}", Time.hm(Time.now()), weather))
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
        // 顶部：手机存储满了，记录还没存上：一直留着，点一下再存
        val unsaved by Store.saveFailed.collectAsState()
        if (unsaved && inventory == null && !expanded) {
            Row(Modifier.fillMaxWidth().padding(top = 10.dp, end = 2.dp).mdBlock(P.pink)
                .clickable { MdToasts.show(if (Store.retrySave()) tr("都存上了") else tr("还是存不进去，先清理一下手机存储")) }
                .padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Ic.Box, null, Modifier.size(18.dp), tint = P.pink)
                Spacer(Modifier.width(8.dp))
                Text(tr("手机存储满了，最近的记录还没存上。请清出空间再回到萌叮，会自动补存；关掉萌叮就补不回来了"), Modifier.weight(1f), fontSize = 14.sp, color = P.ink)
            }
        }
        // 顶部：有提醒该响没响（手机把闹钟清了）→ 提示去体检；打开 App 时已经顺手重排了
        missed?.takeIf { !unsaved && inventory == null && !expanded }?.let { m ->
            LaunchedEffect(m) { Reminders.missedShown() }
            val good = remember(m) { Reminders.allGood(ctx) }
            Row(Modifier.fillMaxWidth().padding(top = 10.dp, end = 2.dp).mdBlock(P.pink)
                .clickable { Reminders.missedNotice.value = null; Nav.go("health") }.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Ic.Bell, null, Modifier.size(18.dp), tint = P.pink)
                Spacer(Modifier.width(8.dp))
                val what = Time.hm(m.at) + " " + kindName(m.kind, m.extra)
                Text(if (good) tr("「{0}」的提醒晚了，已经重新排好", what) else tr("「{0}」的提醒没响，去体检一下", what), Modifier.weight(1f), fontSize = 14.sp, color = P.ink)
                Icon(Ic.Close, tr("关掉"), Modifier.size(18.dp).clickable { Reminders.missedDismiss() }, tint = P.sub)
            }
        }
        // 很久没备份了：数据只在这台手机上，提示一下（有漏响提示时先不显示）
        if (missed == null && !unsaved && inventory == null && !expanded && com.mengding.app.logic.Backup.shouldAsk(cfg, now)) {
            fun later() = Store.update { it.copy(backupAskAt = Time.now()) }
            Row(Modifier.fillMaxWidth().padding(top = 10.dp, end = 2.dp).mdBlock(P.mint)
                .clickable { later(); Nav.go("privacy") }.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Ic.Box, null, Modifier.size(18.dp), tint = P.mintDeep)
                Spacer(Modifier.width(8.dp))
                Text(tr("数据只存在这台手机上，去导出一份备份吧"), Modifier.weight(1f), fontSize = 14.sp, color = P.ink)
                Icon(Ic.Close, tr("关掉"), Modifier.size(18.dp).clickable { later() }, tint = P.sub)
            }
        }
        // 顶部：时间、天气与问候
        if (inventory == null && !expanded) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                val h = Time.dateTimeOf(now).hour
                val hello = when (h) { in 5..10 -> tr("早上好"); in 11..13 -> tr("中午好"); in 14..17 -> tr("下午好"); else -> tr("晚上好") }
                // 窄屏加大字号放不下时，天气整句换到下一行，不一个字一行地竖着排
                FlowRow {
                    Text(Time.hm(now), Modifier.padding(end = 12.dp), fontSize = 25.sp, fontWeight = FontWeight.Bold, color = P.ink, maxLines = 1)
                    val scope = androidx.compose.runtime.rememberCoroutineScope()
                    Text(weather ?: tr("☁ 看本地天气"), fontSize = 12.sp, color = if (weather == null) P.mintDeep else P.sub, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.align(Alignment.Bottom).padding(bottom = 3.dp).clip(RoundedCornerShape(8.dp)).clickable {
                            if (weatherOn) scope.launch { weather = tr("刷新中…"); weather = Weather.local(ctx, force = true) }
                            else askLocation = true
                        }.padding(horizontal = 4.dp))
                }
                Text(tr("{0}，{1} · {2}月{3}日", hello, cfg.profile.nickname.ifBlank { tr("朋友") }, Time.today().monthValue, Time.today().dayOfMonth), fontSize = 13.sp, color = P.sub)
            }
            Row(
                Modifier.mdTag(if (Md.kind == MdKind.CREAM) P.gold else P.pink).padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PointsIcon(20.dp)
                Spacer(Modifier.width(4.dp))
                Text("${cfg.economy.points}", fontWeight = FontWeight.Bold, color = P.ink)
            }
            Spacer(Modifier.width(8.dp))
            val can = Economy.canCheckIn(cfg)
            MdButton({ toast(Actions.checkIn(ctx)) }, Modifier.height(36.dp), enabled = can, role = MdRole.SOLID,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 2.dp)) { Text(if (can) tr("签到") else tr("已签到"), fontSize = 14.sp) }
        }
        Gap(10.dp)
        } else Gap(8.dp)

        // 宠物舞台
        if (pet != null) PetStage(pet.name, pet.species, action, PetSim.describe(pet, now < PetFx.wokenUntil, dozing = action == "sleep"), bubble, pet.worn, Outfits.cuteness(ctx, pet.worn),
            onPress = { PetVoice.play(ctx, pet.species) },
            onTap = { Actions.petPet(ctx); bubble = Speech.bubble(pet, com.mengding.app.pet.Emotes.has(ctx, pet.species)) }, onLong = { menu = true }, stageHeight = frameHeight, use3d = use3d,
            expanded = expanded, onInventory = openPanel, bubbleFood = mealTalk?.takeIf { it.first == bubble }?.second, fest = fest?.art)
        // 宠物都召回了：相框和场景照样在，只能看不能操作；提示去宠物部屋带一只出门
        else if (homePet != null) PetStage(tr("没有宠物出门"), homePet.species, "sleep", tr("都在宠物部屋，去部屋带一只出门吧"), null, emptyList(), 0,
            onPress = {}, onTap = { toast(tr("现在没有宠物出门，去宠物部屋选一只带出门才能互动")) }, onLong = {}, stageHeight = frameHeight, use3d = use3d,
            expanded = expanded, onInventory = {}, showPet = false, fest = fest?.art)
        FestiveGift(cfg, fest)
        // 体力 / 饱食 / 水分 和 食物 / 饮料 / 服装 快捷按钮包在同一个框里
        Gap(10.dp)
        MCard(padding = 14.dp) {
            pet?.let {
                PetStatBars(cfg, it, still = loading)
                Gap(12.dp)
            }
            QuickShopRow(openPanel)
        }
        HomeWidgetsSection(loading) { k ->
            when (k) { "water" -> WaterCard(ctx); "meal" -> MealCard(ctx); "sleep" -> SleepCard(ctx); else -> TodayTasksCard() }
        }
        OtherRemindersCard()
        Gap(10.dp)
        Reminders.nextTime()?.let {
            Text(tr("下一次提醒：{0}", Time.hm(it)), fontSize = 13.sp, color = P.sub, modifier = Modifier.padding(start = 4.dp))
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
    if (use3d && UnityHost.farmOn) FarmScene(expanded)
    }

    if (deskChooser) {
        AlertDialog(
            onDismissRequest = { deskChooser = false },
            title = { Text(tr("书桌电脑")) },
            text = {
                Column {
                    listOf(tr("写便签") to "notes", tr("玩解压游戏") to "games").forEach { (label, page) ->
                        Text(label, Modifier.fillMaxWidth().clickable { deskChooser = false; UnityHost.collapse(); Nav.go(page) }
                            .padding(vertical = 12.dp), fontSize = 16.sp, color = P.ink)
                    }
                }
            },
            confirmButton = { TextButton({ deskChooser = false }) { Text(tr("收起")) } },
        )
    }

    if (askLocation) {
        AlertDialog(
            onDismissRequest = { askLocation = false },
            title = { Text(tr("看看你那里的天气")) },
            text = {
                Text(tr("萌叮需要知道你的大致位置（精确到约 1 公里）来查当地天气。\n") +
                    tr("· 位置只用来查天气，发给公开天气服务 Open-Meteo，不保存、不上传到别处\n") +
                    tr("· 接下来手机会弹出位置权限提示，选「仅在使用该应用时允许」就够了\n") +
                    tr("· 随时可以在「我的 → 隐私与数据」里关掉"))
            },
            confirmButton = {
                TextButton({
                    askLocation = false
                    if (Weather.permitted(ctx)) Store.update { it.copy(settings = it.settings.copy(localWeather = true)) }
                    else locationLauncher.launch(android.Manifest.permission.ACCESS_COARSE_LOCATION)
                }) { Text(tr("同意，获取位置")) }
            },
            dismissButton = { TextButton({ askLocation = false }) { Text(tr("暂不")) } },
        )
    }

    mealAsk?.let { l -> HomeMealDialog(ctx, l) { mealAsk = null } }
    if (menu && pet != null) {
        AlertDialog(
            onDismissRequest = { menu = false },
            title = { Text(tr("和 {0} 玩", pet.name)) },
            text = {
                // 横屏很矮：两个一排，不用往下翻就看得到全部
                val low = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 480
                Column {
                    listOf(
                        tr("喝水打卡（记录自己）") to { toastRecord(Actions.drink(ctx)) },
                        tr("吃饭打卡（记录自己）") to { mealAsk = Actions.currentMeal(); if (mealAsk == null) toast(tr("今天三餐都记过啦")) },
                        // HD-2D 场景里叫醒、摸摸都让场景里的它自己演，记录跟着它回的消息走
                        if (pet.sleeping) tr("叫醒它") to { if (use3d) UnityHost.command("pet_tap") else toast(Actions.wakePet(ctx, pet.id)) }
                        else tr("哄睡") to { lullPet() },
                        tr("摸摸它") to { if (use3d) UnityHost.command("pet_tap") else toast(Actions.petPet(ctx)) },
                        tr("去玩解压游戏") to { Nav.go("games") },
                    ).chunked(if (low) 2 else 1).forEach { line ->
                        Row {
                            line.forEach { (label, run) ->
                                Text(label, Modifier.weight(1f).clickable { menu = false; run() }.padding(vertical = if (low) 8.dp else 12.dp),
                                    fontSize = if (low) 14.sp else 16.sp, color = P.ink)
                            }
                            if (low && line.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            },
            confirmButton = { TextButton({ menu = false }) { Text(tr("收起")) } },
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
    bubbleFood: String? = null,
    /** 今天画框挂什么节日装饰（assets/fest），平时是 null */
    fest: String? = null,
) {
    val cfg by Store.config.collectAsState()
    // 场景每分钟看一次该不该换（按时间 / 下雨下雪 / 12 月）
    var minute by remember { mutableStateOf(java.time.LocalDateTime.now()) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(60_000 - System.currentTimeMillis() % 60_000 + 20); minute = java.time.LocalDateTime.now() } }
    val code = if (cfg.settings.localWeather) Weather.code else null
    val key = cfg.settings.homeScene.takeIf { it in Scenes.ALL } ?: Scenes.auto(minute, Weather.snowy(code))
    val ctx = LocalContext.current
    // 浅色字：2D 场景看那张图自己的设定，Unity 场景看它现在是不是夜里（以前一律按 2D 场景的钟点，清晨 5 点就换成白天的浅底）
    val flatLight = remember(key) { Scenes.load(ctx, key).lightText }
    val light = if (use3d) UnityHost.night else flatLight
    val sceneTap = remember { SceneTap() }
    var showMap by remember { mutableStateOf(false) }   // 世界地图（点场景名 / 宠物走进光圈）
    val mapScope = androidx.compose.runtime.rememberCoroutineScope()
    var mapOpening by remember { mutableStateOf(false) }
    /** 开地图：先问场景宠物在哪，最多等 300 毫秒。地图一开场景就停住了，那时再问可能等不到回话，头像出不来 */
    fun openMap() {
        if (showMap || mapOpening) return
        mapOpening = true
        mapScope.launch {
            try {
                val n = com.mengding.app.unity.Guide.told
                if (showPet) { UnityHost.where(); for (i in 1..15) { if (com.mengding.app.unity.Guide.told != n) break; delay(20) } }
                showMap = true
            } finally { mapOpening = false }
        }
    }
    // 底部的地点名字平时藏着，规则见 PlaceTag：刚进来、换地方、点了场景时露面 3 秒；拖着场景、盖着加载底色、按着名字、开着地图、开着读屏时不藏
    val place = if (use3d) UnityHost.sceneTitle() else Scenes.ALL[key] ?: key
    val tagPress = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val tagPressed by tagPress.collectIsPressedAsState()
    var tagPokes by remember { mutableStateOf(0) }
    var moving by remember { mutableStateOf(false) }
    var covered by remember { mutableStateOf(use3d) }
    var tagOn by remember { mutableStateOf(true) }
    val tagStay = PlaceTag.stay(reader = screenReaderOn(), pressed = tagPressed, mapOpen = showMap, moving = moving, covered = use3d && (covered || UnityHost.trip != null))
    LaunchedEffect(place, expanded, tagStay, tagPokes) { tagOn = true; tagStay?.let { delay(it); tagOn = false } }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { tagPokes++; onPauseOrDispose { moving = false } }
    val pixel = Md.kind == MdKind.PIXEL
    // 相框式场景：外层负责稳定比例、边缘和阴影，内层才接收场景触摸。
    // 这样滚动首页时不会把边框误判成宠物操作区域。
    // 三层叠着：画框和场景 → 节日装饰 → 名字牌、按钮和气泡。装饰会探出画框，不能放在会裁切的画框里面
    Box(Modifier.fillMaxWidth().height(stageHeight).coachTarget("home_stage")) {
    Box(
        Modifier.fillMaxSize()
            // 像素风：铆钉包角的方木框，画在场景上面、压住场景边缘一点点；其他风格见 stageFrame（饼干框 / 漫画格 / 胶带贴的照片）
            .then(if (pixel) Modifier.clip(PxNotch).background(FrameWood).drawWithContent { drawContent(); drawPxFrame(PxFrames.scene, Color.Transparent) }
            else Modifier.stageFrame(tape = fest == null || expanded))
            .padding(7.dp),
    ) {
        Box(
            Modifier.fillMaxSize()
                .clip(if (pixel) androidx.compose.ui.graphics.RectangleShape else RoundedCornerShape(stageInnerRadius(Md.kind)))
                .then(if (use3d) Modifier else Modifier.pointerInput(species, showPet) {
                    detectTapGestures(onPress = { onPress() }, onLongPress = { tagPokes++; onLong() }, onTap = { off ->
                        tagPokes++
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
        if (use3d) UnityStage(Modifier.fillMaxSize(), onCover = { covered = it }) { u ->
            moving = u == PlaceTag.Use.MOVING
            if (u == PlaceTag.Use.TAP) tagPokes++
        }
        // 2D 场景没有宠物出门时，画家里那只在睡觉（只展示）
        else LiveScene(key, species, action, outfits, rain = Weather.rainy(code), modifier = Modifier.fillMaxSize(), bubble = bubble,
            bubbleStyle = cfg.settings.bubbleStyle, tap = sceneTap)
        if (!pixel) StageMask(Modifier.matchParentSize())
        }
    }
    if (fest != null && !expanded) FestiveFrame(fest, Modifier.matchParentSize())
    Box(Modifier.fillMaxSize().padding(7.dp)) {
        Box(Modifier.fillMaxSize().clip(if (pixel) androidx.compose.ui.graphics.RectangleShape else RoundedCornerShape(stageInnerRadius(Md.kind)))) {
        // HD-2D 小镇：气泡用和 2D 场景同一套画法画在 Unity 画面上面，跟着 Unity 报上来的头顶位置走
        // 换场景时画面是定住的，气泡先藏起来（不能摘掉，不然回来会把居民最后一句再说一遍）
        if (use3d) Hd2dBubbles(bubble, species, cfg.settings.bubbleStyle, bubbleFood, Modifier.matchParentSize().graphicsLayer { alpha = if (UnityHost.trip == null) 1f else 0f })
        // HD-2D 小镇：小喇叭，开关首页背景音乐（4.0.24 从左下角挪到右上角：收起时在「萌度」下面，展开时在右上角原来「互动」的位置）
        // 4.0.27：收起时再往下挪一点，不压住「萌度」
        if (use3d) {
            val musicOn = cfg.settings.homeMusic
            Box(Modifier.align(Alignment.TopEnd).padding(top = if (expanded) 12.dp else 58.dp, end = if (expanded) 12.dp else 10.dp).size(34.dp)
                .stagePlate(17.dp)
                .clickable { Store.update { it.copy(settings = it.settings.copy(homeMusic = !musicOn)) } },
                contentAlignment = Alignment.Center) {
                val say = if (musicOn) tr("关掉背景音乐") else tr("打开背景音乐")
                if (pixel) PxIcon(if (musicOn) PxArts.Sound else PxArts.Mute, say, line = if (musicOn) LocalUiTheme.current.primaryDeep else PxInkSoft)
                else StyleIconView(if (musicOn) StyleIcons.Sound else StyleIcons.Mute, say, 20.dp, sticker = false, dark = false)
            }
            // 拍照：小喇叭下面。只拍场景，按钮、气泡和数值都不会进照片
            var shot by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            var shooting by remember { mutableStateOf(false) }
            val failed = tr("没拍到，等画面出来再试一次")
            Box(Modifier.align(Alignment.TopEnd).padding(top = if (expanded) 54.dp else 100.dp, end = if (expanded) 12.dp else 10.dp).size(34.dp)
                .stagePlate(17.dp)
                .clickable { if (shot == null && !shooting && UnityHost.trip == null) scope.launch { shooting = true; try { shot = UnityHost.photo() } finally { shooting = false }; if (shot == null) MdToasts.show(failed) } },
                contentAlignment = Alignment.Center) { MdIcon(Ic.Camera, tr("拍照"), Modifier.size(20.dp), LocalUiTheme.current.primaryDeep) }
            shot?.let { b -> PhotoDialog(b, remember(b) { java.time.LocalDate.now().let { "${it.year}.${it.monthValue}.${it.dayOfMonth}" } + " · " + UnityHost.sceneTitle() }) { shot = null } }
            if (showPet) DexFinds(minute.toLocalDate())
            // 「收竿」在正下方：左边是遥控杆，右边是「收起」
            var fishing by remember { mutableStateOf(false) }
            FishingHost(if (showPet) Outfits.held(ctx, outfits) else "", open = expanded, Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp)) { fishing = it }
            if (com.mengding.app.BuildConfig.DEV_TOOLS) {
                LaunchedEffect(Unit) { com.mengding.app.unity.DevScene.load(ctx) }
                if (expanded && com.mengding.app.unity.DevScene.unlocked && com.mengding.app.unity.DevScene.fish) FishingDevBar(Modifier.align(Alignment.BottomCenter).padding(bottom = 80.dp))
            }
            // 4.0.22：左下角的「地图」按钮去掉，改成点场景名（收起时底部铭牌、展开时顶上「某某的家」）打开世界地图，见下面 SceneName
            // 场景要求打开世界地图时也打开（open_worldmap）
            val mapReq = UnityHost.worldMapRequests
            var seenReq by remember { mutableStateOf(mapReq) }
            LaunchedEffect(mapReq) { if (mapReq != seenReq) { seenReq = mapReq; openMap() } }
            if (showMap) WorldMapDialog(current = UnityHost.scene, pet = species.takeIf { showPet }, onDismiss = { showMap = false }, onGo = { UnityHost.gotoScene(it) })
            // 4.0.24 小地图（我的 → 界面主题 → 特殊场景 → 显示小地图）：左上角，收起时在名字牌下面，展开时在「收起」下面
            // 4.0.25：相框里（没展开）不显示小地图和遥控杆，展开后才有；小地图贴着左上角（只让开挖孔）
            LaunchedEffect(cfg.settings.minimap, expanded) { UnityHost.setMiniMap(cfg.settings.minimap && expanded) }
            if (cfg.settings.minimap && expanded) SceneMiniMap(Modifier.align(Alignment.TopStart)
                .windowInsetsPadding(WindowInsets.displayCutout).padding(start = 4.dp, top = 4.dp),
                maxW = 132.dp, maxH = 92.dp)
            // 1.4.3 地图上标了目的地：下面一条写着去哪、还剩几米；竖屏开着遥控杆时放在它上面（横屏够宽，不用抬，抬高了压着宠物）
            // 正在钓鱼时让给「收竿」；没抬高时，底下弹提示也先让开
            if (!showPet) LaunchedEffect(Unit) { com.mengding.app.unity.Guide.stop() }
            val tall = androidx.compose.ui.platform.LocalConfiguration.current.let { it.screenHeightDp >= it.screenWidthDp }
            val lift = cfg.settings.joystick && tall
            val tip by MdToasts.current.collectAsState()
            if (expanded && FarmUi.target == null && !fishing && (lift || tip?.top != false))
                GuideBar(Modifier.align(Alignment.BottomCenter).padding(bottom = if (lift) 144.dp else 50.dp))
            // 遥控杆（我的 → 界面主题 → 特殊场景 → 开启遥控杆）：左下角小喇叭上面；没带宠物出门时灰掉，按下提示
            // 农场面板弹着时先收起来，免得压在一起
            if (cfg.settings.joystick && expanded && FarmUi.target == null) {
                val toast = toaster()
                Joystick(Modifier.align(Alignment.BottomStart).padding(start = 10.dp, bottom = 14.dp),
                    size = 120.dp, enabled = showPet,
                    onDisabledPress = { toast(tr("先去宠物部屋带一只宠物出门，才能用遥控杆")) }) { x, y -> UnityHost.stick(x, y) }
            }
        }
        // 4.0.27：展开后顶上写现在在哪（以前不管在哪都写「某某的家」），提示也按场景来
        if (expanded) ExpandedChrome(
            title = when { !use3d -> tr("{0}的家", name); UnityHost.inPetRoom && showPet -> tr("{0}的宠物屋", name); else -> UnityHost.sceneTitle() },
            tip = when {
                !showPet -> tr("单指拖动看四周 · 双指放大")
                Places.isRoom(UnityHost.scene) -> tr("点地面走过去 · 走到门口的光圈回{0} · 双指放大", Places.title(Places.region(UnityHost.scene)))
                else -> tr("点地面走过去 · 走进光圈就能进屋 · 双指放大")
            },
            onInventory = onInventory, onMap = if (use3d) ({ openMap() }) else null)
        else {
        // 名字和状态放在半透明小底上，什么背景都看得清
        // 场景画面读屏念不出来：名字牌念出名字和状态，双击等于摸摸它
        Column(Modifier.align(Alignment.TopStart).padding(10.dp).stagePlate(14.dp, night = light)
            .semantics(mergeDescendants = true) { if (showPet) onClick(tr("摸摸它")) { onTap(); true } }
            .padding(horizontal = 10.dp, vertical = 5.dp)) {
            Text(name, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = if (light) Color.White else plateInk())
            Text(desc, fontSize = 12.sp, color = if (light) Color(0xFFDDE2F6) else plateSoft())
        }
        Text(tr("萌度 {0}", cuteness), Modifier.align(Alignment.TopEnd).padding(12.dp)
            .stagePlate(14.dp).padding(horizontal = 10.dp, vertical = 5.dp),
            fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PxInkPink)
        // 2D 场景的说话气泡由 LiveScene 跟着宠物头顶画（SceneBubble），这里不再固定摆放
        if (use3d && showPet) Text(tr("更多 ›"), Modifier.align(Alignment.BottomEnd).padding(8.dp).coachTarget("home_more").stagePlate(10.dp)
            .clickable { UnityHost.expand("more") }.padding(horizontal = 10.dp, vertical = 4.dp),
            fontSize = 12.sp, color = plateSoft())
        }
        }
        // 相框铭牌把场景和首页其它卡片分开，也让当前场景始终可识别（全屋横屏时顶上已经有场景名，不再挂）。
        // HD-2D：铭牌就是地图入口（带小地图图标），点它打开世界地图
        if (!expanded) androidx.compose.animation.AnimatedVisibility(tagOn, Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp),
            enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(PlaceTag.FADE)),
            exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(PlaceTag.FADE))) {
            // 正在淡出时就不能点了，免得点场景点出地图来
            Row(
                Modifier.stagePlate(8.dp, accent = true)
                    .then(if (use3d && tagOn) Modifier.clickable(tagPress, androidx.compose.foundation.LocalIndication.current) { openMap() } else Modifier)
                    .padding(horizontal = 12.dp, vertical = if (use3d) 4.dp else 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (use3d) { PxOrIcon(PxArts.Pin, StyleIcons.Pin, tr("打开地图"), 15.dp, dark = false); Spacer(Modifier.width(4.dp)) }
                Text(place, fontSize = if (use3d) 11.sp else 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF704636))
                if (use3d) Text(" ›", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF704636))
            }
        }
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
            PxOrIcon(PxArts.Water, StyleIcons.Water, null, 28.dp)
            Column(Modifier.weight(1f)) {
                Text(tr("喝水"), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = P.ink)
                Text("$total / ${goal}ml" + if (total >= Actions.waterCap(cfg)) tr("（今天已到上限）") else "", fontSize = 13.sp, color = P.sub)
            }
            PrimaryButton(tr("喝水"), icon = Ic.Plus, enabled = total < Actions.waterCap(cfg)) { drinking = true }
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
        title = { Text(tr("吃饭提醒时间")) },
        // 和提醒设置页同一个编辑器：改完马上重排闹钟
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { MealTimesEditor() } },
        confirmButton = { TextButton({ editTimes = false; Refresh.all(ctx) }) { Text(tr("好了")) } },
    )
    MCard {
        HRow {
            PxOrIcon(PxArts.Meal, StyleIcons.Meal, null, 28.dp)
            Text(tr("吃饭"), Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = P.ink)
            Text(tr("改提醒时间"), Modifier.mdTag()
                .clickable { editTimes = true }.padding(horizontal = 10.dp, vertical = 4.dp), fontSize = 12.sp, color = tagInk())
        }
        Gap(4.dp)
        Text(tr("点一下记录这一餐，可以写一句吃了什么"), fontSize = 12.sp, color = P.sub)
        Gap(10.dp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            cfg.profile.meals.forEach { m ->
                // 凌晨看到的午餐、晚餐说的是昨天那顿，和打卡记到哪天一致；记过的点开能补写吃了什么
                val log = Meals.find(priv, m.label, Meals.dayFor(cfg.profile.meals, m.label, Time.now()))
                Pill(if (log != null) tr("{0} 已吃", tr(m.label)) else "${tr(m.label)} ${m.time}", log != null) { noteFor = m.label }
            }
        }
    }
    noteFor?.let { label -> HomeMealDialog(ctx, label) { noteFor = null } }
}

/** 首页记一餐：没记过就打卡，记过了（比如从通知点的「吃了」）就补写吃了什么，时间不变 */
@Composable
private fun HomeMealDialog(ctx: android.content.Context, label: String, onDismiss: () -> Unit) {
    val toast = toaster()
    // 打开时就定好是哪一天、哪条记录，开着弹窗过了 0 点也不变
    val now = remember(label) { Time.now() }
    val plan = remember(label) { Store.cfg.profile.meals }
    val day = remember(label) { Meals.dayFor(plan, label, now) }
    val log = remember(label) { Meals.find(Store.priv, label, day) }
    val name = if (day == Time.today()) tr(label) else tr("昨天的{0}", tr(label))
    MealDialog(tr("记录{0}", name), Time.hm(log?.t ?: Meals.at(plan, label, day, now)), log?.note.orEmpty(), canEditTime = false,
        saveLabel = if (log == null) tr("记下") else tr("保存"), onDismiss = onDismiss) { _, note ->
        if (log == null) toastRecord(Actions.eat(ctx, label, note, on = day))
        else if (note != log.note) { Actions.editRecords(ctx) { Records.setMeal(it, day, label, log.t, note) }; toast(tr("{0} 记下了", name)) }
        onDismiss()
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
            PxOrIcon(PxArts.Sleep, StyleIcons.Sleep, null, 28.dp)
            Column(Modifier.weight(1f)) {
                Text(tr("睡觉"), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = P.ink)
                Text(
                    when {
                        tonight?.bedAt != null -> tr("今晚 {0} 睡下，晚安", Time.hm(tonight.bedAt))
                        hour in 5..14 && lastNight?.wakeAt == null -> tr("早上好，昨晚睡得怎么样？")
                        else -> tr("计划 {0} 睡觉，按时睡有奖励", cfg.profile.sleep)
                    }, fontSize = 13.sp, color = P.sub,
                )
            }
        }
        if (hour in 5..14 && lastNight?.wakeAt == null) {
            Gap(10.dp)
            HRow {
                Pill(tr("睡得好"), false) { toastRecord(Actions.wakeUp(ctx, 3)) }
                Pill(tr("一般"), false) { toastRecord(Actions.wakeUp(ctx, 2)) }
                Pill(tr("没睡好"), false) { toastRecord(Actions.wakeUp(ctx, 1)) }
            }
        } else if (tonight?.bedAt == null) {
            Gap(10.dp)
            GhostButton(tr("我去睡了"), icon = Ic.Moon) { toastRecord(Actions.goSleep(ctx)) }
        }
        HealthSleepHint()
    }
}

@Composable
private fun QuickShopRow(onOpen: (String) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val ctx = LocalContext.current
        val items = listOf(tr("喂食") to "food", tr("饮水") to "drink", tr("换装") to "outfit")
        // 奶油、漫画、线条：同样大小、同样位置，换成当前风格自己的画法
        if (Md.kind != MdKind.PIXEL) {
            val icons = listOf(StyleIcons.Meal, StyleIcons.Cup, StyleIcons.Shirt)
            items.forEachIndexed { i, (label, cat) ->
                Box(Modifier.weight(1f).height(36.dp).mdPressable(RoundedCornerShape(14.dp)) { onOpen(cat) }) { StyleQuickButton(label, icons[i], i) }
            }
            return@Row
        }
        items.forEach { (label, cat) ->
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
                    fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = PxInk)   // 底图一直是浅色，深色模式下字也用深色
            }
        }
    }
}

/** 等下一帧真正画完交给屏幕（不只是界面排好版） */
private suspend fun android.view.View.awaitDrawn() = kotlinx.coroutines.suspendCancellableCoroutine<Unit> { k ->
    viewTreeObserver.registerFrameCommitCallback { if (k.isActive) k.resumeWith(Result.success(Unit)) }
    invalidate()
}

/** 首页 3D 小屋：把 Unity 的画面挂进相框（或展开后的全屏层）；离开首页时摘下并暂停，省电。 */
@Composable
fun UnityStage(modifier: Modifier, onCover: (Boolean) -> Unit = {}, onUse: (PlaceTag.Use) -> Unit = {}) {
    // Unity 一启动就占着显卡编译场景用的程序。首页第一帧也要编自己的（漫画风画法多，要编的也多），两边一起抢会卡住好几秒，
    // 所以先等欢迎页放完、首页真正画上屏，再启动 Unity；这之前相框里是下面那层底色，和原来一样
    var go by remember { mutableStateOf(UnityHost.started) }
    val view = androidx.compose.ui.platform.LocalView.current
    val start = com.mengding.app.unity.SceneStart
    LaunchedEffect(Unit) {
        start.await(UnityHost.started, welcome = { snapshotFlow { start.welcoming }.first { !it } }) { view.awaitDrawn() }
        go = true
        if (!start.shown) { delay(start.QUIET); start.shown = true }
    }
    if (go) DisposableEffect(Unit) {
        UnityHost.setVisible(true)
        onDispose { UnityHost.setVisible(false) }
    }
    // Unity 画面是独立的 SurfaceView：刚挂上时第一帧还没画出来会是黑的，先用房间底色盖住，画出来后再揭开
    var cover by remember { mutableStateOf(true) }
    val tellCover by androidx.compose.runtime.rememberUpdatedState(onCover)
    val tellUse by androidx.compose.runtime.rememberUpdatedState(onUse)
    LaunchedEffect(cover) { tellCover(cover) }
    // 等得太久就给一句话和「重新加载」（把画面摘下来重新挂上），画面来了照样自己揭开。退到后台画面会被系统收走，回来重新盖上、重新等
    var slow by remember { mutableStateOf(false) }
    var round by remember { mutableStateOf(0) }
    val life = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(go, round) {
        if (!go) return@LaunchedEffect
        var least = 350L
        life.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            val hint = launch { delay(start.SLOW); slow = true }
            try {
                snapshotFlow { UnityHost.ready }.first { it }
                start.awaitPicture(least) { UnityHost.sample() }
                hint.cancel(); least = 0; cover = false; slow = false; start.shown = true
                kotlinx.coroutines.awaitCancellation()
            } finally { cover = true; slow = false }
        }
    }
    Box(modifier) {
        // 包一层自己的容器：视口在相框和全屏之间搬家时，旧容器释放只会摘自己身上的画面
        if (go) androidx.compose.runtime.key(round) {
            AndroidView(
                factory = { c -> PinchFrame(c) { u -> tellUse(u) }.also { it.addView(UnityHost.view(c), android.widget.FrameLayout.LayoutParams(-1, -1)) } },
                modifier = Modifier.fillMaxSize(),
                onRelease = { UnityHost.detach(it) },
            )
        }
        if (cover) Box(Modifier.fillMaxSize().background(Color(0xFFBFDDF2)), contentAlignment = Alignment.Center) {
            if (slow) Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("场景加载得有点慢，再等等"), Modifier.stagePlate(10.dp).padding(horizontal = 10.dp, vertical = 5.dp), fontSize = 13.sp, color = plateInk())
                Text(tr("重新加载"), Modifier.stagePlate(12.dp, accent = true).clickable { round++ }.padding(horizontal = 16.dp, vertical = 9.dp), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = plateInk())
            }
        }
        // 换场景的画面（定住、铃铛、猫头波纹）、传送扣萌点提示
        TravelOverlay(Modifier.fillMaxSize())
        TravelNotice(Modifier.fillMaxSize())
    }
}

/**
 * 装 Unity 画面的容器：第二根手指按下（双指缩放）时让外层的首页滚动别抢手势，两根手指的移动完整交给场景；
 * 4.0.24 单指拖动视角：手指横着划（横向位移先超过触摸阈值、且比竖向大）就整段交给场景拖镜头；竖着划照旧滚动首页
 * （全屏展开时外面没有滚动，单指怎么划都是拖镜头）。判断规则见 DragIntent，单测覆盖。
 */
private class PinchFrame(c: android.content.Context, private val onUse: (PlaceTag.Use) -> Unit) : android.widget.FrameLayout(c) {
    private val slop = android.view.ViewConfiguration.get(c).scaledTouchSlop.toFloat()
    private var downX = 0f; private var downY = 0f; private var decided = false
    private var how = DragIntent.Undecided
    override fun dispatchTouchEvent(e: android.view.MotionEvent): Boolean {
        when (e.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> { downX = e.x; downY = e.y; decided = false; how = DragIntent.Undecided }
            android.view.MotionEvent.ACTION_POINTER_DOWN -> { decided = true; how = DragIntent.Camera; onUse(PlaceTag.Use.MOVING); parent?.requestDisallowInterceptTouchEvent(true) }
            android.view.MotionEvent.ACTION_MOVE -> if (!decided) when (DragIntent.of(e.x - downX, e.y - downY, slop)) {
                DragIntent.Camera -> { decided = true; how = DragIntent.Camera; onUse(PlaceTag.Use.MOVING); parent?.requestDisallowInterceptTouchEvent(true) }
                DragIntent.Scroll -> { decided = true; how = DragIntent.Scroll }
                DragIntent.Undecided -> {}
            }
            android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> { decided = false; onUse(PlaceTag.end(how, e.actionMasked == android.view.MotionEvent.ACTION_CANCEL)); parent?.requestDisallowInterceptTouchEvent(false) }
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

/** 场景上面的小牌：像素风是羊皮纸小牌（night = 夜蓝），其他风格见 stageTag；accent = 底下的场景名 */
@Composable
internal fun Modifier.stagePlate(radius: Dp, night: Boolean = false, accent: Boolean = false): Modifier =
    if (Md.kind == MdKind.PIXEL) clip(PxNotch).pxPaper(night) else stageTag(radius, night, accent)

/** 小牌上的字色：牌子不管深浅色模式都是浅底 */
@Composable internal fun plateInk() = if (Md.kind == MdKind.CREAM) CreamInk else PxInk
@Composable private fun plateSoft() = if (Md.kind == MdKind.CREAM) Color(0xFF947567) else PxInkSoft

private val FrameWood = Color(0xFF9B613F)   // 像素木框底下垫的颜色

/** 全场景：卧室 + 客厅 + 庭院 / 露台的控件层。竖屏下一次看到一两个房间，左右拖动看全屋，双指缩放。 */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.ExpandedChrome(title: String, tip: String, onInventory: (String) -> Unit,
                                                                       onMap: (() -> Unit)? = null) {
    val pixel = Md.kind == MdKind.PIXEL
    // 同一句提示展开一次只说一遍；换了地方提示不一样了，等地名演完再说
    var hint by remember { mutableStateOf(false) }
    val told = remember { mutableSetOf<String>() }
    LaunchedEffect(tip) {
        hint = false
        if (!told.add(tip)) return@LaunchedEffect
        if (UnityHost.trip != null) { snapshotFlow { UnityHost.trip }.first { it == null }; delay(1600) }
        hint = true; delay(4000); hint = false
    }
    Row(Modifier.fillMaxWidth().align(Alignment.TopCenter).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        // 4.0.25：「收起」挪到右下角并缩小，左上角留给小地图；这里留同宽的空位让场景名居中
        Spacer(Modifier.width(if (onMap != null) 34.dp else 0.dp))
        Spacer(Modifier.weight(1f))
        // 顶上的场景名：HD-2D 下点它打开世界地图（左边小地图图标 + 右边 › 提示能点）
        Row(Modifier.stagePlate(12.dp)
            .then(if (onMap != null) Modifier.clickable { onMap() } else Modifier)
            .padding(horizontal = 12.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onMap != null) { PxOrIcon(PxArts.Pin, StyleIcons.Pin, tr("打开地图"), 18.dp, dark = false); Spacer(Modifier.width(5.dp)) }
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = plateInk())
            if (onMap != null) Text(" ›", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = plateSoft())
        }
        Spacer(Modifier.weight(1f))
        // 4.0.24：去掉右上角「互动」；这里留出小喇叭的位置，场景名保持居中
        Spacer(Modifier.width(if (onMap != null) 34.dp else 0.dp))
    }
    Text(tr("收起"), Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 14.dp).stagePlate(10.dp)
        .clickable { UnityHost.collapse() }.padding(horizontal = 9.dp, vertical = 4.dp),
        fontSize = 11.sp, color = plateInk())
    if (hint) Text(tip, Modifier.align(Alignment.TopCenter).padding(top = 60.dp)
        .stagePlate(10.dp, night = true).padding(horizontal = 10.dp, vertical = 4.dp),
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
private fun Hd2dBubbles(bubble: String?, species: String, bubbleStyle: String, food: String?, modifier: Modifier) {
    val ctx = LocalContext.current
    val petTalk = remember { SceneBubble() }
    val resTalk = remember { SceneBubble() }
    val emoteSheet = remember(species) { com.mengding.app.pet.Emotes.sheet(ctx, species) }
    val parts = remember(bubble) { com.mengding.app.logic.BubbleText.parse(bubble) }
    val foodSheet = remember(food) { food?.let { runCatching { com.mengding.app.pet.Emotes.ofIcon(com.mengding.app.pet.Foods.iconBitmap(ctx, it)) }.getOrNull() } }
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
                emote = foodSheet ?: if (emo != null) emoteSheet else null, emoteCol = if (foodSheet != null) 0 else emo?.col ?: 0)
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
