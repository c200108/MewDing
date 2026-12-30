package com.mengding.app.ui

import androidx.compose.ui.graphics.Color
import com.mengding.app.R
import com.mengding.app.logic.tr

/**
 * 配色：按钮、选中态、进度条、图标里的主题色都跟着换，另外「我的」「关于」的头像用 logo。
 * 每种界面风格各记各的（ui/StyleLook.kt）。前五个代号就是 1.3.1 以前「界面主题」的代号，老用户的颜色直接带过来，不能改。
 */
data class UiTheme(
    val key: String,
    val name: String,
    val primary: Color,
    val primaryDeep: Color,
    val primarySoft: Color,
    /** 深色模式下的主色 */
    val darkPrimary: Color,
    val logo: Int,
    /** 白字按钮的底色：主色太浅、白字看不清的用深一点的 */
    val solid: Color = primary,
)

object Themes {
    val classic = UiTheme("classic", tr("薄荷绿"), Color(0xFF2FB38C), Color(0xFF1E8C6C), Color(0xFFD6F7EA), Color(0xFF6FDDB8), R.drawable.theme_classic_logo)

    val all = listOf(
        classic,
        UiTheme("a", tr("天空蓝"), Color(0xFF3F9DE0), Color(0xFF2A7BBE), Color(0xFFDDEFFC), Color(0xFF7DC0F2), R.drawable.theme_a_logo),
        UiTheme("b", tr("暖橘"), Color(0xFFEE8A3C), Color(0xFFC96A22), Color(0xFFFFE9D6), Color(0xFFF5AE72), R.drawable.theme_b_logo, solid = Color(0xFFE27C2B)),
        UiTheme("d", tr("蜂蜜黄"), Color(0xFFDBA712), Color(0xFF9C7404), Color(0xFFFFF3CC), Color(0xFFF0CB5C), R.drawable.theme_d_logo, solid = Color(0xFFBE8C06)),
        UiTheme("e", tr("薰衣草"), Color(0xFF8270E8), Color(0xFF6352C8), Color(0xFFECE8FD), Color(0xFFAFA2F5), R.drawable.theme_e_logo),
        UiTheme("pink", tr("樱花粉"), Color(0xFFE87795), Color(0xFFBD4D6C), Color(0xFFFFE1E8), Color(0xFFF7A9BE), R.drawable.theme_classic_logo),
    )

    fun of(key: String): UiTheme = all.firstOrNull { it.key == key } ?: classic
}
