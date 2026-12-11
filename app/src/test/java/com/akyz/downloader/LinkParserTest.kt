package com.akyz.downloader

import com.akyz.downloader.core.LinkParser
import com.akyz.downloader.core.MediaFiles
import com.akyz.downloader.core.ParsedLink
import com.akyz.downloader.core.Platform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkParserTest {
    private fun supported(text: String) = LinkParser.parse(text) as ParsedLink.Supported
    private fun invalid(text: String) = assertTrue(text, LinkParser.parse(text) is ParsedLink.Invalid)

    @Test
    fun youtubeVariants() {
        listOf(
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=3",
            "https://youtu.be/dQw4w9WgXcQ?si=abc",
            "https://m.youtube.com/shorts/dQw4w9WgXcQ",
            "youtube.com/watch?v=dQw4w9WgXcQ",
            "Mira esto: https://www.youtube.com/live/dQw4w9WgXcQ.",
        ).forEach {
            assertEquals(it, Platform.YOUTUBE, supported(it).platform)
            assertEquals(it, "dQw4w9WgXcQ", supported(it).id)
        }
    }

    @Test
    fun tiktokVariants() {
        assertEquals("7234567890123456789", supported("https://www.tiktok.com/@user/video/7234567890123456789?x=1").id)
        assertEquals(Platform.TIKTOK, supported("https://vm.tiktok.com/ZMabc123/").platform)
        assertEquals(Platform.TIKTOK, supported("https://www.tiktok.com/t/ZTabc/").platform)
    }

    @Test
    fun archiveAndDirect() {
        assertEquals("BigBuckBunny_124", supported("https://archive.org/details/BigBuckBunny_124").id)
        assertEquals(Platform.DIRECT, supported("https://example.com/a/video.mp4").platform)
    }

    @Test
    fun rejectsUnsupported() {
        invalid("")
        invalid("hola")
        invalid("http://example.com/video.mp4")
        invalid("https://example.com/live.m3u8")
        invalid("https://rr3---sn-abc.googlevideo.com/videoplayback?id=1")
        invalid("https://v16.tiktokcdn.com/video.mp4")
        invalid("https://www.youtube.com/@canal")
        invalid("https://user:pass@example.com/a.mp4")
    }

    @Test
    fun lookalikeDomainsAreNotPlatforms() {
        assertEquals(Platform.DIRECT, supported("https://notyoutube.com/watch?v=dQw4w9WgXcQ").platform)
        assertEquals(Platform.DIRECT, supported("https://youtube.com.example.org/a.mp4").platform)
    }

    @Test
    fun fileNames() {
        assertEquals("a_b_c.mp4", MediaFiles.safeFileName("a/b:c.mp4"))
        val long = MediaFiles.safeFileName("x".repeat(300) + ".mp3")
        assertTrue(long.length <= 120 && long.endsWith(".mp3"))
    }
}
