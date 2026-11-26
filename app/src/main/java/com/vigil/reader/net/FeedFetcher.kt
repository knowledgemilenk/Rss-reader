package com.vigil.reader.net

import android.content.Context
import android.util.Xml
import com.vigil.reader.data.Feed
import com.vigil.reader.parse.FeedParser
import com.vigil.reader.parse.ParsedFeed
import com.vigil.reader.parse.Text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.Request

sealed class FetchResult {
    abstract val bytes: Long
    data class NotModified(override val bytes: Long) : FetchResult()
    data class Unchanged(override val bytes: Long, val etag: String?, val lastModified: String?) : FetchResult()
    data class Updated(
        override val bytes: Long,
        val feed: ParsedFeed,
        val etag: String?,
        val lastModified: String?,
        val hash: Long,
        val finalUrl: String,
    ) : FetchResult()
    data class Failed(override val bytes: Long, val message: String, val retryAfterSec: Long = 0) : FetchResult()
}

class FeedFetcher(private val context: Context) {
    val parser = FeedParser { Xml.newPullParser() }

    suspend fun fetch(feed: Feed, conditional: Boolean = true): FetchResult = withContext(Dispatchers.IO) {
        val rb = Request.Builder().url(feed.url).cacheControl(CacheControl.FORCE_NETWORK)
        if (conditional) {
            feed.etag?.let { rb.header("If-None-Match", it) }
            feed.lastModified?.let { rb.header("If-Modified-Since", it) }
        }
        try {
            Http.client(context).newCall(rb.build()).execute().use { resp ->
                val headerBytes = resp.headers.byteCount()
                when {
                    resp.code == 304 -> FetchResult.NotModified(headerBytes)
                    resp.code == 429 || resp.code == 503 -> FetchResult.Failed(
                        headerBytes, "HTTP ${resp.code}", resp.header("Retry-After")?.trim()?.toLongOrNull() ?: 3600,
                    )
                    !resp.isSuccessful -> FetchResult.Failed(headerBytes, "HTTP ${resp.code}")
                    else -> {
                        val body = Http.readCapped(resp)
                        val total = headerBytes + body.size
                        val hash = Text.hash(body)
                        val etag = resp.header("ETag")
                        val lm = resp.header("Last-Modified")
                        if (conditional && hash == feed.contentHash && feed.contentHash != 0L) {
                            FetchResult.Unchanged(total, etag, lm)
                        } else {
                            val parsed = parser.parse(body)
                            FetchResult.Updated(total, parsed, etag, lm, hash, resp.request.url.toString())
                        }
                    }
                }
            }
        } catch (e: Exception) {
            FetchResult.Failed(0, e.message?.take(200) ?: e.javaClass.simpleName)
        }
    }
}
