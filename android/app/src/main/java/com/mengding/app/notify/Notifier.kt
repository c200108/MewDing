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
import com.mengding.app.logic.Period
import com.mengding.app.logic.PetSim
import com.mengding.app.logic.Time
import com.mengding.app.notify.Reminders.Kind
import com.mengding.app.pet.Sprites

object Notifier {
    const val CH_SOFT = "remind_soft"
    const val CH_DING = "remind_ding"
    const val CH_SILENT = "remind_silent"
    const val CH_PET = "pet_status"
    const val CH_NOTE_QUIET = "note_quiet"

    /** 每种宠物一个"叫声"提醒渠道（安卓规定渠道的提示音建好后不能改） */
    fun petChannel(species: String) = "remind_pet_$species"

    fun channels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        val ding = Uri.parse("${ContentResolver.SCHEME_ANDROID_RESOURCE}://${ctx.packageName}/${R.raw.ding}")
        nm.createNotificationChannels(listOf(
            NotificationChannel(CH_SOFT, tr("提醒（轻柔提示音）"), NotificationManager.IMPORTANCE_HIGH).apply {
                description = tr("喝水、吃饭、睡觉、经期提醒")
                enableVibration(true)
            },
            NotificationChannel(CH_DING, tr("提醒（萌叮铃铛声）"), NotificationManager.IMPORTANCE_HIGH).apply {
                description = tr("喝水、吃饭、睡觉、经期提醒")
                setSound(ding, attrs)
                enableVibration(true)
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
            NotificationChannel(petChannel(k), tr("提醒（{0}叫声）", n), NotificationManager.IMPORTANCE_HIGH).apply {
                description = tr("用{0}叫声 + 震动提醒", n)
                setSound(Uri.parse("${ContentResolver.SCHEME_ANDROID_RESOURCE}://${ctx.packageName}/${com.mengding.app.pet.PetVoice.raw(k)}"), attrs)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 140, 90, 200)
            }
        })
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

    fun openNote(ctx: Context, noteId: String): PendingIntent = PendingIntent.getActivity(
        ctx, ("note" + noteId).hashCode(),
        Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra("tab", "notes").putExtra("note", noteId),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /**
     * 便签提醒：桌面宠物冒气泡说出提醒内容；选了"气泡 + 叫声 + 震动"就再叫一声、震一下。
     * 桌面宠物没开时，改用通知（"叫声"模式用宠物叫声渠道，"仅气泡"模式静音）。
     */
    private fun noteRemind(ctx: Context, noteId: String) {
        val note = Store.notesNow.notes.firstOrNull { it.id == noteId } ?: return
        val r = note.reminder ?: return
        val text = r.text.ifBlank { note.title }.ifBlank {
            note.blocks.firstOrNull { it.text.isNotBlank() }?.text?.take(40) ?: tr("便签提醒")
        }
        val sound = r.mode == com.mengding.app.data.RemindMode.BUBBLE_SOUND
        // 桌面宠物在的话冒气泡；叫声和震动一律交给系统通知（宠物叫声渠道）来放：
        // 以前气泡弹出来就改发静音通知、自己用「媒体音量」放叫声 + 后台震动，结果媒体音量为 0、或系统不让后台 App 震动时（安卓 13 起、小米等更严），到点什么都没有
        val bubbled = com.mengding.app.pet.PetService.instance?.speak(text, sound = false, noteId = note.id) ?: false
        if (!NotificationManagerCompat.from(ctx).areNotificationsEnabled()) {
            // 通知被关了：只能自己叫一声、震一下（用提醒类声音和震动属性，后台也能出声）
            if (sound) { PetSim.outing(Store.cfg)?.let { com.mengding.app.pet.PetVoice.alert(ctx, it.species) } }
            return
        }
        val pet = PetSim.outing(Store.cfg)
        val channel = if (sound) petChannel(pet?.species ?: "cat") else CH_NOTE_QUIET
        ensureChannel(ctx, channel)
        val b = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_stat_pet)
            .setColor(0xFF2FB38C.toInt())
            .setAutoCancel(true)
            .setContentTitle(tr("叮～{0} 提醒你", pet?.name ?: tr("萌叮")))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openNote(ctx, note.id))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
        pet?.let { runCatching { b.setLargeIcon(Sprites.frame(ctx, it.species, "energetic", 0, 2, it.worn)) } }
        runCatching { NotificationManagerCompat.from(ctx).notify(idFor(Kind.NOTE, note.id), b.build()) }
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
        if (due.kind == Kind.MEAL) mealBubble(ctx, due)
        if (due.kind == Kind.CUSTOM || due.kind == Kind.TEST) customBubble(ctx, due)
        if (!NotificationManagerCompat.from(ctx).areNotificationsEnabled()) return
        val st = Store.cfg
        val pet = PetSim.outing(st)
        val petName = pet?.name ?: tr("萌叮")
        val disguise = st.settings.disguise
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
                    .addAction(0, tr("吃了"), action(ctx, ActionReceiver.ATE, id, due.extra))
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
                petAction = "period"
                val days = st.settings.periodAdvanceDays
                if (disguise) b.setContentTitle(tr("叮～该照顾自己啦")).setContentText(tr("最近几天注意休息"))
                else b.setContentTitle(tr("叮～大姨妈大概还有 {0} 天", days)).setContentText(tr("提前备好用品，少吃生冷"))
            }
            Kind.PERIOD_CARE -> {
                petAction = "period"
                val tip = Period.tipOfDay(Period.careTips)
                b.setContentTitle(if (disguise) tr("叮～该照顾自己啦") else tr("叮～经期关怀")).setContentText(tip)
            }
            Kind.NOTE -> return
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
        com.mengding.app.pet.PetService.instance?.speak(text, sound = false, durationMs = 10 * 60_000L, action = "eat", onTap = {
            val msg = Actions.eat(ctx, due.extra, fromReminder = true)
            cancel(ctx, idFor(Kind.MEAL, due.extra))
            android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_SHORT).show()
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
            android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_SHORT).show()
        })
    }

    fun cancel(ctx: Context, id: Int) {
        if (id != 0) NotificationManagerCompat.from(ctx).cancel(id)
    }
}
