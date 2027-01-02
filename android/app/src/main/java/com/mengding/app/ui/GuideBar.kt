package com.mengding.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mengding.app.logic.tr
import com.mengding.app.unity.Guide
import com.mengding.app.unity.UnityHost
import kotlin.math.roundToInt

/** 带路时场景下面的小条：往哪边走、去哪、还剩几米；你自己动手以后可以叫它接着走 */
@Composable
fun GuideBar(modifier: Modifier = Modifier) {
    val goal = Guide.goal ?: return
    if (UnityHost.trip != null) return
    val shape = RoundedCornerShape(14.dp); val gold = Color(0xFFE8BE68)
    Row(modifier.background(Color(0xE62A2233), shape).border(1.5.dp, gold, shape).padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(22.dp)) {
            rotate(90 - Guide.angle) {
                val w = size.width
                drawPath(Path().apply { moveTo(w * .5f, w * .06f); lineTo(w * .88f, w * .9f); lineTo(w * .5f, w * .7f); lineTo(w * .12f, w * .9f); close() }, gold)
                drawCircle(Color(0x33FFFFFF), w * .5f, Offset(w / 2, w / 2))
            }
        }
        Column(Modifier.padding(horizontal = 9.dp).widthIn(max = 168.dp)) {
            Text(if (goal.name.isEmpty()) tr("去标好的地方") else tr("去{0}", tr(goal.name)), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val m = Guide.left.roundToInt()
            Text(if (Guide.plan == null) tr("正在找路…") else if (Guide.auto) tr("还有 {0} 米", m) else tr("还有 {0} 米，跟着爪印走", m), color = Color(0xFFDDE2F6), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (!Guide.auto) BarButton(tr("接着走"), true) { Guide.resume() }
        BarButton(tr("停下"), false) { Guide.stop() }
    }
}

@Composable
private fun BarButton(text: String, main: Boolean, onClick: () -> Unit) {
    Text(text, Modifier.padding(start = 4.dp).background(if (main) Color(0xFFF6C542) else Color(0x33FFFFFF), RoundedCornerShape(11.dp)).clickable(onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 9.dp), color = if (main) Color(0xFF2A2233) else Color.White, fontSize = 13.sp, maxLines = 1)
}
