package com.akyz.downloader

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import com.akyz.downloader.core.LinkParser
import com.akyz.downloader.core.ParsedLink
import com.akyz.downloader.data.DownloadItem
import com.akyz.downloader.data.DownloadStatus
import com.akyz.downloader.data.FileTransfer
import com.akyz.downloader.data.Network
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.ByteArrayInputStream

class AppSmokeTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val app get() = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as App

    @Test
    fun navigatesAllScreens() {
        compose.onNodeWithText("Analizar enlace").assertExists()
        compose.onNodeWithTag("link_field").performTextInput("https://youtu.be/aqz-KE-bpKQ")
        compose.onNodeWithText("Reconocido: YouTube").assertExists()
        compose.onNodeWithTag("tab_downloads").performClick()
        compose.onNodeWithText("No hay descargas en curso.").assertExists()
        compose.onNodeWithTag("tab_library").performClick()
        compose.onNodeWithText("Importar archivo").assertExists()
        compose.onNodeWithTag("tab_settings").performClick()
        compose.onNodeWithText("Guardar en la galería").assertExists()
        compose.onNodeWithTag("tab_home").performClick()
        compose.onNodeWithText("Reconocido: YouTube").assertExists()
    }

    /** Guarda, renombra y borra archivos reales en galería y en la carpeta privada. */
    @Test
    fun storesRenamesAndDeletesFiles() {
        listOf(true, false).forEach { public ->
            val stored = app.storage.save({ ByteArrayInputStream(ByteArray(2048)) }, "prueba.mp3", "audio/mpeg", public)
            var item = DownloadItem(
                sourceUrl = "", pageUrl = "", title = "prueba", platform = "IMPORTED", mediaType = "AUDIO",
                qualityLabel = "", mimeType = "audio/mpeg", fileName = stored.name, thumbnailUrl = null,
                localUri = stored.uri, filePath = stored.path,
            )
            assertTrue(app.storage.exists(item))
            val renamed = app.storage.rename(item, "renombrado")!!
            assertTrue(renamed.name.startsWith("renombrado"))
            item = item.copy(localUri = renamed.uri, filePath = renamed.path, fileName = renamed.name)
            assertTrue(app.storage.delete(item))
        }
    }

    /** Recorrido real: analizar, descargar en segundo plano, guardar y reproducir. */
    @Test
    fun resolvesDownloadsAndPlays() {
        val info = runBlocking {
            app.resolver.resolve(
                LinkParser.parse("https://archive.org/details/BigBuckBunny_124") as ParsedLink.Supported,
            )
        }
        val option = info.options.minBy { it.sizeBytes ?: Long.MAX_VALUE }
        runBlocking { app.repository.enqueue(info, option) }
        val item = runBlocking {
            withTimeout(300_000) {
                app.repository.items.first { list ->
                    list.firstOrNull()?.status in setOf(DownloadStatus.COMPLETED, DownloadStatus.FAILED)
                }.first()
            }
        }
        assertEquals(item.error, DownloadStatus.COMPLETED, item.status)
        try {
            assertTrue(app.storage.exists(item))
            option.sizeBytes?.let { assertEquals(it, item.bytes) }

            compose.onNodeWithTag("tab_library").performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithText(item.title).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText(item.title).performClick()
            compose.waitUntil(10_000) {
                compose.onAllNodesWithContentDescription("Compartir").fetchSemanticsNodes().isNotEmpty()
            }
            Thread.sleep(5_000)
            compose.onNodeWithText("No se puede reproducir este archivo en el dispositivo.").assertDoesNotExist()
        } finally {
            runBlocking { app.repository.deleteFile(item) }
        }
    }

    /** Descarga real por Internet con el mismo cliente que usa la app. */
    @Test
    fun downloadsRealFileFromAuthorizedSource() = runBlocking {
        val target = app.cacheDir.resolve("live.part")
        FileTransfer.discard(target)
        val url = "https://archive.org/download/BigBuckBunny_124/__ia_thumb.jpg"
        val result = FileTransfer(Network.files).download(url, target) { _, _ -> }
        assertTrue(result.bytes > 0)
        assertEquals(result.bytes, target.length())
    }
}
