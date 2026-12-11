package com.akyz.downloader

import com.akyz.downloader.core.MediaType
import com.akyz.downloader.core.Platform
import com.akyz.downloader.data.MediaResolver
import com.akyz.downloader.data.ResolveException
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaResolverTest {
    private val files = """
        "files": [
          {"name": "movie 480.mp4", "size": "100", "height": "480"},
          {"name": "movie.mp4", "size": "900", "height": "1080"},
          {"name": "sound.mp3", "size": "50"},
          {"name": "secret.mp4", "size": "50", "private": "true"},
          {"name": "cover.jpg", "size": "5"}
        ]
    """

    @Test
    fun archiveListsOnlyPublicMediaBestFirst() {
        val data = JSONObject("""{"metadata": {"title": "Demo", "creator": ["A", "B"]}, $files}""")
        val info = MediaResolver.parseArchive("demo", "https://archive.org/details/demo", data)
        val video = info.options.filter { it.type == MediaType.VIDEO }
        assertEquals(listOf(1080, 480), video.map { it.height })
        assertEquals("https://archive.org/download/demo/movie%20480.mp4", video[1].url)
        assertEquals(1, info.options.count { it.type == MediaType.AUDIO })
        assertEquals("A, B", info.author)
    }

    @Test
    fun restrictedArchiveItemOffersNothing() {
        val data = JSONObject("""{"metadata": {"access-restricted-item": "true"}, $files}""")
        assertTrue(MediaResolver.parseArchive("demo", "u", data).options.isEmpty())
    }

    @Test
    fun oembedWithoutVideoDataIsAnError() {
        assertThrows(ResolveException::class.java) {
            MediaResolver.parseOembed(JSONObject("""{"code": 400, "message": "x"}"""), "u", Platform.TIKTOK)
        }
    }

    @Test
    fun tiktokPlayerOnlyResponseStillPreviews() {
        val data = JSONObject("""{"type": "video", "embed_product_id": "671", "html": "<iframe></iframe>"}""")
        val url = "https://www.tiktok.com/@scout2015/video/671"
        val info = MediaResolver.parseOembed(data, url, Platform.TIKTOK)
        assertEquals("Publicación de @scout2015", info.title)
        assertEquals(null, info.thumbnailUrl)
    }

    @Test
    fun directRejectsWebPages() {
        assertThrows(ResolveException::class.java) {
            MediaResolver.directInfo("u", "https://example.com/video.mp4".toHttpUrl(), "text/html", null, 10)
        }
    }

    @Test
    fun directAddsMissingExtension() {
        val info = MediaResolver.directInfo(
            "https://example.com/get", "https://example.com/get".toHttpUrl(), "audio/mpeg", null, 10,
        )
        assertEquals("get.mp3", info.options.single().fileName)
        assertEquals(MediaType.AUDIO, info.options.single().type)
    }
}
