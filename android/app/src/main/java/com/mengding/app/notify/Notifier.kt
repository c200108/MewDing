package com.mengding.app.notify

import com.mengding.app.logic.tr

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.mengding.app.MainActivity
import com.mengding.app.R
import com.mengding.app.data.SoundMode
import com.mengding.app.data.Store
import com.mengding.app.logic.Actions
import com.mengding.app.logic.Meals
import com.mengding.app.logic.Period
import com.mengding.app.logic.PetSim
import com.mengding.app.logic.Time
import com.mengding.app.notify.Reminders.Kind
import com.mengding.app.pet.Sprites

object Notifier {
    const val CH_SOFT = "remind_soft"
    const val CH_DING = "remind_ding2"
    /** 便签提醒的「叮叮叮」铃声 */
    const val CH_NOTE_RING = "note_ring"
    const val CH_SILENT = "remind_silent"
    const val CH_PET = "pet_status"
    const val CH_NOTE_QUIET = "note_quiet"
    const val CH_FOCUS = "focus"
    const val CH_SOOTHE = "soothe"

    /** 每种宠物一个"叫声"提醒渠道（安卓规定渠道的提示音建好后不能改） */
    fun petChannel(species: String) = "remind_pet2_$species"

    /**
     * 渠道的提示音地址：一定要用资源的名字，不能用编号（R.raw.xxx 的数字）。
     * 渠道建好后声音就改不了，而编号每个版本都可能变：以前用编号，从 0.3 / 5.0 一路更新上来的手机，
     * 旧渠道指到的变成了一张图标图片，于是喝水、便签提醒全都只震不响（2026-12-26 用户反馈）。
     */
    fun soundUri(pkg: String, name: String) = "${ContentResolver.SCHEME_ANDROID_RESOURCE}://$pkg/raw/$name"

    /** 旧渠道（声音按编号存的）→ 新渠道：用户在系统里关过、调低过的照搬过来，然后删掉旧的 */
    private fun movedImportance(nm: NotificationManager, old: String): Int =
        nm.getNotificationChannel(old)?.importance ?: NotificationManager.IMPORTANCE_HIGH

    fun channels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        nm.createNotificationChannels(listOf(
            NotificationChannel(CH_SOFT, tr("提醒（轻柔提示音）"), NotificationManager.IMPORTANCE_HIGH).apply {
                description = tr("喝水、吃饭、睡觉、经期提醒")
                enableVibration(true)
            },
            NotificationChannel(CH_DING, tr("提醒（萌叮铃铛声）"), movedImportance(nm, "remind_ding")).apply {
                description = tr("喝水、吃饭、睡觉、经期提醒")
                setSound(Uri.parse(soundUri(ctx.packageName, "ding")), attrs)
                enableVibration(true)
            },
            NotificationChannel(CH_NOTE_RING, tr("便签提醒（叮叮叮铃声）"), NotificationManager.IMPORTANCE_HIGH).apply {
                description = tr("便签的定时提醒：气泡 + 铃声 + 震动")
                setSound(Uri.parse(soundUri(ctx.packageName, "note_ring")), attrs)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 140, 90, 140, 90, 200)
            },
            NotificationChannel(CH_SILENT, tr("提醒（静音）"), NotificationManager.IMPORTANCE_HIGH).apply {
                description = tr("只震动，不出声")
                setSound(null, null)
                enableVibration(true)
            },
            NotificationChannel(CH_PET, tr("通知栏宠物"), NotificationManager.IMPORTANCE_LOW).apply {
                description = tr("通知栏里常驻的小宠物")
                setShowBadge(false)
            },
            NotificationChannel(CH_FOCUS, tr("专注倒计时"), NotificationManager.IMPORTANCE_LOW).apply {
                description = tr("陪你专注时显示还剩多久，不出声")
                setShowBadge(false)
            },
            NotificationChannel(CH_SOOTHE, tr("睡前陪伴"), NotificationManager.IMPORTANCE_LOW).apply {
                description = tr("播放睡前声音时显示，可以在这里停止")
                setShowBadge(false)
            },
            NotificationChannel(CH_NOTE_QUIET, tr("便签提醒（仅气泡）"), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = tr("设成「仅弹气泡」的便签提醒，在通知栏留一条，不出声")
                setSound(null, null)
                enableVibration(false)
            },
        ))
        // 每种宠物都要有自己的叫声渠道：以前只建了 6 种，其余 9 种（仓鼠、乌龟、兔子……）的提醒发到不存在的渠道，系统直接丢掉，
        // 到点既不响也不震（2026-10-22 小米 17 上反馈的问题）
        val names = com.mengding.app.logic.Catalog.all.associate { it.key to it.name }
        nm.createNotificationChannels(names.map { (k, n) ->
            NotificationChannel(petChannel(k), tr("提醒（{0}叫声）", n), movedImportance(nm, "remind_pet_$k")).apply {
                description = tr("用{0}叫声 + 震动提醒", n)
                setSound(Uri.parse(soundUri(ctx.packageName, "cry_$k")), attrs)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 140, 90, 200)
            }
        })
        (names.keys.map { "remind_pet_$it" } + "remind_ding").forEach { if (nm.getNotificationChannel(it) != null) nm.deleteNotificationChannel(it) }
    }

    /** 要发的渠道不在了（被用户在系统设置里删了、或旧版本没建）就重建一遍；建好的渠道再建不会改用户的设置 */
    private fun ensureChannel(ctx: Context, id: String) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(id) == null) channels(ctx)
    }

    private fun channelFor(quiet: Boolean): String = if (quiet) CH_SILENT else when (Store.cfg.settings.sound) {
        SoundMode.SOFT -> CH_SOFT
        SoundMode.DING -> CH_DING
        SoundMode.PET -> petChannel(PetSim.outing(Store.cfg)?.species ?: "cat")
        SoundMode.SILENT -> CH_SILENT
    }

    /** 现在提醒走哪个渠道（提醒体检用）：按提示音设置选，勿扰时段外 */
    fun reminderChannel(): String = channelFor(false)

    fun openApp(ctx: Context, tab: String? = null): PendingIntent = PendingIntent.getActivity(
        ctx, (tab ?: "home").hashCode(),
        Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra("tab", tab),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** 打开商店的某一栏（food / drink…） */
    fun openShop(ctx: Context, category: String): PendingIntent = PendingIntent.getActivity(
        ctx, ("shop" + category).hashCode(),
        Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra("tab", "shop").putExtra("shop", category),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** 打开便签页的「待办」 */
    fun openTodo(ctx: Context): PendingIntent = PendingIntent.getActivity(
        ctx, "todo".hashCode(),
        Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP).putExtra("tab", "todo"),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun openNote(ctx: Context, noteId: String): PendingIntent = PendingIntent.getActivity(
        ctx, ("note" + noteId).hashCode(),
        Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra("tab", "notes").putExtra("note", noteId),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /**
     * 便签提醒：桌面宠物冒气泡说出提醒内容；选了"气泡 + 铃声 + 震动"就再「叮叮叮」响、震一下。
     * 桌面宠物没开时只有通知（"铃声"模式走铃声渠道，"仅气泡"模式静音）。
     */
    private fun noteRemind(ctx: Context, noteId: String) {
        val note = Store.notesNow.notes.firstOrNull { it.id == noteId } ?: return
        val r = note.reminder ?: return
        val text = r.text.ifBlank { note.title }.ifBlank {
            note.blocks.firstOrNull { it.text.isNotBlank() }?.text?.take(40) ?: tr("便签提醒")
        }
        showNote(ctx, note.id, text, r.mode == com.mengding.app.data.RemindMode.BUBBLE_SOUND)
    }

    private fun todoRemind(ctx: Context, id: String) {
        val t = Store.notesNow.todos.firstOrNull { it.id == id && it.doneAt == 0L } ?: return
        showNote(ctx, id, t.text, sound = true, todo = true)
    }

    fun cancelTodo(ctx: Context, id: String) { runCatching { NotificationManagerCompat.from(ctx).cancel(idFor(Kind.TODO, id)) } }

    /** 发一条便签提醒。编辑提醒时的「试听」也走这里，和到点时一模一样；试听时 noteId 是空的。todo = 这是一条待办，点开去待办清单 */
    fun showNote(ctx: Context, noteId: String, text: String, sound: Boolean, todo: Boolean = false) {
        // 桌面宠物在的话冒气泡；铃声和震动一律交给系统通知（便签铃声渠道）来放：
        // 以前气泡弹出来就改发静音通知、自己用「媒体音量」放叫声 + 后台震动，结果媒体音量为 0、或系统不让后台 App 震动时（安卓 13 起、小米等更严），到点什么都没有
        val bubble = com.mengding.app.pet.PetService.instance
        if (todo) bubble?.speak(text, sound = false, onTap = { runCatching { openTodo(ctx).send() } }, durationMs = 60_000)
        else bubble?.speak(text, sound = false, noteId = noteId.ifEmpty { null })
        if (!NotificationManagerCompat.from(ctx).areNotificationsEnabled()) {
            // 通知被关了：只能自己响一声、震一下（用提醒类声音和震动属性，后台也能出声）
            if (sound) com.mengding.app.pet.PetVoice.noteRing(ctx)
            return
        }
        val pet = PetSim.outing(Store.cfg)
        val channel = if (sound) CH_NOTE_RING else CH_NOTE_QUIET
        ensureChannel(ctx, channel)
        val b = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_stat_pet)
            .setColor(0xFF2FB38C.toInt())
            .setAutoCancel(true)
            .setContentTitle(tr("叮～{0} 提醒你", pet?.name ?: tr("萌叮")))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(if (todo) openTodo(ctx) else if (noteId.isEmpty()) openApp(ctx) else openNote(ctx, noteId))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
        pet?.let { runCatching { b.setLargeIcon(Sprites.frame(ctx, it.species, "energetic", 0, 2, it.worn)) } }
        runCatching { NotificationManagerCompat.from(ctx).notify(idFor(if (todo) Kind.TODO else Kind.NOTE, noteId), b.build()) }
    }

    /** 便签铃声现在响不响得了：响得了是 null，否则是原因 */
    fun ringProblem(ctx: Context): String? {
        val ch = ctx.getSystemService(NotificationManager::class.java).getNotificationChannel(CH_NOTE_RING)
        val am = ctx.getSystemService(android.media.AudioManager::class.java)
        return when {
            !NotificationManagerCompat.from(ctx).areNotificationsEnabled() -> tr("萌叮的通知被关掉了")
            ch != null && (ch.importance < NotificationManager.IMPORTANCE_DEFAULT || ch.sound == null) -> tr("铃声在系统里被关掉了")
            am.ringerMode != android.media.AudioManager.RINGER_MODE_NORMAL -> tr("手机在静音或震动模式，只震动不响")
            am.getStreamVolume(android.media.AudioManager.STREAM_NOTIFICATION) == 0 -> tr("手机的通知音量是 0，响不出来")
            else -> null
        }
    }

    /** 打开能修好上面那个问题的系统设置页 */
    fun fixRing(ctx: Context) {
        val ch = ctx.getSystemService(NotificationManager::class.java).getNotificationChannel(CH_NOTE_RING)
        val all = com.mengding.app.logic.Perms.notifSettingsIntent(ctx)
        val i = when {
            !NotificationManagerCompat.from(ctx).areNotificationsEnabled() -> all
            ch != null && (ch.importance < NotificationManager.IMPORTANCE_DEFAULT || ch.sound == null) ->
                Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName).putExtra(android.provider.Settings.EXTRA_CHANNEL_ID, CH_NOTE_RING)
            else -> Intent(android.provider.Settings.ACTION_SOUND_SETTINGS)
        }
        runCatching { ctx.startActivity(i) }.onFailure { runCatching { ctx.startActivity(all) } }
    }

    fun action(ctx: Context, act: String, notifId: Int, extra: String = "", req: Int = act.hashCode()): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, req + extra.hashCode(),
            Intent(ctx, ActionReceiver::class.java).setAction(act)
                .putExtra("id", notifId).putExtra("extra", extra),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    fun idFor(kind: Kind, extra: String = "") = 100 + kind.ordinal * 50 + (extra.hashCode() and 31)

    fun remind(ctx: Context, due: Reminders.Due) {
        if (due.kind == Kind.NOTE) { noteRemind(ctx, due.extra); return }
        if (due.kind == Kind.TODO) { todoRemind(ctx, due.extra); return }
        if (due.kind == Kind.MEAL) mealBubble(ctx, due)
        if (due.kind == Kind.CUSTOM || due.kind == Kind.TEST) customBubble(ctx, due)
        if (!NotificationManagerCompat.from(ctx).areNotificationsEnabled()) return
        val st = Store.cfg
        val pet = PetSim.outing(st)
        val petName = pet?.name ?: tr("萌叮")
        val disguise = st.settings.disguise
        // 经期提醒默认只写「日程提醒」；选了直说，手机正锁着时发的也不直说
        val plain = st.settings.periodPlain && !disguise && ctx.getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked != true
        val quiet = st.settings.quietOn && Time.inWindow(due.at, st.settings.quietStart, st.settings.quietEnd)
        val id = idFor(due.kind, due.extra)
        val cup = st.settings.cupMl.coerceIn(100, 400)
        var petAction = "idle"
        val ch = channelFor(quiet)
        ensureChannel(ctx, ch)
        val b = NotificationCompat.Builder(ctx, ch)
            .setSmallIcon(R.drawable.ic_stat_pet)
            .setColor(0xFF2FB38C.toInt())
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)

        when (due.kind) {
            Kind.WATER -> {
                val total = Actions.todayWater()
                petAction = "drink"
                b.setContentTitle(tr("叮～该喝水啦"))
                    .setContentText(tr("{0} 提醒你：今天喝了 {1}ml，目标 {2}ml", petName, total, st.settings.waterGoalMl))
                    .addAction(0, tr("喝了 {0}ml", cup), action(ctx, ActionReceiver.DRINK, id))
                    .addAction(0, tr("稍后 10 分钟"), action(ctx, ActionReceiver.SNOOZE, id, Kind.WATER.name))
                    .addAction(0, tr("今天不提醒"), action(ctx, ActionReceiver.WATER_OFF, id))
            }
            Kind.MEAL -> {
                petAction = "eat"
                // 需求 V8a：宠物饿了渴了，合并到你的饭点一起说
                val petNeed = when {
                    pet == null -> ""
                    pet.satiety < 50 && pet.hydration < 50 -> tr("{0} 又饿又渴，", pet.name)
                    pet.satiety < 50 -> tr("{0} 饿啦，", pet.name)
                    pet.hydration < 50 -> tr("{0} 渴啦，", pet.name)
                    else -> ""
                }
                b.setContentTitle(tr("叮～{0}时间到", tr(due.extra)))
                    .setContentText(tr("{0}你也该吃饭了", petNeed))
                    .addAction(0, tr("吃了"), action(ctx, ActionReceiver.ATE, id, Meals.pack(due.extra, Meals.dayOfDue(st.profile.meals, due.extra, due.at))))
                    .addAction(0, tr("稍后 15 分钟"), action(ctx, ActionReceiver.SNOOZE, id, Kind.MEAL.name + "|" + due.extra))
            }
            Kind.SLEEP_PRE -> {
                petAction = "tired"
                b.setContentTitle(tr("叮～还有 30 分钟就该睡觉啦"))
                    .setContentText(tr("{0} 开始打哈欠了，放下手机准备洗漱吧", petName))
            }
            Kind.SLEEP -> {
                petAction = "sleep"
                b.setContentTitle(tr("叮～该睡觉啦"))
                    .setContentText(tr("按时睡觉，{0} 今晚体力恢复翻倍", petName))
                    .addAction(0, tr("去睡了"), action(ctx, ActionReceiver.SLEEP, id))
                    .addAction(0, tr("再等 15 分钟"), action(ctx, ActionReceiver.SNOOZE, id, Kind.SLEEP.name))
            }
            Kind.MORNING -> {
                petAction = "energetic"
                b.setContentTitle(tr("叮～早上好"))
                    .setContentText(tr("昨晚睡得怎么样？"))
                    .addAction(0, tr("睡得好"), action(ctx, ActionReceiver.WAKE, id, "3"))
                    .addAction(0, tr("一般"), action(ctx, ActionReceiver.WAKE, id, "2"))
                    .addAction(0, tr("没睡好"), action(ctx, ActionReceiver.WAKE, id, "1"))
            }
            Kind.PERIOD_SOON -> {
                val days = st.settings.periodAdvanceDays
                if (plain) petAction = "period"
                if (!disguise && !plain) b.setContentTitle(tr("叮～日程提醒")).setContentText(tr("最近几天注意休息"))
                else if (disguise) b.setContentTitle(tr("叮～该照顾自己啦")).setContentText(tr("最近几天注意休息"))
                else b.setContentTitle(tr("叮～大姨妈大概还有 {0} 天", days)).setContentText(tr("提前备好用品，少吃生冷"))
            }
            Kind.PERIOD_CARE -> {
                if (plain) petAction = "period"
                val tip = Period.tipOfDay(Period.careTips)
                if (!disguise && !plain) b.setContentTitle(tr("叮～日程提醒")).setContentText(tr("今天也照顾好自己"))
                else b.setContentTitle(if (disguise) tr("叮～该照顾自己啦") else tr("叮～经期关怀")).setContentText(tip)
            }
            Kind.NOTE, Kind.TODO -> return
            Kind.CUSTOM -> {
                petAction = "energetic"
                val (rid, slot) = due.extra.split("|", limit = 2).let { it[0] to it.getOrElse(1) { "" } }
                val r = Store.priv.customs.firstOrNull { it.id == rid } ?: return
                val done = com.mengding.app.logic.Customs.doneCount(Store.priv, rid, Time.today())
                b.setContentTitle(com.mengding.app.logic.Customs.title(r))
                    .setContentText(tr("{0} 陪你一起", petName) + if (r.mode == "interval") tr("，今天已经完成 {0} 次", done) else tr("（{0}）", slot))
                    .addAction(0, tr("完成了"), action(ctx, ActionReceiver.CUSTOM_DONE, id, due.extra))
                    .addAction(0, tr("稍后 10 分钟"), action(ctx, ActionReceiver.SNOOZE, id, Kind.CUSTOM.name + "|" + due.extra))
                    .addAction(0, tr("今天跳过"), action(ctx, ActionReceiver.CUSTOM_SKIP, id, rid))
            }
            Kind.TEST -> {
                petAction = "energetic"
                b.setContentTitle(tr("叮～这是一条测试提醒"))
                    .setContentText(tr("能看到、听到它，说明{0} 的提醒通路是好的", petName))
            }
            Kind.CARE_SOON, Kind.CARE_TIP -> {
                petAction = "pet"
                val person = Store.priv.care.firstOrNull { it.id == due.extra } ?: return
                if (due.kind == Kind.CARE_SOON) {
                    b.setContentTitle(if (disguise) tr("叮～关心一下 {0}", person.name) else tr("叮～{0} 的经期大概还有 2 天", person.name))
                        .setContentText(tr("记得备点红糖，少惹 TA 生气"))
                } else {
                    b.setContentTitle(tr("叮～关心一下 {0}", person.name)).setContentText(Period.tipOfDay(Period.careTaTips))
                }
            }
        }
        if (disguise && due.kind in setOf(Kind.PERIOD_SOON, Kind.PERIOD_CARE, Kind.CARE_SOON, Kind.CARE_TIP)) {
            b.setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        }
        // 解锁时发的、后来又锁上：锁屏上换成这一条
        if (due.kind == Kind.PERIOD_SOON || due.kind == Kind.PERIOD_CARE) {
            b.setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(
                NotificationCompat.Builder(ctx, ch).setSmallIcon(R.drawable.ic_stat_pet).setColor(0xFF2FB38C.toInt())
                    .setContentTitle(if (disguise) tr("叮～该照顾自己啦") else tr("叮～日程提醒")).build())
        }
        pet?.let { runCatching { b.setLargeIcon(Sprites.frame(ctx, it.species, petAction, 0, 2, it.worn)) } }
        runCatching { NotificationManagerCompat.from(ctx).notify(id, b.build()) }
    }

    /**
     * 饭点到了：桌面宠物做吃饭的动作，冒一个气泡提醒（躲在边上的话先探出来）。点气泡 = 记下这一餐。
     * 通知照常发；桌面宠物没开时就只有通知。
     */
    private fun mealBubble(ctx: Context, due: Reminders.Due) {
        val st = Store.cfg
        if (!st.settings.mealBubble) return
        val pet = PetSim.outing(st)
        val quiet = st.settings.quietOn && Time.inWindow(due.at, st.settings.quietStart, st.settings.quietEnd)
        val need = when {
            pet == null -> ""
            pet.satiety < 50 -> tr("我肚子也饿了，")
            else -> ""
        }
        val text = tr("叮～{0}时间到啦！{1}一起去吃饭吧～\n（吃完点我记一下）", tr(due.extra), need)
        val day = Meals.dayOfDue(st.profile.meals, due.extra, due.at)
        com.mengding.app.pet.PetService.instance?.speak(text, sound = false, durationMs = 10 * 60_000L, action = "eat", onTap = {
            val msg = Actions.eat(ctx, due.extra, fromReminder = true, on = day)
            cancel(ctx, idFor(Kind.MEAL, due.extra))
            com.mengding.app.ui.MdToasts.anywhere(ctx, msg)
        })
    }

    /** 自定义提醒 / 测试提醒到点：桌面宠物冒气泡（和饭点气泡一样），点气泡 = 完成了 */
    private fun customBubble(ctx: Context, due: Reminders.Due) {
        if (due.kind == Kind.TEST) {
            com.mengding.app.pet.PetService.instance?.speak(tr("叮～这是一条测试提醒，提醒通路是好的"), sound = false, durationMs = 30_000L)
            return
        }
        val (rid, slot) = due.extra.split("|", limit = 2).let { it[0] to it.getOrElse(1) { "" } }
        val r = Store.priv.customs.firstOrNull { it.id == rid } ?: return
        val text = com.mengding.app.logic.Customs.title(r) + tr("\n（做完了点我打个勾）")
        com.mengding.app.pet.PetService.instance?.speak(text, sound = false, durationMs = 10 * 60_000L, onTap = {
            val msg = Actions.customDone(ctx, rid, slot.ifBlank { null }, fromReminder = true)
            cancel(ctx, idFor(Kind.CUSTOM, due.extra))
            com.mengding.app.ui.MdToasts.anywhere(ctx, msg)
        })
    }

    fun cancel(ctx: Context, id: Int) {
        if (id != 0) NotificationManagerCompat.from(ctx).cancel(id)
    }
}
