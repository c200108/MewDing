package com.mengding.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mengding.app.AppLang
import com.mengding.app.logic.tr

/** 语言名用各自的语言写，看不懂当前界面的人也找得到 */
private fun languageName(setting: String): String = when (setting) {
    AppLang.ZH -> "简体中文"
    AppLang.EN -> "English"
    else -> tr("跟随系统")
}

/** 「界面主题」页最上面选语言 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LanguageCard() {
    val ctx = LocalContext.current
    val now = AppLang.setting(ctx)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(AppLang.SYSTEM, AppLang.ZH, AppLang.EN).forEach { k ->
            Pill(languageName(k), now == k) { if (now != k) switchLanguage(ctx, k) }
        }
    }
    Text(tr("切换后萌叮会重新打开一次。跟随系统时，中文手机显示中文，其他显示英文。"),
        Modifier.padding(top = 8.dp), fontSize = 12.sp, color = P.sub)
}

private fun switchLanguage(ctx: android.content.Context, lang: String) {
    AppLang.save(ctx, lang)
    // 安卓 13 起顺手告诉系统，桌面图标名、小组件名也跟着换
    if (android.os.Build.VERSION.SDK_INT >= 33) {
        ctx.getSystemService(android.app.LocaleManager::class.java)?.applicationLocales =
            if (lang == AppLang.SYSTEM) android.os.LocaleList.getEmptyLocaleList() else android.os.LocaleList.forLanguageTags(if (lang == AppLang.ZH) "zh-CN" else "en")
    }
    // 文字在进程启动时定下，重启进程最稳：宠物服务、通知渠道名也一起换
    ctx.startActivity(android.content.Intent(ctx, com.mengding.app.MainActivity::class.java)
        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK))
    Runtime.getRuntime().exit(0)
}
