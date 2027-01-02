package com.mengding.app.ui

import com.mengding.app.logic.tr

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Typeface
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mengding.app.R
import com.mengding.app.logic.Catalog
import com.mengding.app.logic.MapNames
import com.mengding.app.logic.MapNav
import com.mengding.app.logic.MapPlace
import com.mengding.app.logic.Places
import androidx.compose.ui.res.imageResource
import com.mengding.app.logic.Travel
import com.mengding.app.unity.DioramaPack
import com.mengding.app.unity.Guide
import com.mengding.app.unity.UnityHost
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * 世界地图上的一个地标（坐标是地图格子，原点左上）。x、y 是这个地方的中心（飞过去时对准它），labelX、labelY 是名牌上沿的中点。
 * scene = 能去的地标对应的 HD-2D 场景 id（rikatown → 小镇 RikaTown，pineforest → 松果林地）；不能去的为空
 * nearLabelY：放大到写建筑名字时名牌挪到哪；viewX、viewY、viewSpan：打开时对准哪、横着至少看得到多少格（0 = 照平时的近景）
 */
data class WorldLandmark(val id: String, val kind: String, val name: String, val x: Float, val y: Float, val playable: Boolean, val scene: String = "",
                         val labelX: Float = x, val labelY: Float = y, val nearLabelY: Float = labelY,
                         val viewX: Float = x, val viewY: Float = y, val viewSpan: Float = 0f) {
    /** Unity 里的场景 id（landmarks.json 里小镇写的是小写 rikatown） */
    val unityScene: String get() = if (scene.equals("rikatown", ignoreCase = true)) "RikaTown" else scene
    /** 现在是不是在这里（在屋子里的，算在屋子所在的大地图） */
    fun isHere(current: String): Boolean = playable && unityScene == com.mengding.app.logic.Places.region(current)
}

/** 地图的平移缩放：scale = 屏幕像素 / 地图像素；offset = 地图左上角在屏幕上的位置。纯计算，单测覆盖 */
data class MapView(val scale: Float, val offset: Offset) {
    fun toMap(screen: Offset) = (screen - offset) / scale
    fun toScreen(map: Offset) = map * scale + offset

    /** 双指：以 centroid 为中心缩放 zoom 倍、再平移 pan；结果夹在 [minScale, maxScale]，地图不拖出屏幕 */
    fun transform(centroid: Offset, pan: Offset, zoom: Float, minScale: Float, maxScale: Float, view: IntSize, map: IntSize, bottom: Float = 0f): MapView {
        val s = (scale * zoom).coerceIn(minScale, maxScale)
        val anchor = toMap(centroid)
        val o = centroid - anchor * s + pan
        return MapView(s, o).clamped(view, map, bottom)
    }

    /** bottom：屏幕底下被地名按钮占掉的高度，地图比屏幕矮时在剩下的地方居中 */
    fun clamped(view: IntSize, map: IntSize, bottom: Float = 0f): MapView {
        fun axis(o: Float, viewLen: Int, mapLen: Float, used: Float): Float =
            if (mapLen <= viewLen) max(0f, (viewLen - used - mapLen) / 2) else o.coerceIn(viewLen - mapLen, 0f)
        return MapView(scale, Offset(axis(offset.x, view.width, map.width * scale, 0f), axis(offset.y, view.height, map.height * scale, bottom)))
    }

    companion object {
        /** 最小：整张地图都在屏幕里（四周留一点海） */
        fun wholeScale(view: IntSize, map: IntSize, bottom: Float = 0f): Float = min(view.width / map.width.toFloat(), (view.height - bottom) / map.height.toFloat()) * .98f

        /** 对准一个地方看近景：一格放大成几个屏幕像素，取整数，像素边才整齐；屏幕再大也不会比铺满还小 */
        fun nearScale(density: Float, view: IntSize, map: IntSize): Float =
            max((density * 1.6f).roundToInt().coerceAtLeast(1).toFloat(), ceil(max(view.width / map.width.toFloat(), view.height / map.height.toFloat())))

        fun at(view: IntSize, map: IntSize, focus: Offset, scale: Float, bottom: Float = 0f): MapView =
            MapView(scale, Offset(view.width / 2f, view.height / 2f) - focus * scale).clamped(view, map, bottom)

        /** 从 a 飞到 b 的途中（t 0..1）：缩放按倍数走，中心点直线走，看着匀 */
        fun between(a: MapView, b: MapView, t: Float, view: IntSize, map: IntSize, bottom: Float = 0f): MapView {
            val mid = Offset(view.width / 2f, view.height / 2f)
            val s = a.scale * (b.scale / a.scale).pow(t)
            val ca = a.toMap(mid); val cb = b.toMap(mid)
            return at(view, map, ca + (cb - ca) * t, s, bottom)
        }

        /** 一个地标的房子大概占多大（离中心多少个地图格子以内） */
        private const val PLACE = 64f

        /** 点到哪个地标：点在名牌上，或点在那个地方的房子附近；都沾边时取最近的 */
        /** house = false：开放了的地方只认名牌，不认房子（放大看时点房子、点路是标目的地） */
        fun hit(marks: List<WorldLandmark>, view: MapView, screen: Offset, radiusPx: Float, house: Boolean = true): WorldLandmark? =
            marks.map { m ->
                // 放大看时房子也大，整座都点得到：PLACE 个地图格子以内都算，换算成和名牌一样的尺子再比
                val place = (view.toScreen(Offset(m.x, m.y)) - screen).getDistance() * radiusPx / max(radiusPx, PLACE * view.scale)
                val d = view.toScreen(Offset(m.labelX, m.labelY)) - screen
                m to min(if (house || !m.playable) place else Float.MAX_VALUE, hypot(d.x / 2.2f, d.y + radiusPx * .5f))      // 名牌是横的，横向放宽
            }.filter { it.second <= radiusPx }.minByOrNull { it.second }?.first

        /** 名牌左边放在哪：平时以 cx 为中心；这个地方在屏幕里、牌子却伸出左右边时挪回来，字能看全 */
        fun plateLeft(cx: Float, plate: Int, viewWidth: Int, margin: Float): Float {
            val left = cx - plate / 2f
            return if (cx < 0 || cx > viewWidth || plate + margin * 2 > viewWidth) left else left.coerceIn(margin, viewWidth - plate - margin)
        }
    }
}

/** 解好的地图：画面、缩小一半的画面（看全图时用，不闪）、地标、留给以后新场景的空位、名牌用的像素字体 */
private class WorldArt(val image: ImageBitmap, val half: ImageBitmap, val size: IntSize, val marks: List<WorldLandmark>, val places: List<MapPlace>, val slots: List<Offset>, val font: FontFamily?, val nav: MapNav?)

private fun loadWorld(ctx: Context): WorldArt {
    DioramaPack.ensure(ctx.applicationContext, DioramaPack.WORLD)
    val dir = DioramaPack.dir(ctx, DioramaPack.WORLD)
    val path = File(dir, "map.img").absolutePath
    fun decode(sample: Int) = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: error("map.img")
    val json = JSONObject(File(dir, "landmarks.json").readText())
    val arr = json.getJSONArray("landmarks")
    val marks = (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        val x = o.getDouble("x").toFloat(); val y = o.getDouble("y").toFloat()
        fun f(k: String, or: Float) = o.optDouble(k, or.toDouble()).toFloat()
        WorldLandmark(o.getString("id"), o.getString("kind"), tr(o.getString("name")), x, y, o.optBoolean("playable"),
            if (o.isNull("scene")) "" else o.optString("scene"), f("labelX", x), f("labelY", y), f("nearLabelY", f("labelY", y)), f("viewX", x), f("viewY", y), f("viewSpan", 0f))
    }
    val pl = json.optJSONArray("places")
    val places = (0 until (pl?.length() ?: 0)).map { i ->
        val o = pl!!.getJSONObject(i)
        MapPlace(o.getString("area"), tr(o.getString("name")), o.getDouble("x").toFloat(), o.getDouble("y").toFloat(), o.optString("kind") == "building", o.optDouble("w", .0).toFloat(), o.optDouble("h", .0).toFloat(), o.getString("name"))
    }
    val sl = json.getJSONArray("slots")
    val slots = (0 until sl.length()).map { i -> sl.getJSONObject(i).let { Offset(it.getDouble("x").toFloat(), it.getDouble("y").toFloat()) } }
    val full = try { decode(1) } catch (e: OutOfMemoryError) { decode(2) }        // 内存不够就只用一半大小的，位置不受影响
    val w = json.getInt("w"); val h = json.getInt("h")
    // 小的那张从大的缩出来，不再解码第二遍
    val half = if (full.width < w) full else runCatching { android.graphics.Bitmap.createScaledBitmap(full, w / 2, h / 2, true) }.getOrDefault(full)
    val font = File(dir, "label.ttf").takeIf { it.exists() }?.let { f -> runCatching { FontFamily(Typeface.createFromFile(f)) }.getOrNull() }
    return WorldArt(full.asImageBitmap(), half.asImageBitmap(), IntSize(w, h), marks, places, slots, font, runCatching { Guide.load(ctx) }.getOrNull())
}

private val SEA = Color(0xFF4088AF)          // 地图四边渐隐成的海色，地图外面接着是它
private val PLATE = Color(0xFF382E48)
private val GOLD = Color(0xFFE8BE68)
private val PAPER = Color(0xFFFAF3E2)

/**
 * 世界地图（HD-2D 首页左下角的「地图」）：代码画的像素世界，打在 assets/hd2d/worldmap.pak 里（map.img（WebP）+ landmarks.json + label.ttf），
 * 第一次打开时解到私有目录。打开先对准宠物所在的地方；双指缩放、拖动、双击放大；底下一排地名点了就飞过去看，右上「看全图」。
 * 放大到一定程度就写出每栋建筑的名字，挤不下的是小金点，点名字或小点飞近看。
 * 点地图上能去的地标就传送，已经在那里就关地图；没开放的地标和留给以后的空位先「敬请期待」。
 * 1.4.3：带出门的宠物（pet = 种类，没带是 null）在哪，头像小标就插在哪；点建筑名字、点能走到的地方插一面旗，算好路线，带它走过去。
 */
@Composable
fun WorldMapDialog(current: String = "RikaTown", pet: String? = null, onDismiss: () -> Unit, onGo: (String) -> Unit = {}) {
    val ctx = LocalContext.current
    // 提示条画在对话框里面（App 的 toast 在主窗口，会被对话框挡住）
    var hint by remember { mutableStateOf<Pair<String, Long>?>(null) }
    LaunchedEffect(hint) { val h = hint ?: return@LaunchedEffect; kotlinx.coroutines.delay(1800); if (hint == h) hint = null }
    var art by remember { mutableStateOf<WorldArt?>(null) }
    var failed by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<WorldLandmark?>(null) }
    val points = com.mengding.app.data.Store.config.collectAsState().value.economy.points
    var look by remember { mutableStateOf<Look?>(null) }      // 底下的地名、右上「看全图」点了哪个
    // 目的地和去那儿的路线。正在带路就接着显示那一趟
    var goal by remember { mutableStateOf(Guide.goal) }
    var plan by remember { mutableStateOf(Guide.plan) }
    var lost by remember { mutableStateOf(false) }
    var follow by remember { mutableStateOf<MapNav.Goal?>(null) }     // 传送过去以后接着走到这里
    val from = Guide.at.takeIf { pet != null }?.let { p -> art?.nav?.spot(p.scene, p.x, p.y) }
    val going = goal != null && Guide.goal == goal
    LaunchedEffect(Unit) { if (Guide.goal == null) UnityHost.where() }
    LaunchedEffect(goal, art, from == null, going, if (going) Guide.plan else null) {
        lost = false
        val g = goal ?: return@LaunchedEffect run { plan = null }
        if (going) { plan = Guide.plan; return@LaunchedEffect }
        val nav = art?.nav ?: return@LaunchedEffect; val f = from ?: return@LaunchedEffect run { plan = null }
        plan = withContext(Dispatchers.Default) { nav.plan(f.first.id, f.second, g) }
        lost = plan == null
    }
    LaunchedEffect(Unit) {
        val ok = withContext(Dispatchers.IO) { runCatching { loadWorld(ctx) }.getOrNull() }
        if (ok == null) failed = true else art = ok
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        // 窗口占满整个屏幕。不设的话系统把窗口裁在状态栏和导航栏中间，里面却按整屏排，底下那排地名就被切掉了
        val root = androidx.compose.ui.platform.LocalView.current
        androidx.compose.runtime.SideEffect {
            (root.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window?.let { win ->
                val lp = win.attributes
                if (android.os.Build.VERSION.SDK_INT >= 30) lp.fitInsetsTypes = 0
                else lp.flags = lp.flags or android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                lp.layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                win.attributes = lp
            }
        }
        Box(Modifier.fillMaxSize().background(SEA)) {
            val a = art
            // 4.0.25：点能去的地标先弹确认（世界地图传送 3 萌点），确认后扣萌点再走；已经在那里就直接关地图
            if (a != null) MapCanvas(a, current, look, pin = from?.let { (m, p) -> m.pin(p.x, p.y).let { Offset(it.x, it.y) } }, pet = pet, goal = goal, plan = plan,
                walked = if (going) ((plan?.len ?: 0f) - Guide.left).coerceAtLeast(0f) else 0f, moving = going && Guide.auto,
                onGoal = { g -> confirm = null; if (g == null) hint = tr("这里走不过去") to System.nanoTime() else if (g != goal) goal = g }, onPick = { m -> if (m.isHere(current)) onDismiss() else confirm = m },
                onSoon = { hint = tr("「{0}」敬请期待～", it.name) to System.nanoTime() }, onSlot = { hint = tr("这里以后会有新地方～") to System.nanoTime() })
            else Text(if (failed) tr("地图加载失败，稍后再试") else tr("正在展开地图…"), Modifier.align(Alignment.Center), color = Color.White, fontSize = 15.sp)
            LaunchedEffect(confirm) { confirm?.let { com.mengding.app.unity.UnityHost.preloadScene(it.unityScene) } }
            confirm?.let { m ->
                val cost = com.mengding.app.logic.Travel.cost(m.unityScene)
                val enough = com.mengding.app.logic.Travel.canAfford(points, cost)
                Box(Modifier.fillMaxSize().background(Color(0x66000000)).clickable { confirm = null; follow = null }, contentAlignment = Alignment.Center) {
                    Column(Modifier.padding(24.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xF22A2233)).clickable(enabled = false) {}
                        .padding(horizontal = 22.dp, vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(tr("传送到「{0}」", m.name), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text(if (cost > 0) tr("世界地图传送要花 {0} 萌点（现在有 {1}）", cost, points) else tr("免费"), Modifier.padding(top = 6.dp),
                            color = if (enough) Color(0xFFDDE2F6) else Color(0xFFFFB4A8), fontSize = 13.sp)
                        if (cost > 0) Text(tr("走过去不花萌点"), Modifier.padding(top = 2.dp),
                            color = Color(0xFFB8BED6), fontSize = 11.sp)
                        Row(Modifier.padding(top = 14.dp)) {
                            Text(tr("再想想"), Modifier.clip(RoundedCornerShape(14.dp)).background(Color(0x33FFFFFF)).clickable { confirm = null; follow = null }
                                .padding(horizontal = 18.dp, vertical = 9.dp), color = Color.White, fontSize = 14.sp)
                            Box(Modifier.size(12.dp))
                            Text(if (enough) tr("传送") else tr("萌点不够"), Modifier.clip(RoundedCornerShape(14.dp))
                                .background(if (enough) Color(0xFFF6C542) else Color(0x33FFFFFF))
                                .clickable(enabled = enough) {
                                    val err = com.mengding.app.logic.Travel.pay(ctx, cost)
                                    confirm = null
                                    if (err != null) hint = err to System.nanoTime() else { follow?.let { Guide.start(it, now = false) } ?: Guide.stop(); onDismiss(); onGo(m.unityScene) }
                                }.padding(horizontal = 18.dp, vertical = 9.dp),
                                color = if (enough) Color(0xFF2A2233) else Color(0xFFB8BED6), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            // 顶栏：标题 + 关闭。4.0.25：横屏时右边有挖孔 / 手势区，按安全区留边，叉号不再被裁掉一半
            Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).padding(end = 8.dp)) {
                    Column(Modifier.clip(RoundedCornerShape(14.dp)).background(Color(0xCC2A2233)).padding(horizontal = 12.dp, vertical = 6.dp)) {
                        Text(tr("晨风岛"), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text(tr("点名字或路面，标出要去的地方"), color = Color(0xFFDDE2F6), fontSize = 11.sp)
                    }
                }
                if (from != null) Text(tr("找宠物"), Modifier.padding(end = 8.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xCC2A2233))
                    .clickable { look = Look(Look.PET, System.nanoTime()) }.padding(horizontal = 12.dp, vertical = 10.dp), color = Color.White, fontSize = 14.sp, maxLines = 1)
                if (art != null) Text(tr("看全图"), Modifier.padding(end = 10.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xCC2A2233))
                    .clickable { look = Look(null, System.nanoTime()) }.padding(horizontal = 14.dp, vertical = 10.dp), color = Color.White, fontSize = 14.sp, maxLines = 1)
                Box(Modifier.size(40.dp).clip(CircleShape).background(Color(0xCC2A2233)).clickable { onDismiss() }, contentAlignment = Alignment.Center) {
                    Text("✕", color = Color.White, fontSize = 18.sp)
                }
            }
            // 标了目的地：底下换成去那儿的卡片
            goal?.let { g ->
                // 在别的地方：走过去也行，传送过去再走也行；路上那几段（岔路口、枫林路……）没有传送的牌子
                val hop = art?.marks?.firstOrNull { it.unityScene == g.place && !it.isHere(current) }
                if (confirm == null) GoalCard(g, plan, pet != null, from != null, lost, going, Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing),
                    onStart = { Guide.start(g); onDismiss(); UnityHost.expand("more") },
                    onTeleport = if (hop == null) null else ({ follow = g; confirm = hop }),
                    onCancel = { if (going) Guide.stop(); goal = null })
            }
            // 底下一排地名：点了飞过去看，不传送
            if (confirm == null && goal == null) Column(Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing)) {
                // 开发版：打开过开发菜单，地名上面就多一排屋子，点哪间直接去哪间（不花萌点）；用户版没有
                if (com.mengding.app.BuildConfig.DEV_TOOLS) {
                    LaunchedEffect(Unit) { com.mengding.app.unity.DevScene.load(ctx) }
                    if (com.mengding.app.unity.DevScene.unlocked) DevRooms(current) { onDismiss(); onGo(it) }
                }
                art?.let { w -> PlaceChips(w.marks, w.font) { look = Look(it.id, System.nanoTime()) } }
            }
            // 提示条放最后画，不被底下的按钮盖住
            hint?.let { (text, _) ->
                Text(text, Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = if (com.mengding.app.BuildConfig.DEV_TOOLS) 124.dp else 76.dp).clip(RoundedCornerShape(20.dp))
                    .background(Color(0xE62A2233)).padding(horizontal = 16.dp, vertical = 9.dp), color = Color.White, fontSize = 14.sp)
            }
            MdToastHost()
        }
    }
}

/** 要看的地方：id 为空是看全图；at 让同一个地方点第二次也算数 */
internal data class Look(val id: String?, val at: Long) { companion object { const val PET = "@pet" } }

/** 标好目的地以后底下的卡片：多远、走多久；带它去 / 传送 / 取消 */
@Composable
internal fun GoalCard(goal: MapNav.Goal, plan: MapNav.Plan?, hasPet: Boolean, located: Boolean, lost: Boolean, going: Boolean, modifier: Modifier,
                      onStart: () -> Unit, onTeleport: (() -> Unit)?, onCancel: () -> Unit) {
    Column(modifier.fillMaxWidth().padding(12.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xF22A2233)).border(1.5.dp, GOLD, RoundedCornerShape(16.dp))
        .clickable(enabled = false) {}.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(if (goal.name.isEmpty()) tr("地图上的这一处") else tr(goal.name), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        val n = MapNav.minutes(plan?.len ?: 0f)
        Text(when {
            !hasPet -> tr("先去宠物部屋带一只宠物出门，才能走过去")
            lost -> tr("这里走不过去")
            plan == null -> if (located) tr("正在找路…") else tr("等场景出来就能找路")
            going -> tr("正在去的路上，还有 {0} 米", Guide.left.roundToInt())
            plan.len < 1.5f -> tr("它就在这里")
            n < 1 -> tr("{0} 米，跑过去不到 1 分钟", plan.len.roundToInt())
            else -> tr("{0} 米，跑过去大约 {1} 分钟", plan.len.roundToInt(), n)
        }, Modifier.padding(top = 4.dp), color = Color(0xFFDDE2F6), fontSize = 13.sp)
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!going && hasPet && !lost) CardButton(tr("带它去"), true, plan != null && plan.len >= 1.5f, onStart)
            if (onTeleport != null) CardButton(tr("传送"), false, true, onTeleport)
            CardButton(if (going) tr("停下") else tr("取消"), false, true, onCancel)
        }
    }
}

@Composable
private fun CardButton(text: String, main: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Text(text, Modifier.clip(RoundedCornerShape(14.dp)).background(if (main && enabled) Color(0xFFF6C542) else Color(0x33FFFFFF)).clickable(enabled = enabled, onClick = onClick)
        .padding(horizontal = 18.dp, vertical = 10.dp), color = if (main && enabled) Color(0xFF2A2233) else if (enabled) Color.White else Color(0xFFB8BED6),
        fontSize = 14.sp, fontWeight = if (main) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
}

@Composable
internal fun PlaceChips(marks: List<WorldLandmark>, font: FontFamily?, onLook: (WorldLandmark) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        marks.forEach { m ->
            Text(m.name, Modifier.border(2.dp, if (m.playable) GOLD else Color(0xFFA08A80), RoundedCornerShape(5.dp)).background(if (m.playable) PLATE else PAPER, RoundedCornerShape(5.dp))
                .clickable { onLook(m) }.padding(horizontal = 12.dp, vertical = 10.dp),
                color = if (m.playable) Color(0xFFFFF6E0) else Color(0xFF4A3C4A), fontSize = 15.sp, fontFamily = font, maxLines = 1)
        }
    }
}

/** 开发菜单的一部分：宠物部屋和 29 间屋子排成一行，左右滑 */
@Composable
internal fun DevRooms(current: String, modifier: Modifier = Modifier, onGo: (String) -> Unit) {
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        com.mengding.app.logic.Places.ALL.values.filter { !it.outdoor }.forEach { p ->
            val here = p.id == current
            Text(p.title, Modifier.clip(RoundedCornerShape(14.dp)).background(if (here) Color(0xFFF6C542) else Color(0xCC2A2233))
                .clickable(enabled = !here) { onGo(p.id) }.padding(horizontal = 14.dp, vertical = 9.dp),
                color = if (here) Color(0xFF2A2233) else Color.White, fontSize = 13.sp, maxLines = 1)
        }
    }
}

@Composable
private fun MapCanvas(art: WorldArt, current: String, look: Look?, pin: Offset?, pet: String?, goal: MapNav.Goal?, plan: MapNav.Plan?, walked: Float, moving: Boolean,
                      onGoal: (MapNav.Goal?) -> Unit, onPick: (WorldLandmark) -> Unit, onSoon: (WorldLandmark) -> Unit, onSlot: () -> Unit) {
    val mapSize = art.size
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    var view by remember { mutableStateOf<MapView?>(null) }
    val density = LocalDensity.current
    val here = art.marks.firstOrNull { it.isHere(current) } ?: art.marks.firstOrNull { it.playable }
    val bottom = with(density) { 60.dp.toPx() }        // 底下那排地名
    val fly = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    fun near() = MapView.nearScale(density.density, viewSize, mapSize)
    fun fill() = max(viewSize.width / mapSize.width.toFloat(), viewSize.height / mapSize.height.toFloat())
    fun focus(m: WorldLandmark) = MapView.at(viewSize, mapSize, Offset(m.viewX, m.viewY), MapNames.openScale(viewSize.width, m.viewSpan, near(), fill()), bottom)
    fun zoomed(p: Offset, pan: Offset, zoom: Float) {
        scope.launch { fly.stop() }
        view = view?.transform(p, pan, zoom, MapView.wholeScale(viewSize, mapSize, bottom), max(near(), density.density * 5f), viewSize, mapSize, bottom)
    }
    suspend fun flyTo(to: MapView) {
        val from = view ?: return
        fly.snapTo(0f)
        fly.animateTo(1f, tween(750, easing = FastOutSlowInEasing)) { view = MapView.between(from, to, value, viewSize, mapSize, bottom) }
    }
    // 路线算好了：退到整条路都看得见，底下给卡片留地方
    LaunchedEffect(plan?.line?.lastOrNull()) {
        val l = plan?.line ?: return@LaunchedEffect; if (view == null || l.isEmpty()) return@LaunchedEffect
        val x0 = l.minOf { it.u }; val x1 = l.maxOf { it.u }; val y0 = l.minOf { it.v }; val y1 = l.maxOf { it.v }; val d = density.density
        val s = min((viewSize.width - 90 * d) / (x1 - x0 + 20), (viewSize.height - 340 * d).coerceAtLeast(120 * d) / (y1 - y0 + 40)).coerceIn(MapView.wholeScale(viewSize, mapSize, bottom), 3 * d)
        flyTo(MapView.at(viewSize, mapSize, Offset((x0 + x1) / 2, (y0 + y1) / 2 + 30 * d / s), s, bottom))
    }
    LaunchedEffect(look) {
        flyTo(when (val id = (look ?: return@LaunchedEffect).id) {
            Look.PET -> pin?.let { MapView.at(viewSize, mapSize, it, max(near(), (density.density * 2.4f).roundToInt().toFloat()), bottom) } ?: return@LaunchedEffect
            null -> MapView.at(viewSize, mapSize, Offset(mapSize.width / 2f, mapSize.height / 2f), MapView.wholeScale(viewSize, mapSize, bottom), bottom)
            else -> focus(art.marks.first { it.id == id })
        })
    }
    // 建筑名字：每帧现摆，点哪个字、哪个小点记在 taps 里
    val ruler = rememberTextMeasurer(64)
    val nameStyle = appText(TextStyle(fontSize = 14.sp, fontFamily = art.font))
    val titleStyle = appText(TextStyle(fontSize = 16.sp, fontFamily = art.font))
    val words = remember(art, density, nameStyle) {
        art.places.map { ruler.measure(it.name, nameStyle, maxLines = 1, softWrap = false) }
    }
    val pinned = pin != null
    val titles = remember(art, density, current, titleStyle, pinned) {
        art.marks.map { m -> ruler.measure(if (m.isHere(current) && !pinned) tr("{0} · 你在这里", m.name) else m.name, titleStyle, maxLines = 1, softWrap = false).size }
    }
    val taps = remember { mutableListOf<Pair<MapNames.Box, MapPlace>>() }
    fun close(v: MapView) = v.scale >= MapNames.SHOW_DP * density.density
    val heads = ImageBitmap.imageResource(R.drawable.pet_heads)
    val headAt = remember(pet) { Catalog.all.indexOfFirst { it.key == pet }.coerceAtLeast(0) }
    val beat by androidx.compose.runtime.produceState(0) { while (true) { kotlinx.coroutines.delay(320); value++ } }
    val picked by androidx.compose.runtime.rememberUpdatedState(onGoal)
    Box(Modifier.fillMaxSize().clipToBounds().onSizeChanged { sz ->
        val old = view
        val mid = old?.toMap(Offset(viewSize.width / 2f, viewSize.height / 2f))
        viewSize = sz
        view = if (old == null || mid == null) here?.let { focus(it) } ?: MapView.at(sz, mapSize, Offset(mapSize.width / 2f, mapSize.height / 2f), near(), bottom)
            else MapView.at(sz, mapSize, mid, max(old.scale, MapView.wholeScale(sz, mapSize, bottom)), bottom)       // 转屏：还看着原来的地方
    }.pointerInput(art) {
        detectTransformGestures { centroid, pan, zoom, _ -> zoomed(centroid, pan, zoom) }
    }.pointerInput(art) {
        detectTapGestures(onDoubleTap = { zoomed(it, Offset.Zero, 2f) }) { p ->
            val v = view ?: return@detectTapGestures
            val r = with(density) { 30.dp.toPx() }
            // 点名字：标成目的地；没有路线数据就还是飞近看
            if (close(v)) taps.firstOrNull { it.first.has(p.x, p.y) }?.let { (_, place) ->
                art.nav?.goal(place.area, place.key)?.let { picked(it); return@detectTapGestures }
                scope.launch { flyTo(MapView.at(viewSize, mapSize, Offset(place.x, place.y - place.h / 2), max(v.scale, max(near(), (density.density * 3f).roundToInt().toFloat())), bottom)) }
                return@detectTapGestures
            }
            val m = MapView.hit(if (close(v)) art.marks.map { it.copy(labelY = it.nearLabelY) } else art.marks, v, p, r, house = !close(v) || art.nav == null)
            if (m == null) {
                if (art.slots.any { (v.toScreen(it) - p).getDistance() <= r }) onSlot()
                else if (close(v) && art.nav != null) v.toMap(p).let { q ->
                    // 大场景照着地图搭的，点哪儿就去哪儿；珊瑚港、金沙原对不上，算成最近的有名字的地方
                    picked(art.nav.tapped(q.x, q.y) ?: art.nav.maps.flatMap { it.dest }.minByOrNull { hypot(it.u - q.x, it.v - q.y) }?.takeIf { hypot(it.u - q.x, it.v - q.y) < 36 })
                }
            }
            else if (m.playable && m.unityScene.isNotEmpty()) onPick(m) else onSoon(m)
        }
    }) {
        Canvas(Modifier.fillMaxSize()) {
            val v = view ?: return@Canvas
            val w = (mapSize.width * v.scale).roundToInt(); val h = (mapSize.height * v.scale).roundToInt()
            drawImage(if (v.scale < .7f) art.half else art.image, dstOffset = IntOffset(v.offset.x.roundToInt(), v.offset.y.roundToInt()), dstSize = IntSize(w, h),
                filterQuality = if (v.scale >= 2f) FilterQuality.None else FilterQuality.Medium)       // 放大时像素边要整齐，缩小时要平滑
            taps.clear()
            plan?.let { drawRoute(it.line, v, walked) }
            if (close(v)) {
                val plates = art.marks.mapIndexed { i, m ->
                    val c = v.toScreen(Offset(m.labelX, m.nearLabelY)); val pw = titles[i].width + 22.dp.toPx(); val top = c.y + 5.dp.toPx()
                    val left = MapView.plateLeft(c.x, pw.roundToInt(), viewSize.width, 8.dp.toPx())
                    MapNames.Box(left, top, left + pw, top + titles[i].height + 14.dp.toPx())
                }
                val u = 1.dp.toPx()
                val busy = listOfNotNull(pin?.let { v.toScreen(it) }?.let { MapNames.Box(it.x - 24 * u, it.y - 58 * u, it.x + 24 * u, it.y + 3 * u) },
                    goal?.let { v.toScreen(Offset(it.u, it.v)) }?.let { MapNames.Box(it.x - 5 * u, it.y - 46 * u, it.x + 28 * u, it.y + 2 * u) })
                drawNames(art.places, words, v, plates + busy, taps)
            }
        }
        // 名牌：大小不跟着地图缩放；整张图都在屏幕里时小一号，免得挤在一起
        // 还没算好看哪里（第一帧）就先不放，不然会在错的地方闪一下
        val placed = view != null
        val small = (view?.scale ?: 1f) < .22f * density.density
        val far = (view?.scale ?: 1f) < .6f * density.density
        if (placed) art.marks.forEach { m ->
            val on = m.isHere(current)
            // 看得远时地方挨得近，只写地名，用金色底表示你在这里
            Text(if (on && !far && !pinned) tr("{0} · 你在这里", m.name) else m.name,
                Modifier.layout { it, _ ->
                    val p = it.measure(Constraints())
                    val c = (view ?: MapView(1f, Offset.Zero)).let { it.toScreen(Offset(m.labelX, if (close(it)) m.nearLabelY else m.labelY)) }
                    layout(0, 0) { p.place(MapView.plateLeft(c.x, p.width, viewSize.width, 8.dp.toPx()).roundToInt(), c.y.roundToInt() + 5.dp.roundToPx()) }
                }.background(Color(0xFF2C2436)).padding(1.5.dp).background(if (m.playable) GOLD else Color(0xFF96807A)).padding(1.5.dp)
                    .background(if (on) GOLD else if (m.playable) PLATE else PAPER).padding(horizontal = if (small) 4.dp else 8.dp, vertical = if (small) 1.dp else 4.dp),
                color = if (on) Color(0xFF2A2233) else if (m.playable) Color(0xFFFFF6E0) else Color(0xFF4A3C4A),
                fontSize = if (!small) 16.sp else if (m.name.length > 8) 10.sp else 11.sp, fontFamily = art.font, maxLines = 1, softWrap = false)
        }
        // 旗子和头像小标画在名牌上面
        if (goal != null || pin != null) Canvas(Modifier.fillMaxSize()) {
            val v = view ?: return@Canvas
            goal?.let { drawFlag(v.toScreen(Offset(it.u, it.v)), beat) }
            pin?.let { drawHead(v.toScreen(it), heads, headAt, if (moving) beat % 2 * 3 else if (beat % 4 < 2) 0 else 1) }
        }
    }
}

private val INK = Color(0xFF2C2436)

/** 像素画：u = 一个像素点多大，x、y、w、h 都按点数 */
private fun DrawScope.dab(o: Offset, u: Float, c: Color, x: Int, y: Int, w: Int, h: Int) = drawRect(c, Offset(o.x + x * u, o.y + y * u), Size(w * u, h * u))
private fun DrawScope.dot() = (1.25f * density).roundToInt().coerceAtLeast(1).toFloat()
private fun DrawScope.shade(o: Offset, rx: Float, ry: Float) = drawOval(Color(0x591E1E32), Offset(o.x - rx, o.y - ry), Size(rx * 2, ry * 2))

/** 宠物头像小标：奶白的牌子，金边，下面一个小尖角指着它站的地方；up = 跳起来几个点 */
private fun DrawScope.drawHead(at: Offset, heads: ImageBitmap, index: Int, up: Int) {
    val u = dot(); var o = Offset(at.x.roundToInt().toFloat(), at.y.roundToInt().toFloat())
    shade(o, 9 * u, 3.5f * u); o = o.copy(y = o.y - up * u)
    dab(o, u, INK, -19, -44, 38, 36); dab(o, u, INK, -20, -42, 40, 32); dab(o, u, INK, -6, -8, 12, 3); dab(o, u, INK, -4, -5, 8, 3); dab(o, u, INK, -2, -2, 4, 2)
    dab(o, u, GOLD, -18, -42, 36, 32); dab(o, u, GOLD, -17, -43, 34, 34); dab(o, u, GOLD, -4, -9, 8, 3); dab(o, u, GOLD, -2, -6, 4, 3)
    dab(o, u, Color(0xFFFFF6E0), -16, -40, 32, 28); dab(o, u, Color(0xFFFFE9C0), -16, -16, 32, 4)
    val s = (36 * u).roundToInt()
    drawImage(heads, IntOffset(index * 40, 0), IntSize(40, 40), IntOffset((o.x - 18 * u).roundToInt(), (o.y - 12 * u).roundToInt() - s), IntSize(s, s), filterQuality = FilterQuality.None)
}

/** 目的地的小旗 */
private fun DrawScope.drawFlag(at: Offset, beat: Int) {
    val u = dot(); val o = Offset(at.x.roundToInt().toFloat(), at.y.roundToInt().toFloat()); val w = if (beat % 4 in 1..2) 1 else 0
    shade(o, 6 * u, 2.5f * u)
    dab(o, u, INK, -2, -33, 4, 34); dab(o, u, Color(0xFFF4E3C0), -1, -32, 2, 32); dab(o, u, INK, 1, -32, 18, 14); dab(o, u, INK, 19, -31 + w, 3, 10)
    dab(o, u, Color(0xFFE4574F), 2, -31, 17, 12); dab(o, u, Color(0xFFFF8F7C), 2, -31, 17, 3); dab(o, u, Color(0xFFE4574F), 19, -29 + w, 2, 7)
    dab(o, u, Color(0xFFFFF6E0), 7, -28, 5, 5); dab(o, u, Color(0xFFFFF6E0), 6, -27, 7, 3); dab(o, u, INK, -3, -36, 6, 4); dab(o, u, GOLD, -2, -35, 4, 2)
}

/** 路线：沿路一颗颗小方点，过光圈那一段是浅蓝的，走过的变淡 */
private fun DrawScope.drawRoute(line: List<MapNav.Dot>, v: MapView, walked: Float) {
    val gap = 9.dp.toPx(); val r = 2.4.dp.toPx().roundToInt().coerceAtLeast(2).toFloat(); val edge = 1.3.dp.toPx().roundToInt().coerceAtLeast(1).toFloat()
    for (pass in 0..1) {
        var next = gap / 2; val e = if (pass == 0) r + edge else r
        for (i in 1 until line.size) {
            val a = v.toScreen(Offset(line[i - 1].u, line[i - 1].v)); val b = v.toScreen(Offset(line[i].u, line[i].v)); val len = (b - a).getDistance()
            while (next <= len) {
                val k = next / len; val p = a + (b - a) * k; next += gap
                if (p.x < -9 || p.y < -9 || p.x > size.width + 9 || p.y > size.height + 9) continue
                val old = line[i - 1].d + (line[i].d - line[i - 1].d) * k < walked
                val c = if (pass == 0) (if (old) Color(0x402C2436) else INK) else if (old) Color(0x73FFF6E0) else if (line[i].hop) Color(0xFF9AD8F0) else Color(0xFFFFD76A)
                drawRect(c, Offset(p.x.roundToInt() - e, p.y.roundToInt() - e), Size(e * 2, e * 2))
            }
            next -= len
        }
    }
}

/** 画建筑名字：描了深色边的字，不加框；房子是米白字，一片田、广场是浅绿字；挤不下的画小金点 */
private fun DrawScope.drawNames(places: List<MapPlace>, words: List<TextLayoutResult>, v: MapView, plates: List<MapNames.Box>, taps: MutableList<Pair<MapNames.Box, MapPlace>>) {
    val u = 1.dp.toPx(); val px = u.roundToInt().coerceAtLeast(1).toFloat()
    val seen = places.indices.filter { i -> v.toScreen(Offset(places[i].x, places[i].y)).let { it.x > -60 * u && it.x < size.width + 60 * u && it.y > -40 * u && it.y < size.height + 70 * u } }
    val at = seen.map { v.toScreen(Offset(places[it].x, places[it].y)) }
    val spots = MapNames.layout(seen.mapIndexed { k, i ->
        val p = places[i]; val t = words[i].size
        MapNames.Item(at[k].x, at[k].y, t.width + 4 * u, t.height.toFloat(), p.building, p.w * v.scale, p.h * v.scale, p.w > 19)
    }, size.width, 2 * u, plates.map { it.grow(3 * u) })
    val boxes = spots.filterNotNull() + plates
    seen.forEachIndexed { k, i ->
        if (spots[k] != null || !MapNames.dotVisible(at[k].x, at[k].y, boxes)) return@forEachIndexed
        val c = Offset(at[k].x.roundToInt().toFloat(), at[k].y.roundToInt().toFloat())
        drawRect(INK, c - Offset(4 * px, 4 * px), Size(8 * px, 8 * px)); drawRect(GOLD, c - Offset(3 * px, 3 * px), Size(6 * px, 6 * px))
        taps += MapNames.Box(c.x, c.y, c.x, c.y).grow(16 * u) to places[i]
    }
    seen.forEachIndexed { k, i ->
        val b = spots[k] ?: return@forEachIndexed
        val t = words[i]; val o = Offset((b.l + 2 * u).roundToInt().toFloat(), b.t.roundToInt().toFloat())
        drawText(t, INK, o, drawStyle = Stroke(2.2f * u, miter = 2f, join = StrokeJoin.Miter))
        drawText(t, INK.copy(alpha = .55f), o + Offset(u, 1.6f * u), drawStyle = Fill)
        drawText(t, if (places[i].building) Color(0xFFFFF6E0) else Color(0xFFD6EEBC), o, drawStyle = Fill)
        taps.add(0, b.grow(4 * u) to places[i])
    }
}
