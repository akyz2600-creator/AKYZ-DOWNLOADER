package com.akyz.downloader.data

import com.akyz.downloader.core.LinkParser
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import java.io.IOException
import java.util.concurrent.TimeUnit

class BlockedHostException(message: String) : IOException(message)

object Network {
    private fun base() = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)

    /** Cliente para metadatos oficiales. */
    val metadata: OkHttpClient by lazy { base().addNetworkInterceptor(httpsOnly).build() }

    /** Cliente para archivos: además rechaza servidores de las plataformas, incluso tras redirecciones. */
    val files: OkHttpClient by lazy {
        base().addNetworkInterceptor(httpsOnly).addNetworkInterceptor(noPlatformHosts).build()
    }

    private val httpsOnly = Interceptor { chain ->
        if (!chain.request().url.isHttps) throw BlockedHostException("El servidor redirigió a una conexión no segura.")
        chain.proceed(chain.request())
    }

    private val noPlatformHosts = Interceptor { chain ->
        if (LinkParser.isPlatformHost(chain.request().url.host)) {
            throw BlockedHostException("No se permite descargar desde los servidores de YouTube o TikTok.")
        }
        chain.proceed(chain.request())
    }
}
