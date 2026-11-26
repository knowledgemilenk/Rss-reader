package com.vigil.reader.net

import android.content.Context
import android.util.Xml
import com.vigil.reader.parse.FeedParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup

data class DiscoveredFeed(val url: String, val title: String, val items: Int, val siteUrl: String?)

/** Finds feeds from a site or feed URL. */
class Discovery(private val context: Context) {
    private val parser = FeedParser { Xml.newPullParser() }

    suspend fun discover(input: String): List<DiscoveredFeed> = withContext(Dispatchers.IO) {
        var url = input.trim()
        if (!url.startsWith("http://") && !url.startsWith("https://")) url = "https://$url"
        val (bytes, finalUrl) = load(url) ?: return@withContext emptyList()
        tryParse(finalUrl, bytes)?.let { return@withContext listOf(it) }

        val doc = Jsoup.parse(String(bytes, Charsets.UTF_8), finalUrl)
        val candidates = LinkedHashSet<String>()
        doc.select("link[rel=alternate][href]").forEach { l ->
            val type = l.attr("type").lowercase()
            if ("rss" in type || "atom" in type || "json" in type || "xml" in type) candidates += l.absUrl("href")
        }
        if (candidates.isEmpty()) {
            doc.select("a[href]").map { it.absUrl("href") }
                .filter { Regex("(?i)(/feed/?$|/rss/?$|\\.rss$|/atom\\.xml$|/rss\\.xml$|/feed\\.xml$|/index\\.xml$)").containsMatchIn(it) }
                .take(5).forEach { candidates += it }
        }
        if (candidates.isEmpty()) {
            val base = finalUrl.toHttpBase()
            listOf("/feed", "/rss", "/feed.xml", "/rss.xml", "/atom.xml", "/index.xml", "/feeds/posts/default", "/blog/feed")
                .forEach { candidates += base + it }
        }
        coroutineScope {
            candidates.take(10).map { c -> async { load(c)?.let { (b, u) -> tryParse(u, b) } } }.awaitAll()
        }.filterNotNull().distinctBy { it.url }
    }

    private fun String.toHttpBase(): String {
        val i = indexOf('/', indexOf("://") + 3)
        return if (i < 0) this else substring(0, i)
    }

    private fun load(url: String): Pair<ByteArray, String>? = runCatching {
        Http.client(context).newCall(Http.get(context, url)).execute().use { r ->
            if (!r.isSuccessful) null else Http.readCapped(r) to r.request.url.toString()
        }
    }.getOrNull()

    private fun tryParse(url: String, bytes: ByteArray): DiscoveredFeed? = runCatching {
        val f = parser.parse(bytes)
        DiscoveredFeed(url, f.title?.ifBlank { null } ?: url, f.items.size, f.siteUrl)
    }.getOrNull()
}
