package com.mengding.app.logic

import android.content.Context
import android.content.pm.PackageManager
import com.mengding.app.BuildConfig

/**
 * 手机上开着的第三方无障碍程序。开了无障碍的程序能看屏幕内容、替人点击，冒充客服的骗子常骗人开这个。
 * 只读系统设置里公开的名单（不需要权限、不联网），在「权限与提醒保障」里说一声；不拦、不判断好坏。
 */
object A11yWatch {
    private val readers = listOf("com.google.android.marvin.talkback", "com.samsung.android.accessibility", "com.android.talkback", "com.dianming.phoneapp", "com.bjbyhd.")

    /** 从系统设置的「包名/服务名:包名/服务名」里挑出包名，去掉常见读屏 */
    fun packages(raw: String?): List<String> = raw.orEmpty().split(':').map { it.substringBefore('/').trim() }
        .filter { p -> p.isNotEmpty() && readers.none { p.startsWith(it) } }.distinct()

    /** 给人看的名字；系统自带的不提，查不到名字的给包名 */
    fun others(ctx: Context): List<String> = runCatching {
        packages(android.provider.Settings.Secure.getString(ctx.contentResolver, android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)).filter { it != ctx.packageName }.mapNotNull { p ->
            val a = runCatching { ctx.packageManager.getApplicationInfo(p, 0) }.getOrNull() ?: return@mapNotNull p
            if (a.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM != 0) null else ctx.packageManager.getApplicationLabel(a).toString()
        }
    }.getOrDefault(emptyList())
}

/**
 * 认一下现在这个包是不是用官方证书签的。被人改过再打包的，签名一定不一样。
 * 只提示、并停掉在线更新和备份导入，不锁 App、不删数据。
 * 这只能提高冒用的难度：改包的人也可以把这段检查删掉，所以下载来源可靠才是根本。
 */
object Genuine {
    /** 官方证书的 SHA-256（公开信息，不是密钥）。开发版和正式版用同一张 */
    const val CERT = "1ab8c1775ccc0bf3cfb683b8a22382bdc260a48e9cb452f2a2c28c21516ea57f"

    fun bytes(hex: String): ByteArray = hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    @Volatile private var known: Boolean? = null

    /** 系统一时答不上来就当是官方的，不冤枉正常用户；这一次不记结果，下次再问 */
    fun official(ctx: Context): Boolean {
        if (BuildConfig.DEBUG) return true
        known?.let { return it }
        return runCatching {
            ctx.packageManager.hasSigningCertificate(ctx.packageName, bytes(CERT), PackageManager.CERT_INPUT_SHA256)
        }.onSuccess { known = it }.getOrDefault(true)
    }
}
