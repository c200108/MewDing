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
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.unit.sp
import com.mengding.app.data.Store
import com.mengding.app.logic.AlbumPhotos
import com.mengding.app.logic.Photo
import com.mengding.app.logic.tr
import com.mengding.app.unity.UnityHost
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
    var saving by remember { mutableStateOf(false) }   // 存的时候再点一下不会存两张
    val at = remember(shot) { UnityHost.photoAt }
    val coord = Store.config.collectAsState().value.settings.photoCoord
    val line = Photo.caption(caption, at.takeIf { coord })
    LaunchedEffect(shot, frame, line) { out = withContext(Dispatchers.Default) { runCatching { Photo.render(shot, frame, line) }.getOrNull() } }
    MdDialog(
        onDismissRequest = { if (!saving) onClose() },
        title = { Text(tr("拍好了")) },
        text = {
            val high = LocalConfiguration.current.screenHeightDp
            val picks = @Composable { Photo.Frame.entries.forEach { f -> Pill(Photo.nameOf(f), frame == f) { frame = f } } }
            // 没带宠物时没有坐标，开关也不出现
            val coordRow = @Composable {
                if (at != null) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("显示位置坐标"), Modifier.weight(1f), fontSize = 14.sp, color = P.ink)
                    MdSwitch(coord, onChange = { on -> Store.update { it.copy(settings = it.settings.copy(photoCoord = on)) } })
                }
            }
            // 横屏很矮：照片在左，相框排在右边，不然挤成一条
            if (high < 480) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    out?.let { Image(it.asImageBitmap(), tr("照片预览"), Modifier.fillMaxWidth().heightIn(max = (high * .44f).dp), contentScale = ContentScale.Fit) }
                }
                Column(Modifier.width(176.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { picks() }
                    Gap(8.dp)
                    coordRow()
                }
            } else Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                out?.let { Image(it.asImageBitmap(), tr("照片预览"), Modifier.fillMaxWidth().heightIn(max = (high * .42f).dp), contentScale = ContentScale.Fit) }
                Gap(10.dp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { picks() }
                Gap(8.dp)
                coordRow()
            }
        },
        confirmButton = {
            TextButton({ val b = out ?: return@TextButton; saving = true; val title = tr("在{0}拍的照片", UnityHost.sceneTitle()); scope.launch {
                // 系统相册存好了，再给回忆相册留一份；后一步没成不影响前面那张
                val ok = withContext(Dispatchers.IO) { Photo.save(ctx, b) }
                val kept = if (ok) withContext(Dispatchers.IO) { AlbumPhotos.save(ctx, b, title) } else null
                MdToasts.show(when (kept) {
                    null -> tr("没存成，看看手机存储是不是满了")
                    AlbumPhotos.Saved.OK -> tr("存好了，系统相册和回忆相册里都有")
                    AlbumPhotos.Saved.FULL -> tr("系统相册存好了。回忆相册满 {0} 张了，先去删几张", AlbumPhotos.MAX)
                    AlbumPhotos.Saved.FAILED -> tr("系统相册存好了，回忆相册没放进去")
                })
                saving = false
                if (ok) onClose()
            } }, enabled = out != null && !saving) { Text(tr("存到相册")) }
        },
        dismissButton = {
            TextButton({ val b = out ?: return@TextButton; scope.launch {
                withContext(Dispatchers.IO) { Photo.shareIntent(ctx, b) }?.let { i -> runCatching { ctx.startActivity(i) } } ?: MdToasts.show(tr("分享不了，换个方式试试"))
            } }, enabled = out != null) { Text(tr("分享")) }
        },
    )
}
