package com.mengding.app.ui

import com.mengding.app.logic.tr

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mengding.app.logic.Backup

/**
 * 选备份文件 → 输密码 → 看里面有什么 → 确认。返回「开始选文件」的函数；确认后才调 onPicked，这之前不动任何数据。
 * warn：确认框里的提醒（会覆盖什么）
 */
@Composable
fun rememberBackupImport(warn: String, onPicked: (Backup.Payload) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val toast = toaster()
    var file by remember { mutableStateOf<ByteArray?>(null) }
    var payload by remember { mutableStateOf<Backup.Payload?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            file = runCatching { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
            if (file == null) toast(tr("读不了这个文件"))
        }
    }
    file?.let { data ->
        var pw by remember(data) { mutableStateOf("") }
        var error by remember(data) { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { file = null },
            title = { Text(tr("输入备份密码")) },
            text = {
                Column {
                    OutlinedTextField(pw, { pw = it; error = null }, singleLine = true, label = { Text(tr("导出时设的密码")) },
                        visualTransformation = PasswordVisualTransformation())
                    DialogError(error)
                }
            },
            confirmButton = {
                TextButton({
                    val r = Backup.open(data, pw)
                    // 密码不对就留在这个框里重输，不用再选一次文件
                    if (r.payload != null) { payload = r.payload; file = null } else error = r.error ?: tr("读不了这个文件")
                }) { Text(tr("下一步")) }
            },
            dismissButton = { TextButton({ file = null }) { Text(tr("取消")) } },
        )
    }
    payload?.let { p ->
        MdConfirm(tr("导入这份备份？"), tr("里面有 {0}。\n{1}", Backup.summary(p), warn), tr("导入"), onDismiss = { payload = null }) {
            payload = null; onPicked(p)
        }
    }
    // 不是官方签名的包：不让它读到备份里的健康记录
    return { if (com.mengding.app.logic.Genuine.official(ctx)) launcher.launch(arrayOf("*/*")) else toast(tr("这不是官方安装包，导入备份已经停用")) }
}

/** 输入框下面的出错说明。弹窗里别用轻提示：它在页面底部，会被键盘挡住 */
@Composable
fun DialogError(text: String?) {
    if (text != null) Text(text, Modifier.padding(top = 6.dp), fontSize = 13.sp, color = P.danger)
}
