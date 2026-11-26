package com.vigil.reader.net

import android.content.Context
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

object Http {
    const val USER_AGENT = "Mozilla/5.0 (Linux; Android) Vigil/1.0 (RSS reader)"
    const val MAX_BYTES = 6L * 1024 * 1024

    @Volatile private var client: OkHttpClient? = null

    fun client(context: Context): OkHttpClient = client ?: synchronized(this) {
        client ?: OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .connectionPool(ConnectionPool(10, 1, TimeUnit.MINUTES))
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .addInterceptor { chain ->
                chain.proceed(
                    chain.request().newBuilder()
                        .header("User-Agent", USER_AGENT)
                        .header("Accept", "application/rss+xml, application/atom+xml, application/feed+json, application/xml;q=0.9, text/xml;q=0.9, */*;q=0.8")
                        .build()
                )
            }
            .build().also { client = it }
    }

    fun get(context: Context, url: String): Request = Request.Builder().url(url).build()

    /** Reads a body with a hard size cap so a hostile/huge feed cannot exhaust memory. */
    fun readCapped(response: Response, max: Long = MAX_BYTES): ByteArray {
        val body = response.body ?: return ByteArray(0)
        val len = body.contentLength()
        if (len > max) throw IOException("Response too large")
        body.byteStream().use { input ->
            val out = java.io.ByteArrayOutputStream(if (len in 1..max) len.toInt() else 16 * 1024)
            val buf = ByteArray(16 * 1024)
            var total = 0L
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                total += n
                if (total > max) throw IOException("Response too large")
                out.write(buf, 0, n)
            }
            return out.toByteArray()
        }
    }
}
