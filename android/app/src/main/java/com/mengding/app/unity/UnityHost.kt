package com.mengding.app.unity

import com.mengding.app.logic.tr

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asImageBitmap
import com.mengding.app.data.Store
import com.mengding.app.logic.Places
import com.unity3d.player.IUnityPlayerLifecycleEvents
import com.unity3d.player.UnityPlayer
import com.unity3d.player.UnityPlayerForActivityOrService
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onSubscription
import org.json.JSONArray
import org.json.JSONObject

/**
 * 首页 3D 小屋（Unity as a Library）。
 *
 * Unity 运行时一个进程只能起一次，销毁就会结束进程，所以这里全程只建一个播放器，
 * 用 Application Context 创建（MainActivity 重建、退出再进都不受影响），首页显示时挂上、离开时摘下并暂停。
 * 首页特殊场景只有 HD-2D 一种风格（4.0.13 删了微体素）。
 *
 * Kotlin 管数据，Unity 管场景。两边只传 JSON，协议见 unity/Assets/Scripts/AndroidBridge.cs：
 *   发过去：pet / stats / env / feed / drink / wardrobe_open / wardrobe_close / goto / coins / spin / sleep / pet_tap / say / expand / collapse / goto_scene / travel_go / portal_denied
 *   钓鱼：发 fish_bite / fish_result / fish_stop，收 fish_norod / fish_cast / fish_pull / fish_stop（ui/FishingUi.kt）
 *   农场：发 farm / farm_goto / farm_focus / farm_act，收 farm_tap
 *   收回来：ready / ack / done / petted / prop_tap / wardrobe_opened / woken / expanded / collapsed / coins_landed / scene_change / travel_begin / portal_request …
 * 带操作编号（id）的指令 Unity 只演一次；扣金币、记打卡都在 Kotlin 这边先做完，所以重发也不会重复扣。
 */
object UnityHost {
    private const val TAG = "MengDingUnity"
    private const val BRIDGE = "AndroidBridge"

    private var player: UnityPlayerForActivityOrService? = null
    private val main = Handler(Looper.getMainLooper())
    private var visibleCount = 0
    private var activityResumed = false
    private var lastPet: String? = null
    private var lastStats: String? = null
    private var lastEnv: String? = null
    private var seq = 0L

    /** Unity 场景已经起来、能收指令了 */
    var ready by mutableStateOf(false)
        private set

    /** Unity 报告场景数据读不出来：首页这次先用 2D 动态场景 */
    var sceneBroken by mutableStateOf(false)
        private set

    /** 现在在宠物部屋场景里（顶上的标题、相框铭牌跟着变） */
    var inPetRoom by mutableStateOf(false)
    /** 当前 HD-2D 场景 id（都有哪些见 logic/Places）：铭牌、世界地图的「你在这里」跟着变 */
    var scene by mutableStateOf("RikaTown")
        private set

    private fun applyScene(id: String) { if (id.isNotEmpty()) { scene = id; inPetRoom = id == "PetRoom" } }

    /** 场景显示名 */
    fun sceneTitle(id: String = scene): String = Places.title(id)


    // ---------- 4.0.24 小地图 ----------
    /** Unity 拍的整张场景缩略图（scene = 哪个场景拍的；marks = 去别的大地图的光圈 g（1.4.3 起没有了）/ 房门口的光圈 p / 主要建筑 b 的 uv，0~1、左下原点） */
    data class MiniMap(val scene: String, val image: androidx.compose.ui.graphics.ImageBitmap, val w: Int, val h: Int, val marks: List<Triple<Float, Float, String>>)
    var miniMap by mutableStateOf<MiniMap?>(null)
        private set
    /** 跟头顶位置一起报上来的：[宠物 u, v, 镜头框 4 个角 u, v]；宠物没出门时 u = v = -1 */
    var miniMapState by mutableStateOf<FloatArray?>(null)
        private set
    private var miniMapOn = false
    /** 设置「显示小地图」开 / 关：告诉 Unity 拍图 / 停报位置；Unity 每次场景起来（ready）再发一遍 */
    fun setMiniMap(on: Boolean) {
        if (on == miniMapOn) return
        miniMapOn = on
        if (!on) { miniMap = null; miniMapState = null; look = null; shots.clear() }
        send(op("minimap").put("text", if (on) "on" else "off"))
    }

    /** 镜头正看着别处（在小地图上点的）：附近那间屋子的场景编号，附近没有是空字符串；null = 镜头在宠物身上 */
    var look by mutableStateOf<String?>(null)
        private set
    /** 小地图上点了一处（uv 0~1、左下原点）：镜头过去看，宠物不动 */
    fun lookAt(u: Float, v: Float) { if (ready && trip == null) { look = look ?: ""; send(op("look").put("x", u.toDouble()).put("y", v.toDouble())) } }
    /** 镜头回到宠物身上 */
    fun lookBack() { look = null; send(op("look").put("text", "off")) }

    private fun onMiniMap(evt: JSONObject) {
        val bytes = runCatching { android.util.Base64.decode(evt.optString("png"), android.util.Base64.DEFAULT) }.getOrNull() ?: return
        val bmp = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return
        val arr = evt.optJSONArray("marks") ?: JSONArray()
        val marks = (0 until arr.length()).mapNotNull { i ->
            arr.optJSONArray(i)?.takeIf { it.length() >= 3 }?.let { Triple(it.optDouble(0).toFloat(), it.optDouble(1).toFloat(), it.optString(2)) }
        }
        val mm = MiniMap(evt.optString("scene"), bmp.asImageBitmapCompat(), bmp.width, bmp.height, marks)
        shots[mm.scene] = mm; while (shots.size > 4) shots.remove(shots.keys.first())
        if (mm.scene == placed || trip != null) miniMap = mm
    }
    /** 拍过的小地图留几张：大场景里走来走去，走回去马上就有 */
    private val shots = LinkedHashMap<String, MiniMap>()
    private var placed = ""
    /** 1.4.3 大场景里走到了别的地方：没有换场景，铭牌、小地图、拾取跟着换 */
    private fun onPlace(id: String) {
        placed = id; if (trip == null) applyScene(id)
        look = null; miniMap = if (miniMapOn) shots[id] else null
    }

    private fun android.graphics.Bitmap.asImageBitmapCompat() = asImageBitmap()
    /** 世界地图上点了能去的地标（萌点已经扣过）：让 Unity 换场景。Unity 动身时回 travel_begin，换场景的画面从那时开始 */
    fun gotoScene(id: String) = send(op("goto_scene").put("text", id))
    /** 世界地图上弹出传送确认时先让 Unity 在后台读目标 3D 场景（第一次去时能省 3 秒左右） */
    fun preloadScene(id: String) = send(op("preload").put("text", id))

    /**
     * 正在换场景：画面在 ui/TravelOverlay。door = 进屋或出屋（快一点）；head = 动身时宠物头顶在哪（没带宠物是 null）；
     * arrivedAt = 新场景第一帧画好的时间，0 = 还没好
     */
    data class Trip(val target: String, val title: String, val door: Boolean, val head: Head?, val startedAt: Long, val arrivedAt: Long = 0L)
    var trip by mutableStateOf<Trip?>(null)
        private set
    /** 传送相关的一句提示（萌点不够等），首页弹一下 */
    var travelNotice by mutableStateOf<Pair<String, Long>?>(null)
        private set

    private fun beginTrip(id: String, head: Head?) {
        if (id.isEmpty()) return
        val t = Trip(id, sceneTitle(id), door = Places.isRoom(id) || Places.isRoom(scene), head = head, startedAt = android.os.SystemClock.uptimeMillis())
        trip = t
        // 兜底：Unity 一直没报到也别把画面一直盖着（Unity 那边读场景最多等 20 秒，等显卡画完最多 12 秒）
        main.postDelayed({ if (trip?.startedAt == t.startedAt) trip = null }, 35_000)
    }

    private fun arriveTrip() {
        val t = trip ?: return
        if (t.arrivedAt == 0L) trip = t.copy(arrivedAt = android.os.SystemClock.uptimeMillis())
    }

    /** 新地方整个露出来了，由界面调用（startedAt 对不上说明又动身去了别处，不动它） */
    fun clearTrip(startedAt: Long) { if (trip?.startedAt == startedAt) trip = null }

    /** 画面已经定住：Unity 可以卸旧场景了（它最多等半秒） */
    fun travelGo() = send(op("travel_go"))

    /** 把 Unity 现在的画面原样拍下来，换场景时定在屏幕上；拍不到返回 null */
    suspend fun freeze(waitMs: Long = 200): android.graphics.Bitmap? = grab(waitMs)

    /** 取一张很小的样（系统会缩好），看画面出来没有；画面还没送到是 NOT_YET，手机取不了样是 null */
    suspend fun sample(): IntArray? = grab(500, 24).let { b -> if (b == null) (if (grabBroken) null else SceneStart.NOT_YET) else IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height); b.recycle() } }

    /** 上一次没拍到，是手机拍不了（不是画面还没来、也不是等超时） */
    private var grabBroken = false

    /** side = 0 按原大小拍 */
    private suspend fun grab(waitMs: Long, side: Int = 0): android.graphics.Bitmap? = kotlinx.coroutines.withTimeoutOrNull(waitMs) {
        kotlinx.coroutines.suspendCancellableCoroutine { k ->
            grabBroken = false
            fun done(b: android.graphics.Bitmap?) { if (k.isActive) k.resumeWith(Result.success(b)) }
            val sv = player?.frameLayout?.let(::surface)
            if (sv == null || sv.width <= 0 || sv.height <= 0 || !sv.holder.surface.isValid) { done(null); return@suspendCancellableCoroutine }
            runCatching {
                val bmp = android.graphics.Bitmap.createBitmap(if (side > 0) side else sv.width, if (side > 0) side else sv.height, android.graphics.Bitmap.Config.ARGB_8888)
                android.view.PixelCopy.request(sv, bmp, { r ->
                    bmp.setHasAlpha(false)   // Unity 画面里的透明度没有意义，当成不透明的画
                    grabBroken = r != android.view.PixelCopy.SUCCESS && r != android.view.PixelCopy.ERROR_SOURCE_NO_DATA && r != android.view.PixelCopy.ERROR_TIMEOUT
                    done(if (r == android.view.PixelCopy.SUCCESS) bmp else null)
                }, main)
            }.onFailure { grabBroken = true; done(null) }
        }
    }

    /** 拍照：先让镜头推到宠物跟前，停稳了再拍，拍完放开。镜头没回话也照拍 */
    suspend fun photo(): android.graphics.Bitmap? = try {
        photoAt = null
        photoAt = kotlinx.coroutines.withTimeoutOrNull(1800) {
            events.onSubscription { send(op("photo").put("text", "on")) }.first { it.optString("evt") == "photo_ready" }
        }?.let { com.mengding.app.logic.Coord.parse(it.optString("text")) }
        kotlinx.coroutines.delay(60)       // 等最后一帧送到屏幕上
        freeze(1500)
    } finally { send(op("photo").put("text", "off")) }

    /** 上一张照片拍的时候宠物在哪；没带宠物、问不到是 null */
    var photoAt: com.mengding.app.logic.Coord? = null
        private set

    /** Unity 的画面在容器里第几层不一定，往里找 */
    private fun surface(v: android.view.View): android.view.SurfaceView? = when (v) {
        is android.view.SurfaceView -> v
        is ViewGroup -> (0 until v.childCount).firstNotNullOfOrNull { surface(v.getChildAt(it)) }
        else -> null
    }

    /** 场景要求打开世界地图的次数（每次 +1，首页看到变化就打开） */
    var worldMapRequests by mutableStateOf(0)
        private set

    /** 全场景展开中（首页把 3D 视口铺满全屏） */
    var expanded by mutableStateOf(false)
        private set

    /** HD-2D 小镇报上来的头顶位置（Unity 画面里归一化的 x、y，h = 身高占画面高的比例，right = 朝右）。App 照着它画气泡 */
    data class Head(val x: Float, val y: Float, val h: Float, val right: Boolean)
    var petHead by mutableStateOf<Head?>(null)
        private set
    /** 正在说话的小镇居民（没在说话时为 null） */
    var resHead by mutableStateOf<Head?>(null)
        private set
    /** 小镇居民说的话（文字, 时间） */
    var resSay by mutableStateOf<Pair<String, Long>?>(null)
        private set

    private fun head(a: JSONArray?): Head? = a?.takeIf { it.length() >= 4 }?.let {
        Head(it.optDouble(0).toFloat(), it.optDouble(1).toFloat(), it.optDouble(2).toFloat(), it.optInt(3) == 1)
    }

    private val _events = MutableSharedFlow<JSONObject>(extraBufferCapacity = 32)
    /** Unity 发回来的事件（JSON，字段 evt 是事件名） */
    val events: SharedFlow<JSONObject> = _events

    /** 只打包了 64 位 ARM 和 x86_64 的 Unity 运行库；其他架构的手机退回原来的 2D 动态场景 */
    val supported: Boolean = Build.SUPPORTED_ABIS.any { it == "arm64-v8a" || it == "x86_64" }

    /** Unity 场景风格：只剩 HD-2D（保留这个名字给老调用方） */
    const val launchStyle: String = "hd2d"

    /** Unity 已经启动过（再换风格就得重启 App） */
    val started get() = player != null

    fun view(ctx: Context): FrameLayout {
        val p = player ?: UnityPlayerForActivityOrService(ctx.applicationContext, object : IUnityPlayerLifecycleEvents {
            override fun onUnityPlayerUnloaded() {}
            override fun onUnityPlayerQuitted() {}
        }).also { player = it }
        val frame = p.frameLayout
        (frame.parent as? ViewGroup)?.removeView(frame)
        return frame
    }

    /** 只从指定的容器上摘下（视口在相框和全屏之间换位置时，旧容器释放不能把新容器里的画面摘掉） */
    fun detach(from: ViewGroup) {
        val frame = player?.frameLayout ?: return
        if (frame.parent === from) from.removeView(frame)
    }

    // ---------- 农场（1.4.0，规则在 logic/Farm.kt，界面在 ui/Farm*.kt） ----------

    /** 场景资源包里有没有农场：ready 里带 "farm":1。在松果林地也是 1，不代表现在这个场景有田。没有时下面几条都不发 */
    var farmOn by mutableStateOf(false)
        private set
    private var lastFarm: String? = null

    private var farmHas = false

    private fun farmReady(has: Boolean) {
        farmHas = has
        if (com.mengding.app.BuildConfig.DEV_TOOLS) DevScene.load(com.mengding.app.MengDingApp.app)
        farmOn = has || (com.mengding.app.BuildConfig.DEV_TOOLS && DevScene.farm)
        val on = farmOn
        com.mengding.app.data.Store.update { if (it.settings.farmScene == on) it else it.copy(settings = it.settings.copy(farmScene = on)) }
    }
    /** 开发菜单里开关「假装有农场」 */
    fun farmDev() = farmReady(farmHas)

    /** 照着画的快照（Farm.snapshot）；和上次一样就不发，场景重载时会补发 */
    fun farm(json: String) { if (json != lastFarm) { lastFarm = json; if (farmOn) send(JSONObject(json)) } }

    /** 地点编号这边叫 target（id 是操作编号）；场景发来的 farm_tap 里叫 id */
    private fun spot(name: String, s: com.mengding.app.logic.FarmSpot) = op(name).put("kind", s.kind).put("target", s.id).put("index", s.index)
    /** 带宠物走到这一处；要先到那个场景（FarmText.sceneOf）。没带宠物时场景马上回 done；半路被叫去别处就不回，所以不等它 */
    fun farmGo(s: com.mengding.app.logic.FarmSpot) { if (farmOn) send(spot("farm_goto", s).put("id", nextId("farm"))) }
    /** 数据算好了，让宠物演一下。先发新样子再发动作；只在展开着看得见时发，不等回话 */
    fun farmAct(f: com.mengding.app.data.FarmState, a: com.mengding.app.logic.Farm.Act) {
        if (!farmOn || !ready || !expanded || trip != null) return
        farm(com.mengding.app.logic.Farm.snapshot(f))
        send(JSONObject(com.mengding.app.logic.Farm.actJson(a, nextId("farm"))))
    }
    /** 屏幕下面弹了面板，盖住了从下往上 cover（0～1）那么高：把这一处挪到露出来的地方。null = 面板关了（kind 是空的） */
    fun farmFocus(s: com.mengding.app.logic.FarmSpot?, cover: Float = 0f) {
        if (farmOn) send(if (s == null) op("farm_focus").put("kind", "") else spot("farm_focus", s).put("cover", cover.toDouble()))
    }

    /** 首页的 3D 区域出现 / 消失（相框和全屏可能短暂同时存在，所以计数） */
    fun setVisible(v: Boolean) {
        visibleCount = (visibleCount + if (v) 1 else -1).coerceAtLeast(0)
        sync()
    }

    private var act: java.lang.ref.WeakReference<android.app.Activity>? = null
    fun onActivityResume(a: android.app.Activity) { act = java.lang.ref.WeakReference(a); activityResumed = true; sync() }
    fun onActivityPause() { activityResumed = false; sync() }
    fun onWindowFocus(focused: Boolean) { player?.windowFocusChanged(focused) }
    fun onConfiguration(cfg: android.content.res.Configuration) { player?.configurationChanged(cfg) }
    fun onTrimMemory(level: Int) {
        val p = player ?: return
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL)
            p.onTrimMemory(UnityPlayerForActivityOrService.MemoryUsage.Critical)
    }

    private var running = false
    private fun sync() {
        val p = player ?: return
        val want = visibleCount > 0 && activityResumed
        if (want == running) return
        running = want
        SceneFps.visible(act?.get(), want)
        if (want) { p.onStart(); p.onResume(); p.windowFocusChanged(true) } else { p.onPause(); p.onStop() }
    }

    // ---------- 发给 Unity ----------

    private fun send(json: JSONObject) {
        if (ready) UnityPlayer.UnitySendMessage(BRIDGE, "OnMessage", json.toString())
    }

    private fun op(name: String) = JSONObject().put("op", name)

    /** 新的操作编号；同一件事（比如同一次喂食动画）用同一个编号，Unity 只演一次 */
    fun nextId(prefix: String = "op"): String = "$prefix-${System.currentTimeMillis()}-${++seq}"

    /** owned：已拥有的宠物 → 它穿着的衣服。衣服和宠物一一对应着发（一只一串，逗号隔开），宠物部屋里的也各穿各的。
     *  手持物不算衣服，outfits 和 owned 里都不带；hold = 带出门那只手里拿着什么，没拿是空串 */
    fun setPet(species: String, action: String, outfits: List<String>, owned: Map<String, List<String>> = mapOf(species to outfits), outing: Boolean = true, hold: String = "") {
        val json = op("pet").put("species", species).put("action", action).put("outfits", JSONArray(outfits))
            .put("owned", JSONArray(owned.keys)).put("wear", JSONArray(owned.values.map { it.joinToString(",") })).put("outing", outing).put("hold", hold)
        val s = json.toString()
        if (s == lastPet) return
        lastPet = s
        send(json)
    }

    fun stats(stamina: Int, satiety: Int, hydration: Int, coins: Int) {
        val json = op("stats").put("stamina", stamina).put("satiety", satiety).put("hydration", hydration).put("coins", coins)
        val s = json.toString()
        if (s == lastStats) return
        lastStats = s
        send(json)
    }

    private class EnvArgs(val hour: Int, val minute: Int, val night: Boolean, val weather: String, val tempC: Int?, val rain: Boolean, val snow: Boolean)
    private var lastEnvArgs: EnvArgs? = null

    /** 场景现在是不是夜里（和发给 Unity 的一致，开发菜单强制了时间也跟着）；名字牌按它换深浅 */
    var night by mutableStateOf(com.mengding.app.logic.Time.isNight(java.time.LocalTime.now().hour))
        private set

    /**
     * 场景环境（本地时间、天气）。开发版（BuildConfig.DEV_TOOLS）里开发菜单强制了时间 / 天气就按强制的发（DevScene），test 版没有这段；
     * powerSave = 系统省电模式（Unity 里雨雪粒子减半）。
     */
    fun env(hour: Int, minute: Int, night: Boolean, weather: String, tempC: Int?, rain: Boolean, snow: Boolean) {
        lastEnvArgs = EnvArgs(hour, minute, night, weather, tempC, rain, snow)
        sendEnv()
    }

    /** 开发菜单改了强制项：按最后一次真实环境重发 */
    fun reapplyEnv() = sendEnv()

    private fun sendEnv() {
        val a = lastEnvArgs ?: return
        val ctx = runCatching { com.mengding.app.MengDingApp.app }.getOrNull()
        var hour = a.hour; var minute = a.minute; var night = a.night; var weather = a.weather; var rain = a.rain; var snow = a.snow
        if (com.mengding.app.BuildConfig.DEV_TOOLS) {
            if (ctx != null) DevScene.load(ctx)
            val e = DevScene.apply(DevScene.Env(hour, minute, night, weather, rain, snow))
            hour = e.hour; minute = e.minute; night = e.night; weather = e.weather; rain = e.rain; snow = e.snow
        }
        this.night = night
        val powerSave = ctx?.getSystemService(android.os.PowerManager::class.java)?.isPowerSaveMode == true
        val json = op("env").put("hour", hour).put("minute", minute).put("night", night).put("weather", weather)
            .put("tempC", a.tempC ?: 20).put("rain", rain).put("snow", snow).put("powerSave", powerSave)
        val s = json.toString()
        if (s == lastEnv) return
        lastEnv = s
        send(json)
    }

    private var lastFps: String? = null
    /** 场景帧率（SceneFps）：用户选的档位、手机发热等级 */
    fun sceneFps(fps: Int, heat: Int) {
        val json = op("fps").put("fps", fps).put("heat", heat)
        val s = json.toString()
        if (s == lastFps) return
        lastFps = s
        send(json)
    }

    /** feed / drink / wardrobe / spin / sleep / pet_tap；id 为空时自动生成 */
    fun command(name: String, id: String? = null) = send(op(name).put("id", id ?: nextId(name)))

    /** 遥控杆（4.0.22）：x 右、y 上，长度 0~1；按住时反复发，松手发 0（Unity 那边 0.4 秒收不到就自己停） */
    fun stick(x: Float, y: Float) = send(op("stick").put("x", x.toDouble()).put("y", y.toDouble()))

    /** 让宠物走到某件家具（热区编号，比如 food_bowl）旁边等着 */
    fun goTo(hotspot: String) = send(op("goto").put("text", hotspot).put("id", nextId("goto")))

    /** 衣柜面板关上：Unity 关衣柜，宠物出来转一圈 */
    fun wardrobeClose() = send(op("wardrobe_close"))

    fun say(text: String) = send(op("say").put("text", text))

    /** 小镇里的对话气泡换成「气泡样式」选的那一套（App 里同一套皮肤；同一套只发一次） */
    private var sentSkin = ""
    fun bubbleSkin(ctx: android.content.Context, key: String) {
        if (!ready || key == sentSkin) return
        com.mengding.app.ui.BubbleSkins.unityPayload(ctx, key)?.let { send(it); sentSkin = key }
    }

    /** 图鉴：今天这个场景里还没捡的几处 */
    fun finds(scene: String, seed: Int, left: List<Int>) =
        send(op("finds").put("source", scene).put("delta", seed).put("text", left.joinToString(",")).put("pixel", false))

    // ---------- 钓鱼（1.4.3）：id 是场景抛竿时给的编号 ----------
    /** 这次进场景已经提示过要拿鱼竿了 */
    var fishHinted = false
    /** 咬钩了：浮漂沉下去 */
    fun fishBite(id: String) = send(op("fish_bite").put("id", id))
    /** 结果：item = 钓到的物品编号（图鉴的 key），空串是跑了 */
    fun fishResult(id: String, item: String) = send(op("fish_result").put("id", id).put("text", item))
    /** 这边主动收竿：收起、切后台、换了竿 */
    fun fishStop(id: String) = send(op("fish_stop").put("id", id))
    /** 开发菜单「假装能钓鱼」：替场景发一条消息 */
    fun devFish(evt: String, id: String) {
        if (com.mengding.app.BuildConfig.DEV_TOOLS) _events.tryEmit(JSONObject().put("evt", evt).put("id", id).put("prop", scene).put("x", 0).put("y", 0))
    }

    private var cheeredAt = 0L

    /**
     * 你打卡时宠物学着做一下：drink 喝一口、eat 吃一口、sleep 打个哈欠、done 开心一下；goal = 达标，撒彩纸。
     * 只在你正看着首页场景时演：从小组件、通知打卡的不补演；1 秒内连点只演一次。只是动作，不改宠物的数值。
     */
    fun cheer(kind: String, goal: Boolean = false) = main.post {
        val now = android.os.SystemClock.uptimeMillis()
        if (!ready || !running || trip != null || (now - cheeredAt < 1000 && !goal)) return@post
        cheeredAt = now
        send(op("cheer").put("text", kind).put("delta", if (goal) 1 else 0))
    }

    // ---------- 地图导航（1.4.3，见 Guide.kt） ----------

    /** 问一声宠物在哪，场景回 at */
    fun where() = send(op("where"))
    /** 在眼前这张图里带路：pts = 场景坐标的路线（null = 场景自己找，或者只换「自己走 / 你来走」）；gate = 走进哪个光圈，空 = 终点就在这张图 */
    internal fun guide(id: String, pts: List<com.mengding.app.logic.MapNav.P>?, gate: String, act: String) {
        val path = JSONArray()
        pts?.forEachIndexed { i, p -> if (i % 2 == 0 || i == pts.size - 1) { path.put(Math.round(p.x * 100) / 100.0); path.put(Math.round(p.y * 100) / 100.0) } }
        send(op("guide").put("id", id).put("path", path).put("target", gate).put("act", act))
    }
    internal fun guideOff() = send(op("guide").put("text", "off"))
    /** 场景底部弹一句 */
    internal fun notice(text: String) { travelNotice = text to System.nanoTime() }

    fun coins(delta: Int, id: String) { if (delta > 0) send(op("coins").put("id", id).put("delta", delta)) }

    /** 展开全场景：「更多 ›」、「宠物部屋」、卧室房门都走这里 */
    fun expand(source: String) {
        if (expanded) return
        expanded = true
        send(op("expand").put("source", source))
    }

    fun collapse() {
        if (!expanded) return
        expanded = false
        send(op("collapse"))
    }

    // ---------- Unity 发回来 ----------

    internal fun onMessage(raw: String) = main.post {
        val evt = runCatching { JSONObject(raw) }.getOrNull() ?: return@post
        // 头顶位置每秒最多 20 条，不写日志、不往外发事件
        if (evt.optString("evt") == "head") {
            petHead = head(evt.optJSONArray("p")); resHead = head(evt.optJSONArray("r"))
            miniMapState = evt.optJSONArray("mm")?.takeIf { it.length() >= 10 }?.let { a -> FloatArray(10) { a.optDouble(it).toFloat() } }
            return@post
        }
        // 4.0.24 小地图缩略图（几十 KB 的 base64）：不写日志、不往外发
        if (evt.optString("evt") == "minimap") { onMiniMap(evt); Log.d(TAG, "← minimap ${evt.optString("scene")} ${evt.optInt("w")}x${evt.optInt("h")}"); return@post }
        // 地图导航：宠物在哪、还剩几米，带路时每秒两条，也不写日志
        if (evt.optString("evt") == "at") { Guide.onAt(evt); return@post }
        if (evt.optString("evt") == "guide") { Guide.onGuide(evt); return@post }
        Log.d(TAG, "← $raw")
        // 场景里写死的中文台词在这里换成当前语言（词条由 UnityLinesTest 看着）
        if (evt.optString("evt") == "say") evt.put("text", com.mengding.app.logic.tr(evt.optString("text")))
        when (evt.optString("evt")) {
            "say" -> if (evt.optString("source") == "res") resSay = evt.optString("text") to System.currentTimeMillis()
            "ready" -> {
                ready = true
                farmReady(evt.optInt("farm") == 1)
                if (evt.has("prop")) { applyScene(evt.optString("prop")); placed = evt.optString("prop") }
                arriveTrip()
                // Unity 刚起来（或场景重载）：把缓存的常态、数值、天气补发一遍；展开状态也同步过去
                listOf(lastPet, lastStats, lastEnv, lastFps, lastFarm.takeIf { farmOn }).forEach { s -> s?.let { UnityPlayer.UnitySendMessage(BRIDGE, "OnMessage", it) } }
                if (expanded) send(op("expand").put("source", "resume"))
                // 小地图：新场景重新拍一张（旧图先清掉）
                miniMap = null; miniMapState = null; look = null; shots.clear()
                if (miniMapOn) send(op("minimap").put("text", "on"))
                Guide.onReady()
            }
            "place" -> onPlace(evt.optString("prop"))
            // 镜头在看别处：挪到哪儿附近了 / 回到宠物身上了（点了地面、叫它做事、换场景、拍照）
            "look" -> if (look != null) look = evt.optString("text")
            "look_end" -> look = null
            "request_expand" -> expand(evt.optString("source", "door"))
            // HD-2D 小镇 ↔ 宠物部屋（走进光圈换场景）：相框铭牌和全屋标题跟着变
            // Unity 开始卸旧场景时发。屏幕上还定着旧地方，场景名等新场景 ready、波纹推开时再换
            "scene_change" -> { if (trip == null) applyScene(evt.optString("prop")); miniMap = null; miniMapState = null; look = null }
            // Unity 动身换场景（光圈、房门、世界地图都走这里）：带上宠物头顶的位置，铃铛从那里冒出来
            "travel_begin" -> beginTrip(evt.optString("text"), head(evt.optJSONArray("p")))
            // 室外的图要是分开的，走光圈去隔壁前 Unity 会先问一声：走路不花萌点，直接放行（1.4.3 起全连通，平时不会来）
            "portal_request" -> gotoScene(evt.optString("text"))
            // 场景要求打开世界地图
            "open_worldmap" -> worldMapRequests++
            // 场景数据读不出来（安装包损坏之类，极少见）：首页换回 2D 动态场景，下次启动再试
            "scene_failed" -> { sceneBroken = true; trip = null }
        }
        _events.tryEmit(evt)
    }

    /** 换风格后重启 App：重新拉起首页，结束当前进程（Unity 运行时只能在新进程里换场景） */
    fun restartApp(ctx: Context) {
        val launch = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName) ?: return
        ctx.startActivity(Intent.makeRestartActivityTask(launch.component))
        Runtime.getRuntime().exit(0)
    }
}

/** Unity 那边用 AndroidJavaClass 按名字调用这里，类名和方法名都不能改（proguard 里已保留）。 */
object UnityBridge {
    @JvmStatic fun isEmbedded(): Boolean = true
    @JvmStatic fun sceneStyle(): String = UnityHost.launchStyle
    /** 立体场景资源包的目录，没装是 null */
    @JvmStatic fun scenePackDir(): String? = com.mengding.app.logic.ScenePack.dir
    @JvmStatic fun onUnityMessage(json: String) { UnityHost.onMessage(json) }
}
