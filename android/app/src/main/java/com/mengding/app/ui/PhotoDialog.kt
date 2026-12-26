package com.mengding.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.mengding.app.logic.Photo
import com.mengding.app.logic.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 拍好以后选相框，存相册或分享 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhotoDialog(shot: Bitmap, caption: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var frame by remember { mutableStateOf(Photo.Frame.WHITE) }
    var out by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(shot, frame, caption) { out = withContext(Dispatchers.Default) { runCatching { Photo.render(shot, frame, caption) }.getOrNull() } }
    MdDialog(
        onDismissRequest = onClose,
        title = { Text(tr("拍好了")) },
        text = {
            val high = LocalConfiguration.current.screenHeightDp
            val picks = @Composable { Photo.Frame.entries.forEach { f -> Pill(Photo.nameOf(f), frame == f) { frame = f } } }
            // 横屏很矮：照片在左，相框排在右边，不然挤成一条
            if (high < 480) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    out?.let { Image(it.asImageBitmap(), tr("照片预览"), Modifier.fillMaxWidth().heightIn(max = (high * .44f).dp), contentScale = ContentScale.Fit) }
                }
                FlowRow(Modifier.width(176.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { picks() }
            } else Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                out?.let { Image(it.asImageBitmap(), tr("照片预览"), Modifier.fillMaxWidth().heightIn(max = (high * .42f).dp), contentScale = ContentScale.Fit) }
                Gap(10.dp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { picks() }
            }
        },
        confirmButton = {
            TextButton({ val b = out ?: return@TextButton; scope.launch {
                val ok = withContext(Dispatchers.IO) { Photo.save(ctx, b) }
                MdToasts.show(if (ok) tr("存到相册的「MewDing」里了") else tr("没存成，看看手机存储是不是满了"))
                if (ok) onClose()
            } }, enabled = out != null) { Text(tr("存到相册")) }
        },
        dismissButton = {
            TextButton({ val b = out ?: return@TextButton; scope.launch {
                withContext(Dispatchers.IO) { Photo.shareIntent(ctx, b) }?.let { i -> runCatching { ctx.startActivity(i) } } ?: MdToasts.show(tr("分享不了，换个方式试试"))
            } }, enabled = out != null) { Text(tr("分享")) }
        },
    )
}
