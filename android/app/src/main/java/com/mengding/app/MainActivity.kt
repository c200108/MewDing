package com.mengding.app

import com.mengding.app.logic.tr

import android.content.Intent
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mengding.app.data.Store
import com.mengding.app.logic.PetSim
import com.mengding.app.logic.Time
import com.mengding.app.notify.Reminders
import com.mengding.app.pet.FloatingPet
import com.mengding.app.pet.PetService
import com.mengding.app.ui.AppRoot
import com.mengding.app.ui.MengDingTheme
import com.mengding.app.ui.Nav
import com.mengding.app.unity.UnityHost
import com.mengding.app.widget.Refresh

class MainActivity : ComponentActivity() {
    var unlocked by mutableStateOf(false)
    private var pausedAt = 0L

    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(com.mengding.app.AppLang.wrap(base))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)
        setContent { MengDingTheme { AppRoot(this) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(i: Intent?) {
        if (i?.action == "android.intent.action.VIEW_PERMISSION_USAGE") { Nav.stack.clear(); Nav.go("policy"); return }
        i?.getStringExtra("tab")?.let {
            Nav.stack.clear()
            Nav.todo = it == "todo"
            if (it == "todo") { Nav.tab = "home"; Nav.go("notes") }
            else if (it in setOf("notes", "games", "room", "focus", "soothe")) { Nav.tab = "home"; Nav.go(it) } else Nav.tab = it
        }
        i?.getStringExtra("shop")?.let { Nav.shopCategory = it }
        i?.getStringExtra("note")?.let { if (Store.notesNow.notes.any { n -> n.id == it }) Nav.stack.add("note:$it") }
    }

    override fun onResume() {
        super.onResume()
        // 存储满时没存上的记录：清出空间回来就补存
        if (Store.saveFailed.value) Store.retrySave()
        if (com.mengding.app.logic.Consent.allowsBackground(this)) Store.update { PetSim.simulate(it, Time.now()) }
        // 打开 App 时，之前"收起"的悬浮宠物恢复显示
        if (FloatingPet.hiddenByUser) { FloatingPet.hiddenByUser = false; PetService.instance?.applySettings() }
        if (Store.cfg.profile.onboarded && com.mengding.app.logic.Consent.allowsBackground(this)) {
            PetService.sync(this)
            Reminders.checkMissed(this)
            Reminders.reschedule(this)
            Refresh.all(this)
        }
        if (Store.cfg.settings.privacyLock && unlocked && Time.now() - pausedAt > 60_000 && pausedAt > 0) unlocked = false
        if (Time.now() - pausedAt > 60_000) com.mengding.app.ui.PeriodLock.open = false
        UnityHost.onActivityResume(this)
        com.mengding.app.ui.MdToasts.front = true
    }

    override fun onPause() {
        super.onPause()
        pausedAt = Time.now()
        UnityHost.onActivityPause()
        com.mengding.app.ui.MdToasts.front = false
    }

    override fun onStop() {
        super.onStop()
        Store.flush()   // 退到后台，进程随时可能被系统收走：没写完的先写完
        if (Store.saveFailed.value) Store.retrySave()   // 之前没存上的，走之前再试一次
    }

    // 首页 3D 小屋需要知道窗口焦点、屏幕配置和内存紧张
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        UnityHost.onWindowFocus(hasFocus)
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        UnityHost.onConfiguration(newConfig)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        UnityHost.onTrimMemory(level)
    }

    /** 隐私锁：指纹/面容，或者手机锁屏密码 */
    fun authenticate() {
        if (!canVerify()) {
            com.mengding.app.ui.MdToasts.show(tr("手机没有设置锁屏密码，隐私锁暂时不起作用"))
            unlocked = true
            return
        }
        verify(tr("解锁萌叮")) { unlocked = true }
    }

    /** 手机上有没有能用的指纹、面容或锁屏密码 */
    fun canVerify(): Boolean {
        val bm = getSystemService(BiometricManager::class.java)
        return BiometricManager.BIOMETRIC_SUCCESS == if (Build.VERSION.SDK_INT >= 30)
            bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
        else @Suppress("DEPRECATION") bm.canAuthenticate()
    }

    fun verify(title: String, onOk: () -> Unit) {
        val b = BiometricPrompt.Builder(this).setTitle(title).setSubtitle(tr("验证身份后查看你的记录"))
        if (Build.VERSION.SDK_INT >= 30) {
            b.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
        } else {
            @Suppress("DEPRECATION") b.setDeviceCredentialAllowed(true)
        }
        b.build().authenticate(CancellationSignal(), mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) = onOk()
        })
    }
}
