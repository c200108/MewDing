package com.mengding.app.notify

import com.mengding.app.logic.tr

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import com.mengding.app.MainActivity
import com.mengding.app.data.Store
import com.mengding.app.logic.Actions
import com.mengding.app.logic.Consent

/** 下拉快捷开关「喝一杯」：点一下记一杯默认的量 */
class DrinkTile : TileService() {
    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(com.mengding.app.AppLang.wrap(base))
    }

    override fun onStartListening() = refresh()

    override fun onClick() {
        // 还没同意协议、没走完引导：不记数据，打开 App
        if (!Consent.allowsBackground(this) || !Store.cfg.profile.onboarded) { openApp(); return }
        val msg = Actions.drink(this).also { Store.flush() }.let { if (Store.saveFailed.value) com.mengding.app.ui.SAVE_FAILED else it }
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        refresh()
    }

    private fun refresh() {
        val t = qsTile ?: return
        val ready = Consent.allowsBackground(this) && Store.cfg.profile.onboarded
        val st = Store.cfg.settings
        val total = if (ready) Actions.todayWater() else 0
        t.state = if (ready && total >= st.waterGoalMl) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        t.label = tr("喝一杯")
        t.subtitle = if (ready) "$total / ${st.waterGoalMl}ml" else tr("先打开萌叮")
        t.updateTile()
    }

    @Suppress("DEPRECATION")
    @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openApp() {
        val i = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 7101, i, PendingIntent.FLAG_IMMUTABLE))
        else startActivityAndCollapse(i)
    }
}
