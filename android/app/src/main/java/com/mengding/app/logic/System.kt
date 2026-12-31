package com.mengding.app.logic

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import com.mengding.app.data.ConfigState
import com.mengding.app.data.PrivateState
import com.mengding.app.data.Store
import kotlinx.serialization.Serializable
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** 换桌面图标（需求 I1）：启用一个 activity-alias，停用其余 */
object IconSwitcher {
    val options = listOf(
        "default" to tr("默认（白猫）"),
        "cat" to tr("像素小猫"), "dog" to tr("像素小狗"), "guinea_pig" to tr("像素豚鼠"),
        "sugar_glider" to tr("像素蜜袋鼯"), "snake" to tr("像素小蛇"), "lizard" to tr("像素蜥蜴"),
        "chinchilla" to tr("像素龙猫"),
        "hamster" to tr("像素仓鼠"),
        "turtle" to tr("像素小乌龟"),
        "bunny" to tr("像素小兔"),
        "clownfish" to tr("像素小丑鱼"),
        "hedgehog" to tr("像素刺猬"),
        "swan" to tr("像素天鹅"),
        "pig" to tr("像素小香猪"),
        "tarantula" to tr("像素毒蛛"),
    )

    /** 宠物 key -> activity-alias 名字：cat -> LauncherCat，guinea_pig -> LauncherGuineaPig */
    private fun alias(key: String) = if (key == "default") "LauncherDefault"
        else "Launcher" + key.split('_').joinToString("") { it.replaceFirstChar(Char::uppercaseChar) }

    fun apply(ctx: Context, key: String) {
        val pm = ctx.packageManager
        val target = alias(key)
        // 先启用新的再停用旧的，避免桌面上短暂没有图标
        pm.setComponentEnabledSetting(
            ComponentName(ctx, "${ctx.packageName}.$target"),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP,
        )
        options.map { alias(it.first) }.distinct().filter { it != target }.forEach {
            pm.setComponentEnabledSetting(
                ComponentName(ctx, "${ctx.packageName}.$it"),
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP,
            )
        }
        Store.update { it.copy(settings = it.settings.copy(iconAlias = key)) }
    }
}

/** 权限与提醒保障（需求 7A） */
object Perms {
    fun notifications(ctx: Context) = ctx.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
    fun exactAlarm(ctx: Context) = com.mengding.app.notify.Reminders.canExact(ctx)
    fun overlay(ctx: Context) = Settings.canDrawOverlays(ctx)
    fun battery(ctx: Context) = ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)
    fun activity(ctx: Context) =
        ctx.checkSelfPermission(android.Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

    fun mic(ctx: Context) =
        ctx.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun pkg(ctx: Context): Uri = Uri.parse("package:${ctx.packageName}")

    fun exactAlarmIntent(ctx: Context) =
        if (Build.VERSION.SDK_INT >= 31) Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg(ctx))
        else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg(ctx))

    fun overlayIntent(ctx: Context) = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkg(ctx))

    @android.annotation.SuppressLint("BatteryLife")
    fun batteryIntent(ctx: Context) = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg(ctx))

    fun notifSettingsIntent(ctx: Context) = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)

    fun appDetails(ctx: Context) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg(ctx))

    /** 国产系统的自启动设置页（没有统一接口，按机型试） */
    fun vendorAutostart(ctx: Context): Intent? {
        val cands = listOf(
            ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
            ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
            ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.optimize.process.ProtectActivity"),
            ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
            ComponentName("com.oplus.safecenter", "com.oplus.safecenter.permission.startup.StartupAppListActivity"),
            ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
            ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager"),
        )
        return cands.map { Intent().setComponent(it) }
            .firstOrNull { ctx.packageManager.resolveActivity(it, 0) != null }
    }

    /**
     * 小米 / 红米（MIUI、HyperOS）的「其他权限」页：后台弹出界面、锁屏显示、显示悬浮窗都在这里，
     * 系统默认是关的，桌面宠物和提醒气泡要靠它们才能出现
     */
    fun miuiPermEditor(ctx: Context): Intent? {
        if (Build.MANUFACTURER.lowercase() !in setOf("xiaomi", "redmi", "poco")) return null
        val cands = listOf(
            Intent("miui.intent.action.APP_PERM_EDITOR").setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity"),
            Intent("miui.intent.action.APP_PERM_EDITOR").setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.AppPermissionsEditorActivity"),
            Intent("miui.intent.action.APP_PERM_EDITOR"),
        ).map { it.putExtra("extra_pkgname", ctx.packageName) }
        return cands.firstOrNull { ctx.packageManager.resolveActivity(it, 0) != null } ?: appDetails(ctx)
    }

    fun vendorName(): String = when (Build.MANUFACTURER.lowercase()) {
        "xiaomi", "redmi" -> tr("小米")
        "huawei", "honor" -> tr("华为/荣耀")
        "oppo", "realme", "oneplus" -> tr("OPPO/一加/真我")
        "vivo", "iqoo" -> "vivo/iQOO"
        else -> Build.MANUFACTURER
    }
}

/** 本地加密备份（需求 A6）：用户自己设的密码 → PBKDF2 → AES-GCM。换手机时导入。 */
object Backup {
    @Serializable
    data class Payload(
        val version: Int = 1,
        val config: ConfigState,
        val private: PrivateState,
        /** 便签只备份文字，图片和录音、回忆相册的照片都不在备份里，回收站也不备份 */
        val notes: com.mengding.app.data.NotesState = com.mengding.app.data.NotesState(),
    )

    private const val MAGIC = "MDBK1"

    private fun key(pw: String, salt: ByteArray) = SecretKeySpec(
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(pw.toCharArray(), salt, 120_000, 256)).encoded, "AES",
    )

    fun export(pw: String): ByteArray {
        val plain = Store.json.encodeToString(Payload.serializer(), Payload(config = AlbumPhotos.without(Store.cfg), private = Store.priv, notes = com.mengding.app.data.NotesState(Store.notesNow.notes, todos = Store.notesNow.todos))).toByteArray()
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key(pw, salt), GCMParameterSpec(128, iv))
        return MAGIC.toByteArray() + salt + iv + c.doFinal(plain)
    }

    /** 打开备份文件的结果：payload 和 error 只有一个不为空 */
    class Opened(val payload: Payload?, val error: String?)

    /** 只解密、不改任何数据，先给用户看里面有什么 */
    fun open(data: ByteArray, pw: String): Opened {
        if (data.size < 5 + 28 || String(data, 0, 5) != MAGIC) return Opened(null, tr("这不是萌叮的备份文件"))
        val salt = data.copyOfRange(5, 21)
        val iv = data.copyOfRange(21, 33)
        val plain = runCatching {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key(pw, salt), GCMParameterSpec(128, iv))
            c.doFinal(data, 33, data.size - 33)
        }.getOrNull() ?: return Opened(null, tr("密码不对"))
        return runCatching { Store.json.decodeFromString(Payload.serializer(), String(plain)) }
            .fold({ Opened(it, null) }, { Opened(null, tr("备份文件损坏")) })
    }

    /** 备份里有什么，确认导入时给用户看 */
    fun summary(p: Payload): String =
        tr("{0} 只宠物、{1} 萌点、{2} 条健康记录、{3} 条便签", p.config.pets.size, p.config.economy.points, p.private.water.size + p.private.meals.size + p.private.sleeps.size + p.private.moods.size, p.notes.notes.size) +
            if (p.notes.todos.isEmpty()) "" else tr("、{0} 条待办", p.notes.todos.size)

    /** 换成备份里的数据。宠物、萌点、设置、健康记录整个换掉（手机里的相册照片留着）；便签和待办只补上手机里没有的 */
    fun apply(p: Payload) {
        Store.replaceAll(AlbumPhotos.afterImport(p.config, Store.cfg).copy(focus = null, lastAlarmCheck = 0, snoozes = emptyList(), lastBackupAt = Time.now(), seenVersion = Store.cfg.seenVersion), p.private)
        if (p.notes.notes.isNotEmpty() || p.notes.todos.isNotEmpty()) Store.updateNotes { s ->
            val have = s.todos.map { it.id }.toSet()
            merge(s, p.notes.notes).copy(todos = s.todos + p.notes.todos.filter { it.id !in have })
        }
    }

    /** 备份里有、又在回收站里的便签：放回列表，图片和录音还在，不能再按过期删掉 */
    fun merge(old: com.mengding.app.data.NotesState, from: List<com.mengding.app.data.Note>): com.mengding.app.data.NotesState {
        val have = old.notes.map { it.id }.toSet()
        val add = from.filter { it.id !in have }
        val ids = add.map { it.id }.toSet()
        return old.copy(notes = old.notes + add, trash = old.trash.filterNot { it.note.id in ids })
    }

    private const val DAY = 86_400_000L

    /** 首页要不要提示备份：用了两周以上、30 天没备份过、上次点掉提示也过了两周 */
    fun shouldAsk(st: ConfigState, now: Long): Boolean {
        val since = st.pets.map { it.adoptedAt }.filter { it > 0 }.minOrNull() ?: return false
        return st.profile.onboarded && now - since > 14 * DAY && now - st.lastBackupAt > 30 * DAY && now - st.backupAskAt > 14 * DAY
    }
}
