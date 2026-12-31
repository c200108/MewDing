package com.mengding.app.logic

import com.mengding.app.data.ConfigState
import com.mengding.app.data.PetMemory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class AlbumPhotosTest {
    private fun photo(i: Int, pet: String = "a") = PetMemory("photo|$i.jpg", i.toLong(), pet, pet, "cat", "照片", photo = "$i.jpg")
    private fun text(i: Int) = PetMemory("a|$i", i.toLong(), "a", "a", "cat", "文字")
    private fun st(vararg m: PetMemory) = ConfigState(album = m.toList())

    @Test fun fullAlbumTakesNoMoreAndKeepsOldOnes() {
        val almost = ConfigState(album = (1 until AlbumPhotos.MAX).map { photo(it) } + text(1))
        val full = AlbumPhotos.added(almost, photo(900))
        assertNotNull("文字回忆不占照片的名额", full); assertEquals(AlbumPhotos.MAX, AlbumPhotos.count(full!!))
        assertNull(AlbumPhotos.added(full, photo(901)))
        assertNotNull("删一张又能放", AlbumPhotos.added(AlbumPhotos.removed(full, "photo|1.jpg"), photo(901)))
    }

    @Test fun trimmingOnlyDropsOldestText() {
        val all = listOf(photo(1)) + (1..PetGrowth.KEEP + 2).map { text(it) } + photo(2)
        val t = PetGrowth.trim(all)
        assertEquals(PetGrowth.KEEP + 2, t.size); assertEquals(2, t.count { it.photo.isNotEmpty() })
        assertEquals("a|3", t.first { it.photo.isEmpty() }.key)
        assertSame(t, PetGrowth.trim(t))
    }

    @Test fun onlyPhotosCanBeDeleted() {
        val s = st(text(1), photo(2))
        assertEquals(listOf(text(1)), AlbumPhotos.removed(s, "photo|2.jpg").album)
        assertEquals(s, AlbumPhotos.removed(s, "a|1"))
    }

    @Test fun backupLeavesPhotosOnThePhone() {
        val phone = st(text(1), photo(2)); val backup = st(text(3), photo(4))
        assertEquals(listOf(text(1)), AlbumPhotos.without(phone).album)
        assertEquals("备份里的文字回忆 + 手机上的照片", listOf(text(3), photo(2)), AlbumPhotos.afterImport(backup, phone).album)
    }

    @Test fun photosSortWithTextAndPetlessOnesShowEverywhere() {
        val s = st(text(1), photo(2), photo(3, "b"), photo(4, ""))
        assertEquals(listOf(4L, 2L, 1L), PetGrowth.shown(s, "a").map { it.t })
        assertEquals(listOf(4L, 3L), PetGrowth.shown(s, "b").map { it.t })
        assertEquals(4, PetGrowth.shown(s, null).size)
    }

    @Test fun sizes() {
        assertEquals(1280 to 576, AlbumPhotos.fit(2400, 1080)); assertEquals(576 to 1280, AlbumPhotos.fit(1080, 2400))
        assertEquals("小图不放大", 800 to 600, AlbumPhotos.fit(800, 600))
        assertEquals(4, AlbumPhotos.sample(1280, 576, 240)); assertEquals(1, AlbumPhotos.sample(1280, 576, 1280))
    }
}
