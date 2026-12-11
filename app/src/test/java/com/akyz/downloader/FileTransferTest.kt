package com.akyz.downloader

import com.akyz.downloader.data.FileTransfer
import com.akyz.downloader.data.TransferException
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FileTransferTest {
    @get:Rule
    val folder = TemporaryFolder()
    private val server = MockWebServer()
    private val transfer = FileTransfer(OkHttpClient.Builder().retryOnConnectionFailure(false).build())

    @After
    fun tearDown() = server.shutdown()

    private fun video(body: String) = MockResponse().setHeader("Content-Type", "video/mp4").setBody(body)

    private fun download(name: String = "a.part") = runBlocking {
        transfer.download(server.url("/v.mp4").toString(), folder.root.resolve(name)) { _, _ -> }
    }

    @Test
    fun downloadsCompleteFile() {
        server.enqueue(video("0123456789"))
        assertEquals(10L, download().bytes)
        assertEquals("0123456789", folder.root.resolve("a.part").readText())
    }

    @Test
    fun resumesFromPartialFile() {
        folder.root.resolve("a.part").writeText("01234")
        folder.root.resolve("a.part.tag").writeText("\"v1\"")
        server.enqueue(video("56789").setResponseCode(206).setHeader("Content-Range", "bytes 5-9/10"))
        assertEquals(10L, download().bytes)
        assertEquals("0123456789", folder.root.resolve("a.part").readText())
        val request = server.takeRequest()
        assertEquals("bytes=5-", request.getHeader("Range"))
        assertEquals("\"v1\"", request.getHeader("If-Range"))
    }

    @Test
    fun restartsWhenServerIgnoresRange() {
        folder.root.resolve("a.part").writeText("old")
        folder.root.resolve("a.part.tag").writeText("\"v1\"")
        server.enqueue(video("new-content"))
        download()
        assertEquals("new-content", folder.root.resolve("a.part").readText())
    }

    @Test
    fun truncatedDownloadIsNotSuccess() {
        server.enqueue(video("0123456789".repeat(1000)).setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY))
        val error = assertThrows(TransferException::class.java) { download() }
        assertEquals(true, error.retryable)
    }

    @Test
    fun htmlPageIsRejected() {
        server.enqueue(MockResponse().setHeader("Content-Type", "text/html").setBody("<html></html>"))
        val error = assertThrows(TransferException::class.java) { download() }
        assertFalse(error.retryable)
    }

    @Test
    fun notFoundIsPermanent() {
        server.enqueue(MockResponse().setResponseCode(404))
        assertFalse(assertThrows(TransferException::class.java) { download() }.retryable)
    }
}
