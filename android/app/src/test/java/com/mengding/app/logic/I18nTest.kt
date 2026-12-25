package com.mengding.app.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 多语言：代码里每一句 tr("中文") 都要在英文表里有译文，占位符要对得上 */
class I18nTest {
    private val pair = Regex("\"((?:[^\"\\\\]|\\\\.)*)\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
    private val call = Regex("\\btr\\(\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
    private val slot = Regex("\\{\\d+\\}")

    private fun unescape(s: String) = Regex("\\\\(u[0-9a-fA-F]{4}|.)").replace(s) {
        val e = it.groupValues[1]
        when {
            e.length == 5 -> e.substring(1).toInt(16).toChar().toString()
            e == "n" -> "\n"
            e == "t" -> "\t"
            e == "r" -> "\r"
            else -> e
        }
    }

    private val en: Map<String, String> by lazy {
        pair.findAll(File("src/main/assets/i18n/en.json").readText())
            .associate { unescape(it.groupValues[1]) to unescape(it.groupValues[2]) }
    }

    @Test
    fun everyTextInCodeHasEnglish() {
        val missing = File("src/main/java").walk().filter { it.extension == "kt" }
            .flatMap { f -> call.findAll(f.readText()).map { unescape(it.groupValues[1]) } }
            .filter { it !in en }.distinct().toList()
        assertTrue("en.json 缺译文：$missing", missing.isEmpty())
    }

    @Test
    fun placeholdersMatch() {
        en.forEach { (zh, text) ->
            assertEquals(zh, slot.findAll(zh).map { it.value }.toSet(), slot.findAll(text).map { it.value }.toSet())
        }
    }

    @Test
    fun englishChangelogCoversEveryVersion() {
        fun versions(f: String) = Changelog.parse(File("src/main/assets/$f").readText()).map { it.version }
        assertEquals(versions("changelog.md"), versions("changelog_en.md"))
    }
}
