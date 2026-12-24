package com.honestfamily.dashboard.look

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FoldersTest {
    @Test
    fun `photos are told apart by where they are`() {
        assertEquals(Folders.CAMERA, Folders.album("DCIM/Camera"))
        assertEquals(Folders.CAMERA, Folders.album("DCIM/100ANDRO"))
        assertEquals(Folders.SCREENSHOT, Folders.album("DCIM/Screenshots"))
        assertEquals(Folders.SCREENSHOT, Folders.album("Pictures/Screenshots"))
        assertEquals(Folders.OTHER, Folders.album("Pictures/KakaoTalk"))
        assertEquals(Folders.OTHER, Folders.album("Download"))
        assertEquals(Folders.OTHER, Folders.album("DCIM/Instagram"))
        assertEquals(Folders.OTHER, Folders.album(""))
    }

    @Test
    fun `a photo I took goes by when it was taken and a saved one by when it came`() {
        assertEquals(100L, Folders.moment(Folders.CAMERA, 100, 500))
        assertEquals(100L, Folders.moment(Folders.SCREENSHOT, 100, 500))
        assertEquals(500L, Folders.moment(Folders.OTHER, 100, 500))
        assertEquals(500L, Folders.moment(Folders.CAMERA, 0, 500))
        assertEquals(100L, Folders.moment(Folders.OTHER, 100, 0))
    }

    @Test
    fun `only files that came from somewhere are files`() {
        assertTrue(Folders.received("Download", "견적서.pdf", "application/pdf"))
        assertTrue(Folders.received("Download/KakaoTalk", "계약서.hwp", "application/x-hwp"))
        assertTrue(Folders.received("Download", "사진.jpg", "image/jpeg"))
        assertTrue(Folders.received("Documents", "정리.xlsx", "application/vnd.ms-excel"))
        assertTrue(Folders.received("KakaoTalk", "제안서.pdf", "application/pdf"))
        assertFalse(Folders.received("Recordings/Call", "통화 녹음.m4a", "audio/mp4"))
        assertFalse(Folders.received("DCIM/Camera", "1.jpg", "image/jpeg"))
        assertFalse(Folders.received("Pictures/KakaoTalk", "1.jpg", "image/jpeg"))
        assertFalse(Folders.received("Android/data/x", "a.pdf", "application/pdf"))
        assertFalse(Folders.received("Download/.hidden", "a.pdf", "application/pdf"))
        assertFalse(Folders.received("Download", ".nomedia", "application/octet-stream"))
        assertFalse(Folders.received("Download", "큰파일.pdf.crdownload", "application/octet-stream"))
        assertFalse(Folders.received("Download", "KakaoTalk", ""))
    }

    @Test
    fun `folders have everyday names`() {
        assertEquals("KakaoTalk", Folders.real("카톡"))
        assertEquals("KakaoTalk", Folders.real("카카오 톡"))
        assertEquals("Screenshots", Folders.real("캡처"))
        assertEquals("견적서", Folders.real("견적서"))
    }

    @Test
    fun `a photo is made smaller but never bigger`() {
        assertEquals(1600 to 1200, Opening.fit(4000, 3000))
        assertEquals(1200 to 1600, Opening.fit(3000, 4000))
        assertEquals(800 to 600, Opening.fit(800, 600))
        assertEquals(1600 to 1, Opening.fit(20_000, 5))
        assertEquals(1600 to 1200, Opening.fit(16_320, 12_240))
    }

    @Test
    fun `what is opened tells which permission it needs`() {
        assertEquals("photos", Opening.kind("img:9"))
        assertEquals("files", Opening.kind("file:9"))
        assertEquals("recordings", Opening.kind("rec:9"))
        assertEquals("messages", Opening.kind("part:9"))
        assertEquals("messages", Opening.kind("ft:9"))
        assertNull(Opening.kind("sms:9"))
        assertNull(Opening.kind(""))
    }

    @Test
    fun `long lists of names are cut into short lines`() {
        val lines = LookNotes.pieces("im_cols", (1..40).map { "column_$it" })
        assertEquals("im_cols", lines[0].first)
        assertEquals("im_cols2", lines[1].first)
        assertTrue(lines.all { it.second.length <= 60 })
        assertTrue(lines.size <= 8)
        assertEquals(0, LookNotes.pieces("im_cols", emptyList()).size)
        assertEquals("_id,address", LookNotes.pieces("im_cols", listOf("_id", "address"))[0].second)
    }
}
