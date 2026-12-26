package com.mengding.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mengding.app.data.Store
import com.mengding.app.logic.StyleShop
import com.mengding.app.logic.Time
import com.mengding.app.logic.tr

/** 去商店的「风格」一栏 */
fun openStyleShop() { Nav.shopCategory = "style"; Nav.stack.clear(); Nav.tab = "shop" }

private fun mmss(sec: Int) = "%d:%02d".format(java.util.Locale.ROOT, sec / 60, sec % 60)

/** 商店里的界面风格：小预览、价格、试用 */
@Composable
fun StyleShelf() {
    val toast = toaster()
    val cfg by Store.config.collectAsState()
    val trial by StyleTrial.run.collectAsState()
    var demo by remember { mutableStateOf<String?>(null) }
    var buying by remember { mutableStateOf<MdStyle?>(null) }
    Text(tr("给弹窗、按钮和图标换一种画风，买下永久能用。没买的每种每天能试用 {0} 次，每次 10 分钟。", StyleShop.TRIALS_A_DAY), fontSize = 12.sp, color = P.sub)
    Gap(10.dp)
    StyleGrid(cfg.settings.uiStyle, trial, { demo = it }) { st ->
        val left = StyleShop.trialsLeft(cfg, st.key, Time.todayStr())
        val trying = trial?.takeIf { it.key == st.key }
        when {
            StyleShop.owned(cfg, st.key) -> {
                val using = trial == null && cfg.settings.uiStyle == st.key
                MdButton({ toast(StyleTrial.use(st.key)) }, Modifier.fillMaxWidth().heightIn(min = 44.dp), enabled = !using,
                    role = if (using) MdRole.SECONDARY else MdRole.SOLID, contentPadding = PaddingValues(6.dp)) {
                    Text(if (using) tr("使用中") else tr("换上"), fontSize = 14.sp, maxLines = 1)
                }
            }
            else -> {
                PriceButton(StyleShop.price(st.key), Modifier.fillMaxWidth()) { if (cfg.economy.points < StyleShop.price(st.key)) toast(StyleTrial.buy(st.key)) else buying = st }
                Gap(4.dp)
                MdButton({ toast(StyleTrial.start(st.key)) }, Modifier.fillMaxWidth().heightIn(min = 44.dp), enabled = trying == null && left > 0,
                    role = MdRole.SECONDARY, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)) {
                    Text(if (trying != null) tr("试用中 {0}", mmss(trying.leftSec)) else if (left > 0) tr("试用（剩 {0} 次）", left) else tr("明天再试"),
                        fontSize = 13.sp, maxLines = 1, softWrap = false)
                }
            }
        }
    }
    buying?.let { st ->
        MdConfirm(tr("买下「{0}」？", st.name), tr("花 {0} 萌点，买下后永久能用，马上换上。", StyleShop.price(st.key)), tr("买下"), onDismiss = { buying = null }) {
            buying = null; toast(StyleTrial.buy(st.key))
        }
    }
    StyleDemo(demo) { demo = null }
}

/** 我的 → 界面主题：买过的点一下就换，没买的显示价格，点了去商店 */
@Composable
fun StylePicker() {
    val toast = toaster()
    val cfg by Store.config.collectAsState()
    val trial by StyleTrial.run.collectAsState()
    var demo by remember { mutableStateOf<String?>(null) }
    SectionTitle(tr("界面风格"))
    StyleGrid(cfg.settings.uiStyle, trial, { demo = it },
        onTap = { st -> if (StyleShop.owned(cfg, st.key)) toast(StyleTrial.use(st.key)) else openStyleShop() }) { st ->
        if (!StyleShop.owned(cfg, st.key)) Row(verticalAlignment = Alignment.CenterVertically) {
            PointsIcon(16.dp)
            Spacer(Modifier.width(3.dp))
            Text("${StyleShop.price(st.key)}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = P.ink)
            Spacer(Modifier.width(6.dp))
            Text(tr("去商店"), fontSize = 12.sp, color = P.mintDeep, maxLines = 1)
        }
    }
    StyleDemo(demo) { demo = null }
}

@Composable
private fun StyleGrid(saved: String, trial: StyleTrial.Run?, onDemo: (String) -> Unit, onTap: ((MdStyle) -> Unit)? = null, foot: @Composable ColumnScope.(MdStyle) -> Unit) {
    val now = trial?.key ?: saved
    MdStyles.all.sortedBy { StyleShop.price(it.key) }.chunked(2).forEach { row ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max).padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            row.forEach { st ->
                val sel = st.key == now
                Column(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(18.dp))
                        .border(if (sel) 2.dp else 1.dp, if (sel) P.mint else P.line, RoundedCornerShape(18.dp)).background(P.cream)
                        .then(if (onTap != null) Modifier.clickable { onTap(st) } else Modifier).padding(12.dp),
                ) {
                    // 迷你弹窗用它自己的画风，下面的按钮跟着现在的风格
                    // 只是张小样：不跟系统大字号走，窄屏再缩一点，免得字被切掉
                    val den = LocalDensity.current
                    val narrow = (LocalConfiguration.current.screenWidthDp / 390f).coerceIn(.75f, 1f)
                    CompositionLocalProvider(LocalMdStyle provides st, LocalDensity provides Density(den.density * narrow, 1f)) {
                        Column(Modifier.fillMaxWidth().padding(end = 5.dp, bottom = 5.dp).mdPanel(strong = true).padding(10.dp)) {
                            Text(tr("领取奖励？"), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = P.ink, maxLines = 1)
                            Gap(6.dp)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                MdSwitch(true, {})
                                Spacer(Modifier.weight(1f))
                                MdButton({ onDemo(st.key) }, Modifier.height(30.dp), role = MdRole.SOLID, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)) {
                                    Text(tr("看看"), fontSize = 12.sp, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                    Gap(8.dp)
                    Text(st.name, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = P.ink)
                    if (sel && onTap != null) Text(if (trial != null) tr("试用中 {0}", mmss(trial.leftSec)) else tr("使用中"), fontSize = 11.sp, color = P.mintDeep)
                    Spacer(Modifier.weight(1f))
                    Gap(6.dp)
                    foot(st)
                }
            }
        }
    }
}

/** 弹一个真的弹窗出来看看 */
@Composable
private fun StyleDemo(key: String?, onClose: () -> Unit) {
    key?.let { key ->
        CompositionLocalProvider(LocalMdStyle provides MdStyles.of(key)) {
            var on by remember { mutableStateOf(true) }
            var name by remember { mutableStateOf("") }
            var pickDate by remember { mutableStateOf(false) }
            MdDialog(
                onDismissRequest = { onClose() },
                title = { Text(tr("领取奖励？")) },
                text = {
                    Column {
                        Text(tr("今天的喝水任务完成啦，可以领 20 萌点。"))
                        Gap(10.dp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(tr("同时提醒明天"), Modifier.weight(1f)); MdSwitch(on, { on = it })
                        }
                        Gap(8.dp)
                        OutlinedTextField(name, { name = it.take(12) }, Modifier.fillMaxWidth(), label = { Text(tr("给奖励起个名字")) },
                            placeholder = { Text(tr("比如：小鱼干")) }, singleLine = true)
                        Gap(8.dp)
                        TextButton({ pickDate = true }) { Text(tr("看看日期选择")) }
                    }
                },
                confirmButton = { TextButton({ onClose(); MdToasts.show(tr("领取成功，萌点 +20")) }) { Text(tr("领取")) } },
                dismissButton = { TextButton({ onClose() }) { Text(tr("取消")) } },
            )
            if (pickDate) DateDialog({ pickDate = false }) { pickDate = false; MdToasts.show(tr("选了 {0}", it)) }
        }
    }
}

/** 1.2.0：老用户更新后（或导入旧备份后）说明一次 */
@Composable
fun StyleNoticeDialog() {
    val cfg by Store.config.collectAsState()
    val damage by Store.damage.collectAsState()
    if (cfg.styleShop?.notice != true || !cfg.profile.onboarded || damage != null || BadgeFx.queue.isNotEmpty()) return
    if (cfg.seenVersion != com.mengding.app.BuildConfig.VERSION_NAME) return   // 等「更新内容」先看完
    fun seen() = Store.update { it.copy(styleShop = it.styleShop?.copy(notice = false)) }
    MdDialog(
        onDismissRequest = { seen() },
        title = { Text(tr("界面风格搬进商店了")) },
        text = { Text(tr("现在默认是「清新线条」，免费用。奶油、漫画、像素三种要用萌点买，买下永久能用，也可以先免费试用。宠物、萌点和记录都没有变。")) },
        confirmButton = { TextButton({ seen(); openStyleShop() }) { Text(tr("去看看")) } },
        dismissButton = { TextButton({ seen() }) { Text(tr("知道了")) } },
    )
}
