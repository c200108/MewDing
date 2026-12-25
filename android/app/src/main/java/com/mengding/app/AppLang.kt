package com.mengding.app

import android.content.Context
import android.content.res.Configuration
import com.mengding.app.logic.I18n
import org.json.JSONObject
import java.util.Locale

/** 语言设置。单独存在 SharedPreferences 里：要赶在读任何配置和界面之前定下来 */
object AppLang {
    const val SYSTEM = "system"
    const val ZH = "zh"
    const val EN = "en"

    private const val PREFS = "lang"

    fun setting(ctx: Context): String = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("lang", SYSTEM) ?: SYSTEM

    /** 实际生效的语言：跟随系统时，中文系统用中文，其他用英文 */
    var current: String = ZH
        private set

    fun save(ctx: Context, lang: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("lang", lang).commit()
    }

    private fun resolve(setting: String): String = when (setting) {
        ZH, EN -> setting
        else -> if (android.content.res.Resources.getSystem().configuration.locales[0].language == "zh") ZH else EN
    }

    /** 在 Application.attachBaseContext 里调用；返回带正确资源语言的 Context */
    fun attach(base: Context): Context {
        current = resolve(setting(base))
        I18n.table = if (current == EN) load(base, EN) else emptyMap()
        return wrap(base)
    }

    /** 让布局里的 @string、日期格式跟着语言走；Activity 和 Service 的 attachBaseContext 也要套 */
    fun wrap(base: Context): Context {
        val locale = if (current == EN) Locale.ENGLISH else Locale.SIMPLIFIED_CHINESE
        Locale.setDefault(locale)
        // 只改语言，别的都留空跟着系统走。整份抄过来的话，屏幕宽高和方向会停在启动那一刻，横屏时弹窗还按竖屏排
        val config = Configuration()
        config.fontScale = 0f                    // 0 = 不改；默认的 1 会盖掉系统字号
        config.setLocale(locale)
        return base.createConfigurationContext(config)
    }

    private fun load(ctx: Context, lang: String): Map<String, String> = runCatching {
        val o = JSONObject(ctx.assets.open("i18n/$lang.json").bufferedReader().use { it.readText() })
        buildMap { o.keys().forEach { put(it, o.getString(it)) } }
    }.getOrDefault(emptyMap())
}
