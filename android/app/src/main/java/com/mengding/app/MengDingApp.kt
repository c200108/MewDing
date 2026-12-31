package com.mengding.app

import android.app.Application
import com.mengding.app.data.Store
import com.mengding.app.logic.PetSim
import com.mengding.app.logic.Time
import com.mengding.app.notify.Notifier
import com.mengding.app.notify.Reminders
import com.mengding.app.pet.Sprites

class MengDingApp : Application() {
    companion object {
        /** 没有界面 Context 的地方（小游戏结算等）响「叮」用 */
        lateinit var app: android.content.Context
    }

    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(AppLang.attach(base))
    }

    override fun onCreate() {
        super.onCreate()
        app = this
        com.mengding.app.logic.CrashLog.install(this)
        Store.init(this)
        com.mengding.app.logic.ScenePack.init(this)
        Sprites.init(this)
        com.mengding.app.logic.CareActions.installBowl(this)
        // 合规：用户同意《用户服务协议》《隐私政策》之前，不建通知渠道、不排闹钟、不启动任何服务
        if (com.mengding.app.logic.Consent.allowsBackground(this)) startServices(this)
    }

    /** 同意协议后才做的启动工作（冷启动时已同意就在 onCreate 里做；首次同意时由协议弹窗调用） */
    fun startServices(ctx: android.content.Context) {
        com.mengding.app.pet.PetVoice.warmUp(ctx)
        Notifier.channels(ctx)
        Store.update { PetSim.simulate(it, Time.now()) }
        // 先看有没有该响没响的（进程被杀、闹钟被清理），再重排
        if (Store.cfg.profile.onboarded) Reminders.checkMissed(ctx)
        Reminders.reschedule(ctx)
        com.mengding.app.notify.FocusTimer.resume(ctx)
        // 在线更新：已经装上的安装包缓存删掉
        com.mengding.app.logic.Updater.cleanup(ctx)
        // 便签视频：清掉没被任何便签用到的残留文件（后台做，不拖慢启动）
        Thread({
            // 回收站里超过 30 天的便签彻底删掉
            runCatching { com.mengding.app.logic.NoteTrash.purgeExpired() }
            runCatching { com.mengding.app.logic.NoteMedia.flushGone(ctx) }
            runCatching {
                val used = Store.notesNow.let { s -> s.notes + s.trash.map { it.note } }.flatMap { n -> n.blocks.mapNotNull { it.file } }.toSet()
                com.mengding.app.logic.NoteVideo.files.cleanOrphans(used)
            }
            runCatching { com.mengding.app.logic.PeriodPdf.clean(ctx) }
            // 便签分享生成的网页 / 网页包可能有几个 GB：放了一小时以上的删掉（对方 App 早就读完了）
            runCatching {
                val cutoff = System.currentTimeMillis() - 60 * 60_000L
                java.io.File(ctx.cacheDir, "share").takeIf { it.isDirectory && it.lastModified() < cutoff }?.deleteRecursively()
            }
        }, "video-clean").start()
    }
}
