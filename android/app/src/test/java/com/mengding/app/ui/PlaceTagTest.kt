package com.mengding.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 首页地点名字什么时候隐去 */
class PlaceTagTest {
    private fun stay(reader: Boolean = false, pressed: Boolean = false, mapOpen: Boolean = false, moving: Boolean = false, covered: Boolean = false) =
        PlaceTag.stay(reader, pressed, mapOpen, moving, covered)

    @Test fun hidesThreeSecondsAfterTheLastTouch() = assertEquals(3000L, stay())

    @Test fun staysWhileSomethingNeedsIt() {
        assertNull("开着读屏", stay(reader = true)); assertNull("正按着名字", stay(pressed = true)); assertNull("开着地图", stay(mapOpen = true))
        assertNull("正拖着场景", stay(moving = true)); assertNull("场景还没露出来", stay(covered = true))
    }

    @Test fun tappingShowsItButScrollingHomeDoesNot() {
        assertEquals(PlaceTag.Use.TAP, PlaceTag.end(DragIntent.Undecided, cancelled = false))
        assertEquals(PlaceTag.Use.NONE, PlaceTag.end(DragIntent.Scroll, cancelled = false))
        assertEquals("首页抢走了手势", PlaceTag.Use.NONE, PlaceTag.end(DragIntent.Undecided, cancelled = true))
    }

    /** 拖完、缩放完从松手起再数 3 秒 */
    @Test fun draggingCountsFromTheEnd() {
        assertEquals(PlaceTag.Use.TAP, PlaceTag.end(DragIntent.Camera, cancelled = false))
        assertEquals("拖到一半被打断也要重新开始数", PlaceTag.Use.TAP, PlaceTag.end(DragIntent.Camera, cancelled = true))
    }
}
