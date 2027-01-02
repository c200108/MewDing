package com.mengding.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import com.mengding.app.logic.tr

/**
 * 记一餐：写吃了什么（可以空着），时间默认是那一餐的设定时间。首页打卡、补填，和「改记录」里的补记、修改共用。
 * canEditTime = 能自己改时间（改记录里）；onSave(时间, 吃了什么)
 */
@Composable
fun MealDialog(title: String, time: String, note: String, canEditTime: Boolean, saveLabel: String, onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var hm by remember { mutableStateOf(time) }
    var text by remember { mutableStateOf(note) }
    var picking by remember { mutableStateOf(false) }
    // 选时间的弹窗关掉后回到这里，写到一半的字还在
    if (picking) { TimeDialog(hm, tr("时间"), onDismiss = { picking = false }) { hm = it; picking = false }; return }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(text, { text = it.take(40) }, label = { Text(tr("吃了什么（可不填）")) }, singleLine = true)
                Gap()
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("时间记在 {0}", hm), Modifier.weight(1f), fontSize = 13.sp, color = P.sub)
                    if (canEditTime) TextButton({ picking = true }) { Text(tr("改时间")) }
                }
            }
        },
        confirmButton = { TextButton({ onSave(hm, text.trim()) }) { Text(saveLabel) } },
        dismissButton = { TextButton(onDismiss) { Text(tr("取消")) } },
    )
}
