package com.mengding.app.ui

import android.os.Build
import android.view.View
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import com.mengding.app.logic.Genuine
import com.mengding.app.logic.tr
import java.util.WeakHashMap

/** 正在一个敏感页面里。页面里弹出的对话框是另一个窗口，也要跟着保护 */
val LocalSensitive = compositionLocalOf { false }

/**
 * 敏感页面（隐私锁、备份、注销、经期、关心 TA、心情……）的保护：
 *  - 有别的 App 的窗口盖在手指下面时，这一下点击不算数，防止被悬浮窗骗着点；
 *  - 安卓 14 起，页面内容只给系统认得的无障碍工具（读屏等）看，其他打着无障碍旗号的服务读不到、也点不了。
 */
@Composable
fun Sensitive(content: @Composable () -> Unit) = CompositionLocalProvider(LocalSensitive provides true) {
    GuardWindow()
    content()
}

@Composable
fun GuardWindow() {
    val root = LocalView.current.rootView
    DisposableEffect(root) {
        WindowGuard.hold(root)
        onDispose { WindowGuard.release(root) }
    }
}

/** 从一个敏感页跳到另一个时，新页先进、旧页后走，所以要数着人头，不能一走就撤 */
private object WindowGuard {
    private val held = WeakHashMap<View, Int>()

    fun hold(v: View) { val n = (held[v] ?: 0) + 1; held[v] = n; if (n == 1) set(v, true) }
    fun release(v: View) { val n = (held[v] ?: 1) - 1; if (n <= 0) { held.remove(v); set(v, false) } else held[v] = n }

    private fun set(v: View, on: Boolean) {
        v.filterTouchesWhenObscured = on
        if (Build.VERSION.SDK_INT >= 34) v.setAccessibilityDataSensitive(if (on) View.ACCESSIBILITY_DATA_SENSITIVE_YES else View.ACCESSIBILITY_DATA_SENSITIVE_AUTO)
    }
}

/** 签名不是官方的：每次打开说一次 */
@Composable
fun NotOfficialDialog() {
    val ctx = LocalContext.current
    val bad = remember { !Genuine.official(ctx) }
    var seen by remember { mutableStateOf(false) }
    if (!bad || seen) return
    MdDialog(
        onDismissRequest = {},
        title = { Text(tr("这不是官方安装包")) },
        text = {
            Column {
                Text(tr("这个萌叮被别人改过再打包，可能不安全。请不要在里面填写个人信息，也不要给它开无障碍、悬浮窗这类权限。"))
                Text(tr("建议先导出备份，再到萌叮的 GitHub 页面下载官方版。在线更新和导入备份已经停用。"))
            }
        },
        confirmButton = { TextButton({ seen = true }) { Text(tr("知道了")) } },
    )
}
