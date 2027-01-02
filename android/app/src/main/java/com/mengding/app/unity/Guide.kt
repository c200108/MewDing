package com.mengding.app.unity

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mengding.app.logic.MapNav
import com.mengding.app.logic.Places
import com.mengding.app.logic.tr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * 带路（1.4.3）：世界地图上标好目的地以后，一张图一张图地把路线发给场景，宠物自己走过去，地上有爪印。
 * 你点了别处、推了摇杆，就换成你来走，爪印还在；走进光圈换了场景，从新场景里宠物站的地方接着算。
 * 路怎么走在 logic/MapNav.kt，场景那边在 unity 的 RikaTownGuide.cs。
 */
object Guide {
    /** 带出门的宠物在哪（场景编号、场景里的坐标）；没带宠物、场景还没好是 null */
    data class At(val scene: String, val x: Float, val y: Float)
    var at by mutableStateOf<At?>(null)
        private set
    /** 场景回过几次「宠物在哪」：开地图时等这个变 */
    @Volatile var told = 0
        private set
    /** 正要去哪，没在带路是 null */
    var goal by mutableStateOf<MapNav.Goal?>(null)
        private set
    /** 全程的路线，从出发（或者刚进这张图）的地方算起 */
    var plan by mutableStateOf<MapNav.Plan?>(null)
        private set
    /** 还剩几米（算上后面几张图） */
    var left by mutableStateOf(0f)
        private set
    /** 往哪边走：度，右 0、上 90 */
    var angle by mutableStateOf(90f)
        private set
    /** 宠物自己走；false = 你来走 */
    var auto by mutableStateOf(true)
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null
    private var id = ""; private var later = 0f; private var asking = false
    @Volatile private var data: MapNav? = null

    /** 读路线数据，几十毫秒，别在主线程调 */
    @Synchronized fun load(ctx: Context): MapNav = data ?: MapNav.read(ctx.assets.open("hd2d/nav.bin").use { it.readBytes() }).also { data = it }

    /** 带它去。here = 现在算不出它在哪（正要传送过去）就等到了新场景再算 */
    fun start(to: MapNav.Goal, now: Boolean = true) {
        job?.cancel(); goal = to; auto = true; plan = null; left = 0f
        asking = false; if (now) depart()      // 传送的等新场景好了 [onReady] 再问，免得拿旧场景的位置算
    }
    /** 接着自己走。不带编号：同一个编号场景只认一次 */
    fun resume() { if (goal != null) { auto = true; UnityHost.guide("", null, "", "go") } }
    fun stop() {
        if (goal == null) return
        job?.cancel(); goal = null; plan = null; asking = false; id = ""
        UnityHost.guideOff()
    }

    private fun depart() {
        val to = goal ?: return; val p = at ?: return ask()
        job?.cancel()
        job = scope.launch {
            val nav = withContext(Dispatchers.IO) { runCatching { load(com.mengding.app.MengDingApp.app) }.getOrNull() }
            val route = nav?.spot(p.scene, p.x, p.y)?.let { (a, from) -> withContext(Dispatchers.Default) { nav.plan(a.id, from, to) } }
            if (route == null) { stop(); UnityHost.notice(tr("这里走不过去")); return@launch }
            plan = route; left = route.len
            val leg = route.legs.first(); id = UnityHost.nextId("guide"); later = route.len - leg.path.len
            when {
                // 在屋子里：先出门，场景自己找得到门
                Places.isRoom(p.scene) -> { later = route.len; UnityHost.guide(id, null, Places.region(p.scene), if (auto) "go" else "hand") }
                leg.gate.isEmpty() && leg.path.len < 1.5f -> arrived()
                else -> UnityHost.guide(id, leg.path.pts, leg.gate, if (auto) "go" else "hand")
            }
        }
    }
    /** 问场景宠物在哪；场景刚出来宠物可能还没站好，慢的手机还要卡一阵才回话，多问几次（最多半分多钟） */
    private fun ask() {
        asking = true; job?.cancel()
        job = scope.launch { repeat(40) { UnityHost.where(); delay(if (it < 8) 500 else 1000); if (!asking) return@launch }; stop() }
    }
    private fun arrived() {
        val g = goal ?: return
        UnityHost.notice(if (g.name.isEmpty()) tr("到了") else tr("到{0}了", tr(g.name)))
        goal = null; plan = null; id = ""; UnityHost.guideOff()
    }

    // ---------- 场景发回来的 ----------

    /** 场景好了（刚打开、换了场景、重新读了一遍） */
    internal fun onReady() { at = null; if (goal != null) ask() else UnityHost.where() }
    internal fun onAt(e: JSONObject) {
        if (e.optInt("on") != 1) { at = null; told++; return }
        move(e); told++; if (asking) { asking = false; depart() }
    }
    internal fun onGuide(e: JSONObject) {
        if (e.optString("id") != id || goal == null) return
        move(e)
        when (e.optString("state")) {
            "done" -> arrived()
            "lost" -> { stop(); UnityHost.notice(tr("这条路走不通，先停下了")) }
            else -> { auto = e.optString("state") != "hand"; left = later + e.optDouble("m", .0).toFloat(); angle = e.optDouble("a", 90.0).toFloat() }
        }
    }
    private fun move(e: JSONObject) { at = At(e.optString("scene"), e.optDouble("x", .0).toFloat(), e.optDouble("y", .0).toFloat()) }
}
