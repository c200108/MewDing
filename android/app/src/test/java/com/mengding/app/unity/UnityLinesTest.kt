package com.mengding.app.unity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 场景里宠物说的话写在 Unity 脚本里，经 App 翻译：英文词条一句都不能少 */
class UnityLinesTest {
    @Test fun everySceneLineHasEnglish() {
        val dir = File("../../unity/Assets/Scripts/HD2D/RikaTown")
        val zh = Regex("[\\u4e00-\\u9fff]")
        val said = listOf("RikaPetBrain.cs", "RikaResident.cs", "RikaTownHomeBootstrap.cs").flatMap { f ->
            File(dir, f).readLines().filter { l -> listOf("Say?.Invoke(", "ShowBubble(", "UseSpot(", "PlayOnce(", "= new[] {").any { it in l } && "Debug." !in l }
                .flatMap { l -> Regex("\"([^\"$]*)\"").findAll(l).map { it.groupValues[1] }.filter { zh.containsMatchIn(it) } }
        }.toSet() - setOf("吃饭中", "喝水中", "玩毛线球", "萌点")      // 状态名和判断用的字，不显示
        assertTrue("至少读到 50 句，读到 ${said.size}", said.size >= 50)
        val en = File("src/main/assets/i18n/en.json").readText()
        assertEquals("没有英文的台词", emptyList<String>(), said.filter { "\"$it\":" !in en })
    }
}
