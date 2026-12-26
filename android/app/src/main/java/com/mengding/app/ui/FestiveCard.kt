package com.mengding.app.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.mengding.app.data.ConfigState
import com.mengding.app.data.Store
import com.mengding.app.logic.Festive
import com.mengding.app.logic.tr
import com.mengding.app.pet.Outfits

/** 今天的节日；用户关了「节日装扮」就当没有 */
@Composable
internal fun festiveToday(cfg: ConfigState, day: java.time.LocalDate): Festive.Day? =
    remember(cfg.settings.festive, cfg.profile, cfg.pets.map { it.id to it.adoptedAt }, day) { if (cfg.settings.festive) Festive.of(cfg, day) else null }

/** 春节、生日当天：场景下面出一个领取限定帽子的按钮，领过就没了 */
@Composable
internal fun FestiveGift(cfg: ConfigState, fest: Festive.Day?) {
    val ctx = LocalContext.current
    val gift = remember(fest?.key) { fest?.let { f -> Outfits.all(ctx).firstOrNull { it.festival == f.key } } } ?: return
    if (gift.key in cfg.economy.ownedOutfits) return
    Gap(10.dp)
    GhostButton(tr("领取节日限定：{0}", gift.name), Modifier.fillMaxWidth(), icon = Ic.Gift) {
        Store.update { Festive.claim(it, gift.key, gift.festival) }
        MdToasts.show(tr("领到了，去换装里看看"))
    }
}
