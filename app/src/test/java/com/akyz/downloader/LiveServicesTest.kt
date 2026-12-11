package com.akyz.downloader

import com.akyz.downloader.core.LinkParser
import com.akyz.downloader.core.ParsedLink
import com.akyz.downloader.data.MediaResolver
import com.akyz.downloader.data.Network
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

class LiveServicesTest {
    private val resolver = MediaResolver(Network.metadata, Network.files)

    @Before
    fun onlyWhenRequested() = assumeTrue(System.getenv("LIVE_TESTS") == "1")

    private fun resolve(url: String) = runBlocking {
        resolver.resolve(LinkParser.parse(url) as ParsedLink.Supported).also {
            println("LIVE ${it.platform}: ${it.title} (${it.options.size} opciones) autor=${it.author} miniatura=${it.thumbnailUrl != null}")
        }
    }

    @Test
    fun youtube() = assertTrue(resolve("https://www.youtube.com/watch?v=aqz-KE-bpKQ").title.isNotBlank())

    @Test
    fun tiktok() =
        assertTrue(resolve("https://www.tiktok.com/@scout2015/video/6718335390845095173").title.isNotBlank())

    @Test
    fun archive() = assertTrue(resolve("https://archive.org/details/BigBuckBunny_124").options.isNotEmpty())
}
