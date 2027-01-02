package com.mengding.app.ui

import android.os.SystemClock
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.mengding.app.data.Store
import com.mengding.app.logic.Actions
import com.mengding.app.logic.Dex
import com.mengding.app.logic.Fishing
import com.mengding.app.logic.Time
import com.mengding.app.logic.tr
import com.mengding.app.pet.Outfits
import com.mengding.app.unity.UnityHost
import kotlinx.coroutines.delay

/** 刚钓上来、等着弹卡片的那条。奖励在收竿那一刻就存好了；放在这里，切后台、收起场景也不丢卡片 */
private object Landed {
    /** 先让宠物把鱼提起来看一眼，再弹卡片 */
    const val WAIT = 1000L
    var got by mutableStateOf<Dex.Got?>(null)
    var at = 0L
}

/**
 * 钓鱼的界面（规则在 logic/Fishing.kt）。场景负责走到岸边、抛竿、画浮漂；这边定什么时候咬钩、算不算钓到、给什么。
 *   场景发来 fish_norod / fish_cast / fish_pull / fish_stop，这边回 fish_bite / fish_result / fish_stop
 * rod = 带出门那只手里的鱼竿，没拿、没带宠物是空串；open = 场景展开着（小画框里不能钓）；onCast = 开始钓、钓完了
 */
@Composable
fun FishingHost(rod: String, open: Boolean, modifier: Modifier = Modifier, onCast: (Boolean) -> Unit = {}) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    val line = remember { Fishing.Line() }
    var cast by remember { mutableStateOf<Fishing.Cast?>(null) }
    var shown by remember { mutableStateOf(false) }      // 卡片弹出来了
    val rodNow by rememberUpdatedState(rod)
    val openNow by rememberUpdatedState(open)
    val reader by rememberUpdatedState(screenReaderOn())

    fun stop() { line.stop()?.let { UnityHost.fishStop(it) }; cast = null }
    /** 收竿；重复的、不认识的编号不理 */
    fun pull(id: String) {
        val r = line.pull(id, SystemClock.uptimeMillis()) ?: return
        cast = null
        if (r != Fishing.Pull.CAUGHT) { UnityHost.fishResult(id, ""); MdToasts.show(tr("让它溜走了，再来一次吧")); return }
        var fish: Fishing.Fish? = null
        Store.update { st -> Fishing.land(st, Time.today()).let { (next, f) -> fish = f; next } }
        val f = fish ?: return
        UnityHost.fishResult(id, f.item.key)
        if (f.kept) { Landed.at = SystemClock.uptimeMillis(); Landed.got = Dex.Got(f.item, f.points, f.fresh) }
        else MdToasts.show(tr("{0}放回水里了。今天的鱼篓满了，明天再来", f.item.name))
    }

    LaunchedEffect(Unit) {
        UnityHost.events.collect { e ->
            val id = e.optString("id")
            when (e.optString("evt")) {
                "fish_norod" -> if (openNow) noRod(ctx)
                "fish_cast" -> {
                    val old = line.cast?.id
                    if (old == id) return@collect
                    // 这边对不上（上一条还没看完、刚收起、刚放下竿、在屋里）：让场景把竿收了
                    if (!openNow || rodNow.isEmpty() || Landed.got != null || !Fishing.allowed(e.optString("prop"))) { if (id.isNotEmpty()) UnityHost.fishStop(id); return@collect }
                    if (line.start(id, Fishing.window(rodNow, reader))) cast = line.cast
                }
                // 万一没带编号，就当说的是正在钓的这一竿
                "fish_pull" -> pull(id.ifEmpty { line.cast?.id.orEmpty() })
                "fish_stop" -> if (id.isEmpty() || line.cast?.id == id) { line.stop(); cast = null }
                "ready", "scene_change" -> { UnityHost.fishHinted = false; line.stop(); cast = null }
            }
        }
    }
    // 收起、换场景、宠物收回、换竿、切后台、离开首页：都当收竿走开
    LaunchedEffect(rod, open, UnityHost.scene, UnityHost.trip != null) { stop() }
    LifecycleResumeEffect(Unit) { onPauseOrDispose { stop() } }
    DisposableEffect(Unit) { onDispose { stop(); onCast(false) } }

    val id = cast?.id
    val biting = (cast?.biteAt ?: 0L) > 0L
    // 「收竿」没了以后，原地再挡半秒：手指慢半拍会点到地面，宠物就走开了
    var hold by remember { mutableStateOf(false) }
    LaunchedEffect(biting) { if (biting) hold = true else if (hold) { delay(500); hold = false } }
    val landed = Landed.got
    LaunchedEffect(landed) { shown = false; if (landed != null) { delay(Landed.at + Landed.WAIT - SystemClock.uptimeMillis()); shown = true } }
    val busy = id != null || hold || landed != null
    LaunchedEffect(busy) { onCast(busy) }
    LaunchedEffect(id) {
        if (id == null) return@LaunchedEffect
        delay(Fishing.WAIT.random())
        if (!line.bite(id, SystemClock.uptimeMillis())) return@LaunchedEffect
        cast = line.cast
        UnityHost.fishBite(id)
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        delay((line.cast?.window ?: 0L) + 50)
        pull(id)      // 一直没收：跑了
    }

    val c = cast
    if (c != null && c.biteAt > 0L) {
        val say = tr("咬钩了，点两下收竿")
        val focus = remember { FocusRequester() }
        LaunchedEffect(c.id) {
            if (!reader) return@LaunchedEffect
            @Suppress("DEPRECATION") view.announceForAccessibility(say)
            runCatching { focus.requestFocus() }
        }
        Box(modifier.focusRequester(focus).focusable()
            .clearAndSetSemantics { contentDescription = say; role = Role.Button; onClick { pull(c.id); true } }
            .stagePlate(16.dp, accent = true).clickable { pull(c.id) }.heightIn(min = 48.dp).padding(horizontal = 30.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center) { Text(tr("收竿"), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = plateInk()) }
    } else if (hold && open) Box(modifier.clearAndSetSemantics { }
        .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }
        .heightIn(min = 48.dp).padding(horizontal = 30.dp, vertical = 10.dp)) { Text(tr("收竿"), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.Transparent) }
    if (landed != null && shown) DexGotDialog(landed, if (landed.fresh) tr("新发现！") else tr("又钓到一条"), Fishing.DEX) { Landed.got = null }
}

/** 没拿竿就点水面：没买过带去商店，买过就帮它拿上。每次进场景只说一次 */
private fun noRod(ctx: android.content.Context) {
    if (UnityHost.fishHinted) return
    UnityHost.fishHinted = true
    val st = Store.cfg
    val mine = Outfits.all(ctx).filter { it.category == Outfits.HELD && it.key in st.economy.ownedOutfits }
    val pet = st.outingId
    if (mine.isEmpty()) MdToasts.ask(tr("先去商店买根鱼竿吧"), tr("去商店")) {
        UnityHost.collapse(); Nav.outfitCategory = Outfits.HELD; Nav.shopCategory = "outfit"; Nav.stack.clear(); Nav.tab = "shop"; ""
    } else if (pet != null) MdToasts.ask(tr("把鱼竿拿上才能钓鱼"), tr("拿上")) {
        // 有好几根时拿最好的那根
        Actions.wear(ctx, pet, mine.maxBy { it.price }.key, true); ""
    }
}

/** 开发菜单「假装能钓鱼」：场景还没做好时，替场景发消息来试界面。只在开发版里调用 */
@Composable
fun FishingDevBar(modifier: Modifier = Modifier) {
    var id by remember { mutableStateOf("") }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(tr("抛竿") to { id = UnityHost.nextId("fish"); UnityHost.devFish("fish_cast", id) }, tr("收竿") to { UnityHost.devFish("fish_pull", id) },
            tr("走开") to { UnityHost.devFish("fish_stop", id) }, tr("没拿竿") to { UnityHost.devFish("fish_norod", "") }).forEach { (t, run) ->
            Text(t, Modifier.stagePlate(10.dp).clickable { run() }.padding(horizontal = 9.dp, vertical = 5.dp), fontSize = 12.sp, color = plateInk())
        }
    }
}
