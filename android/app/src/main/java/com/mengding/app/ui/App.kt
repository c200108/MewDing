package com.mengding.app.ui

import com.mengding.app.logic.tr

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.remember
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mengding.app.MainActivity
import com.mengding.app.R
import com.mengding.app.data.Store
import com.mengding.app.logic.Period

/** 简单的页面导航：底部 5 个标签 + 一个子页面栈 */
object Nav {
    var tab by mutableStateOf("home")
    /** 商店标签页当前分类：food / drink / outfit / game / style（首页快捷按钮会改它） */
    var shopCategory by mutableStateOf("food")
    /** 打开服装货架时先停在哪一类（用一次就清掉），null = 全部 */
    var outfitCategory: String? = null
    /** 便签页停在「待办」还是「便签」 */
    var todo by mutableStateOf(false)
    val stack = mutableStateListOf<String>()
    /** 又点了一次当前的底部标签就加 1，页面看到它变了就滚回顶部（见 [BackToTop]） */
    var topTick by mutableIntStateOf(0)
    fun go(page: String) { stack.add(page) }
    fun back() { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }
}

/** px：像素风的图标；icon：奶油、漫画、线条三种风格的图标 */
private data class Tab(val key: String, val label: String, val px: PxArt, val icon: StyleIcon)

@Composable
fun AppRoot(act: MainActivity) {
    val cfg by Store.config.collectAsState()
    val consent by com.mengding.app.logic.Consent.accepted.collectAsState()
    val needConsent = com.mengding.app.logic.Consent.needsPrompt(consent)
    val splash = com.mengding.app.unity.SceneStart.welcoming   // 冷启动时只放一次启动页
    Box(Modifier.fillMaxSize().background(P.cream)) {
        when {
            // 合规：首次启动 / 协议更新先弹协议，同意之前什么都不做
            needConsent -> if (!splash) ConsentGate(act)
            !cfg.profile.onboarded -> Onboarding()
            cfg.settings.privacyLock && !act.unlocked -> Sensitive { LockScreen { act.authenticate() } }
            else -> Main()
        }
        // 解锁徽章的大徽章动画盖在最上面（启动页放完之后）
        if (!splash && !needConsent && cfg.profile.onboarded) { CoachLayer(); BadgeUnlockLayer() }
        if (!splash) NotOfficialDialog()
        if (!splash && !needConsent) DamageDialog()
        if (!splash && !needConsent && (!cfg.settings.privacyLock || act.unlocked)) { WhatsNewDialog(); StyleNoticeDialog(); ScenePackDialog() }
        val saveFailed by Store.saveFailed.collectAsState()
        // 保存在后台做，结果晚一点才到：打卡提示还挂着就换成实话，「撤销」照样能点
        LaunchedEffect(saveFailed) {
            if (!saveFailed) return@LaunchedEffect
            val m = MdToasts.current.value
            if (m?.top == true && m.action != null) MdToasts.current.value = m.copy(text = SAVE_FAILED) else MdToasts.show(SAVE_FAILED)
        }
        MdToastHost()
        if (splash) SplashScreen { com.mengding.app.unity.SceneStart.welcoming = false }
    }
}

/** 启动时发现数据文件坏了：说清楚哪些已经恢复、哪些没找回来 */
@Composable
private fun DamageDialog() {
    val d = Store.damage.collectAsState().value ?: return
    MdDialog(
        onDismissRequest = {},
        title = { Text(if (d.lost.isEmpty()) tr("数据已经恢复") else tr("有数据没能读出来")) },
        text = {
            Column {
                if (d.restored.isNotEmpty()) Text(tr("「{0}」的文件坏了，已经换回上一次保存的内容，最后一次改动可能没有。", d.restored.joinToString(tr("」「"))))
                if (d.lost.isNotEmpty()) Text(tr("「{0}」读不出来，坏文件留在手机里没有删。如果你导出过备份，可以在引导第一页或「我的 → 隐私与数据」里导入。", d.lost.joinToString(tr("」「"))))
            }
        },
        confirmButton = { TextButton({ Store.damageSeen() }) { Text(tr("知道了")) } },
    )
}

@Composable
private fun LockScreen(onUnlock: () -> Unit) {
    LaunchedEffect(Unit) { onUnlock() }
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Image(painterResource(LocalUiTheme.current.logo), null, Modifier.size(120.dp).clip(RoundedCornerShape(32.dp)))
        Gap(20.dp)
        Text(tr("萌叮已上锁"), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = P.ink)
        Gap(8.dp)
        Text(tr("验证身份后查看你的记录"), color = P.sub)
        Gap(28.dp)
        PrimaryButton(tr("解锁"), Modifier.width(180.dp), icon = Ic.Lock, onClick = onUnlock)
    }
}

@Composable
private fun Main() {
    val cfg by Store.config.collectAsState()
    val showPeriod = Period.enabled(cfg)
    val tabs = buildList {
        add(Tab("home", tr("今日"), PxArts.Today, StyleIcons.Today))
        if (showPeriod) add(Tab("period", tr("经期"), PxArts.Period, StyleIcons.Period))
        add(Tab("shop", tr("商店"), PxArts.Shop, StyleIcons.Shop))
        add(Tab("me", tr("我的"), PxArts.Me, StyleIcons.Me))
    }
    if (tabs.none { it.key == Nav.tab }) Nav.tab = "home"
    BackHandler(Nav.stack.isNotEmpty()) { Nav.back() }
    // 进子页面、切标签时原来那页会整个拿掉；滚到哪、选了什么由它替页面记着，回来时还在原位
    val kept = rememberSaveableStateHolder()
    val opened = remember { mutableSetOf<String>() }
    val open = Nav.stack.mapIndexed { i, p -> "$i:$p" }   // 带上第几层：同一个页面开了两次也不串
    LaunchedEffect(open) {
        // 退出去的子页面不再记，下次重新点进去从顶上开始
        (opened - open.toSet()).forEach { kept.removeState(it) }
        opened.clear(); opened += open
    }

    PeriodGuard(if (Nav.stack.isEmpty()) Nav.tab == "period" else Nav.stack.last() in PeriodLock.PAGES)
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val page = Nav.stack.lastOrNull()
            if (page != null) kept.SaveableStateProvider(open.last()) {
                if (page in PeriodLock.PAGES) Sensitive { PeriodGate { SubPage(page) } } else if (sensitivePage(page)) Sensitive { SubPage(page) } else SubPage(page)
            }
            else if (Nav.tab == "home") HomeScreen()   // 首页每次进来都从顶上开始，不记
            else kept.SaveableStateProvider("tab:" + Nav.tab) {
                when (Nav.tab) {
                    "room" -> RoomScreen()
                    "period" -> Sensitive { PeriodGate { PeriodScreen() } }
                    "notes" -> NotesScreen()
                    "games" -> GamesScreen()
                    "shop" -> ShopScreen()
                    else -> MeScreen()
                }
            }
        }
        // 全屋展开（横屏）时把底部标签栏让给场景
        if (Nav.stack.isEmpty() && !(Nav.tab == "home" && com.mengding.app.unity.UnityHost.expanded)) {
            MdNavBar {
                tabs.forEach { t -> MdNavItem(Nav.tab == t.key, t.label, t.px, t.icon) { if (Nav.tab == t.key) Nav.topTick++ else Nav.tab = t.key } }
            }
        }
    }
}

/** 里面有健康记录、密码或者删了找不回来的操作（见 Guard.kt） */
private fun sensitivePage(page: String) = page in setOf("privacy", "erase", "care", "records", "report", "stats", "profile", "mood", "healthdata") || page in PeriodLock.PAGES

/** 再点一次当前的底部标签，这一页滚回顶部 */
@Composable
internal fun BackToTop(state: ScrollState) {
    val start = remember { Nav.topTick }
    LaunchedEffect(Nav.topTick) { if (Nav.topTick != start) state.animateScrollTo(0) }
}

/** 子页面统一的标题栏 + 可滚动内容 */
@Composable
fun PageScaffold(title: String, scroll: Boolean = true, state: ScrollState = rememberScrollState(),
                 actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {}, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    BackToTop(state)
    Column(Modifier.fillMaxSize().statusBarsPadding().then(if (Nav.stack.isNotEmpty()) Modifier.navigationBarsPadding() else Modifier)) {
        MdTopBar(title, if (Nav.stack.isNotEmpty()) ({ Nav.back() }) else null, actions)
        val m = Modifier.fillMaxSize().padding(horizontal = 16.dp)
        Column(if (scroll) m.verticalScroll(state) else m) {
            content()
            Gap(28.dp)
        }
    }
}

/** 解压小游戏没有输赢结算：在里面玩满 20 秒就算「玩了一局」（每日小任务） */
@Composable
private fun RelaxPlayed(page: String) {
    LaunchedEffect(page) {
        kotlinx.coroutines.delay(20_000)
        com.mengding.app.logic.Actions.gamePlayed(com.mengding.app.MengDingApp.app, 0)
    }
}

@Composable
private fun SubPage(page: String) {
    when {
        page == "profile" -> ProfilePage()
        page == "reminders" -> ReminderSettingsPage()
        page == "display" -> PetDisplayPage()
        page == "icon" -> IconPage()
        page == "stats" -> StatsPage()
        page == "records" -> RecordsPage()
        page == "report" -> ReportPage()
        page == "note_trash" -> NoteTrashPage()
        page == "privacy" -> PrivacyPage()
        page == "about" -> AboutPage()
        page == "changelog" -> ChangelogPage()
        page == "licenses" -> LicensesPage()
        page == "terms" -> TermsPage()
        page == "policy" -> PrivacyPolicyPage()
        page == "erase" -> EraseAccountPage()
        page == "contact" -> ContactPage()
        page == "adopt" -> AdoptPage()
        page == "font" -> FontPage()
        page == "room" -> RoomScreen()
        page == "notes" -> NotesScreen()
        page == "games" -> GamesScreen()
        page == "period_stats" -> PeriodStatsPage()
        page == "period_doctor" -> PeriodDoctorPage()
        page == "period_set" -> PeriodSetPage()
        page == "farm" -> FarmPage()
        page == "farm_barn" -> FarmBarnPage()
        page.startsWith("farm_shop:") -> FarmShopPage(page.removePrefix("farm_shop:"))
        page == "care" -> CarePage()
        page == "game_pac" -> PacGamePage()
        page == "game_adv" -> AdvGamePage()
        page == "game_cloud" -> { RelaxPlayed(page); CloudGamePage() }
        page == "game_yarn" -> { RelaxPlayed(page); YarnGamePage() }
        page == "game_ink" -> { RelaxPlayed(page); InkGamePage() }
        page == "game_link" -> LinkGamePage()
        page == "speech" -> SpeechPage()
        page == "health" -> HealthPage()
        page == "mood" -> MoodPage()
        page == "dex" -> DexPage()
        page == "healthdata" -> HealthDataPage()
        page == "focus" -> FocusPage()
        page == "soothe" -> SoothePage()
        page == "customs" -> CustomRemindersPage()
        page.startsWith("customlog:") -> CustomHistoryPage(page.removePrefix("customlog:"))
        page.startsWith("album:") -> AlbumPage(page.removePrefix("album:"))
        page.startsWith("custom:") -> CustomEditPage(page.removePrefix("custom:"))
        page == "theme" -> ThemePage()
        page == "shop" -> ShopPage()
        page.startsWith("note:") -> NoteEditorPage(page.removePrefix("note:"))
        page.startsWith("pet:") -> PetDetailPage(page.removePrefix("pet:"))
        else -> PageScaffold(tr("页面不存在")) {}
    }
}
