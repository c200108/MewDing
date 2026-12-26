package com.mengding.app.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 防冒用：清单里不能混进能控制手机的权限，也不能多开放组件 */
class GuardTest {
    private val manifest = File("src/main/AndroidManifest.xml").readText().replace(Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL), "")

    @Test fun noPermissionThatCanControlThePhone() {
        for (bad in listOf("ACCESSIBILITY_SERVICE", "DEVICE_ADMIN", "_SMS", "CALL_LOG", "READ_CONTACTS", "READ_PHONE", "CALL_PHONE", "MEDIA_PROJECTION",
            "QUERY_ALL_PACKAGES", "MANAGE_EXTERNAL_STORAGE", "NOTIFICATION_LISTENER", "PACKAGE_USAGE_STATS", "VPN_SERVICE", "INPUT_METHOD"))
            assertFalse("清单里不该有 $bad", manifest.contains(bad))
    }

    @Test fun onlyTheseAreOpenToOtherApps() {
        val open = Regex("<(activity|activity-alias|service|receiver|provider)\\s[^>]*>").findAll(manifest).map { it.value }.filter { "android:exported=\"true\"" in it }
            .map { Regex("android:name=\"([^\"]+)\"").find(it)!!.groupValues[1] }.filter { !it.startsWith(".Launcher") }.toSet()
        assertEquals(setOf(".MainActivity", ".notify.DrinkTile", ".HealthRationale"), open)
        assertTrue("健康数据说明页只许系统打开", manifest.contains("android.permission.START_VIEW_PERMISSION_USAGE"))
        assertTrue("快捷开关只许系统来连", manifest.contains("android.permission.BIND_QUICK_SETTINGS_TILE"))
    }

    @Test fun picksThirdPartyAccessibilityNames() {
        assertEquals(listOf("com.bad.help"), A11yWatch.packages("com.google.android.marvin.talkback/.TalkBackService:com.bad.help/.A:com.bad.help/.B"))
        assertTrue(A11yWatch.packages(null).isEmpty() && A11yWatch.packages("").isEmpty())
    }

    @Test fun certificateIsWellFormed() = assertEquals(32, Genuine.bytes(Genuine.CERT).size)

    @Test fun anrKeepsOnlyTheMainThread() {
        val t = "----- pid 1 -----\n\"Signal Catcher\" daemon\n  at a.b(C.java:1)\n\n\"main\" prio=5\n  | state=S\n  native: #00 pc 1\n  at x.y(Z.kt:2)\n\n\"other\"\n  at q.r(S.kt:3)\n"
        assertEquals("  native: #00 pc 1\n  at x.y(Z.kt:2)", CrashLog.mainThread(t.lineSequence()))
        assertNull(CrashLog.mainThread(sequenceOf("没有")))
    }
}
