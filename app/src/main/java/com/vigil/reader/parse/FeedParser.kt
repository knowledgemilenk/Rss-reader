package com.vigil.reader.parse

import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream

/**
 * Streaming parser for RSS 0.9x/2.0, RSS 1.0 (RDF), Atom 1.0 and JSON Feed.
 * The XmlPullParser is injected so the parser is testable on the JVM.
 */
class FeedParser(private val newParser: () -> XmlPullParser) {

    fun parse(bytes: ByteArray, maxItems: Int = 200): ParsedFeed {
        val first = bytes.firstOrNull { it.toInt().toChar().isWhitespace().not() && it.toInt() != 0xEF && it.toInt() != 0xBB && it.toInt() != 0xBF }
        if (first?.toInt()?.toChar() == '{') return parseJson(String(bytes, Charsets.UTF_8), maxItems)
        val p = newParser()
        runCatching { p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true) }
        runCatching { p.setFeature("http://xmlpull.org/v1/doc/features.html#relaxed", true) }
        p.setInput(ByteArrayInputStream(bytes), null)
        return parseXml(p, maxItems)
    }

    private class ItemBuilder {
        var guid: String? = null
        var link: String? = null
        var title: String? = null
        var author: String? = null
        var summary: String? = null
        var content: String? = null
        var image: String? = null
        var published: String? = null
        var updated: String? = null

        fun build(): ParsedItem? {
            val t = Text.plain(title, 500)
            val url = link?.trim()?.takeIf { it.isNotEmpty() }
            val g = guid?.trim()?.takeIf { it.isNotEmpty() } ?: url ?: t.takeIf { it.isNotEmpty() } ?: return null
            val pub = Dates.parse(published) ?: Dates.parse(updated)
            val img = image ?: Text.firstImage(content) ?: Text.firstImage(summary)
            return ParsedItem(
                guid = g.take(1000),
                url = url,
                title = t.ifEmpty { Text.plain(summary ?: content, 120).ifEmpty { "Untitled" } },
                author = author?.let { Text.plain(it, 200) }?.takeIf { it.isNotEmpty() },
                summaryHtml = summary,
                contentHtml = content,
                imageUrl = img,
                published = pub,
            )
        }
    }

    private fun parseXml(p: XmlPullParser, maxItems: Int): ParsedFeed {
        var feedTitle: String? = null
        var siteUrl: String? = null
        var ttl = 0
        var period: String? = null
        var frequency = 1
        val items = ArrayList<ParsedItem>()
        var item: ItemBuilder? = null
        var itemDepth = -1
        var authorDepth = -1
        var sawRoot = false

        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG) {
                val name = p.name.lowercase()
                if (!sawRoot) {
                    sawRoot = true
                    if (name !in setOf("rss", "feed", "rdf", "channel")) throw FeedFormatException("Not a feed")
                }
                val ns = p.namespace ?: ""
                if (item == null && (name == "item" || name == "entry")) {
                    if (items.size >= maxItems) break
                    item = ItemBuilder(); itemDepth = p.depth
                } else if (item != null) {
                    val it = item
                    when (name) {
                        "title" -> if (!ns.contains("search.yahoo.com/mrss") && it.title == null) it.title = readInner(p)
                        "link" -> {
                            val href = p.getAttributeValue(null, "href")
                            val rel = p.getAttributeValue(null, "rel")
                            if (href != null) {
                                if ((rel == null || rel == "alternate") && it.link == null) it.link = href
                                else if (rel == "enclosure" && it.image == null &&
                                    p.getAttributeValue(null, "type")?.startsWith("image") == true) it.image = href
                            } else {
                                val t = readInner(p).trim()
                                if (t.isNotEmpty() && it.link == null) it.link = t
                            }
                        }
                        "guid", "id" -> it.guid = readInner(p)
                        "description", "summary" -> if (!ns.contains("search.yahoo.com/mrss") && it.summary == null) it.summary = readInner(p)
                        "encoded" -> it.content = readInner(p)
                        "content" -> {
                            val url = p.getAttributeValue(null, "url")
                            if (url != null) {
                                val medium = p.getAttributeValue(null, "medium")
                                val type = p.getAttributeValue(null, "type")
                                if (it.image == null && (medium == "image" || type?.startsWith("image") == true)) it.image = url
                            } else if (!ns.contains("search.yahoo.com/mrss")) {
                                it.content = readInner(p)
                            }
                        }
                        "thumbnail" -> p.getAttributeValue(null, "url")?.let { u -> if (it.image == null) it.image = u }
                        "enclosure" -> {
                            val type = p.getAttributeValue(null, "type")
                            if (it.image == null && type?.startsWith("image") == true) it.image = p.getAttributeValue(null, "url")
                        }
                        "pubdate", "published", "issued" -> it.published = readInner(p)
                        "date" -> if (it.published == null) it.published = readInner(p)
                        "updated", "modified" -> it.updated = readInner(p)
                        "creator" -> if (it.author == null) it.author = readInner(p)
                        "author" -> authorDepth = p.depth
                        "name" -> if (authorDepth > 0 && it.author == null) it.author = readInner(p)
                    }
                } else {
                    when (name) {
                        "title" -> if (feedTitle == null) feedTitle = Text.plain(readInner(p), 300)
                        "link" -> {
                            val href = p.getAttributeValue(null, "href")
                            val rel = p.getAttributeValue(null, "rel")
                            if (href != null) {
                                if ((rel == null || rel == "alternate") && siteUrl == null) siteUrl = href
                            } else if (siteUrl == null) siteUrl = readInner(p).trim().ifEmpty { null }
                        }
                        "ttl" -> ttl = readInner(p).trim().toIntOrNull() ?: 0
                        "updateperiod" -> period = readInner(p).trim().lowercase()
                        "updatefrequency" -> frequency = readInner(p).trim().toIntOrNull()?.coerceAtLeast(1) ?: 1
                    }
                }
            } else if (ev == XmlPullParser.TEXT && item != null && authorDepth > 0 && p.depth == authorDepth) {
                if (item.author == null && !p.isWhitespace) item.author = p.text
            } else if (ev == XmlPullParser.END_TAG) {
                val name = p.name.lowercase()
                if (item != null && p.depth == itemDepth && (name == "item" || name == "entry")) {
                    item.build()?.let(items::add)
                    item = null; itemDepth = -1
                } else if (name == "author") authorDepth = -1
            }
            ev = p.next()
        }
        if (!sawRoot) throw FeedFormatException("Empty document")
        val periodMin = when (period) {
            "hourly" -> 60; "daily" -> 1440; "weekly" -> 10080; "monthly" -> 43200; "yearly" -> 525600; else -> 0
        } / frequency
        return ParsedFeed(feedTitle, siteUrl, maxOf(ttl, periodMin).coerceAtMost(1440), items)
    }

    /** Reads the content of the current element, re-serialising nested markup (Atom xhtml). */
    private fun readInner(p: XmlPullParser): String {
        val sb = StringBuilder()
        val start = p.depth
        while (true) {
            when (p.next()) {
                XmlPullParser.TEXT, XmlPullParser.CDSECT, XmlPullParser.ENTITY_REF -> {
                    val t = p.text ?: ""
                    if (p.depth > start) sb.append(escape(t)) else sb.append(t)
                }
                XmlPullParser.START_TAG -> {
                    sb.append('<').append(p.name)
                    for (i in 0 until p.attributeCount) {
                        sb.append(' ').append(p.getAttributeName(i)).append("=\"").append(escape(p.getAttributeValue(i))).append('"')
                    }
                    sb.append('>')
                }
                XmlPullParser.END_TAG -> {
                    if (p.depth == start) return sb.toString()
                    sb.append("</").append(p.name).append('>')
                }
                XmlPullParser.END_DOCUMENT -> return sb.toString()
            }
        }
    }

    private fun escape(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun parseJson(text: String, maxItems: Int): ParsedFeed {
        val o = runCatching { JSONObject(text) }.getOrElse { throw FeedFormatException("Invalid JSON") }
        if (!o.optString("version").contains("jsonfeed")) throw FeedFormatException("Not a JSON Feed")
        val arr = o.optJSONArray("items")
        val items = ArrayList<ParsedItem>()
        if (arr != null) for (i in 0 until minOf(arr.length(), maxItems)) {
            val it = arr.optJSONObject(i) ?: continue
            val url = it.optString("url").ifEmpty { null }
            val html = it.optString("content_html").ifEmpty { null }
            val textContent = it.optString("content_text").ifEmpty { null }
            val title = it.optString("title").ifEmpty { Text.plain(html ?: textContent, 120) }
            val guid = it.optString("id").ifEmpty { url ?: title }
            if (guid.isEmpty()) continue
            val author = it.optJSONObject("author")?.optString("name")
                ?: it.optJSONArray("authors")?.optJSONObject(0)?.optString("name")
            items += ParsedItem(
                guid = guid,
                url = url,
                title = Text.plain(title, 500).ifEmpty { "Untitled" },
                author = author?.ifEmpty { null },
                summaryHtml = it.optString("summary").ifEmpty { null },
                contentHtml = html ?: textContent?.let { t -> "<p>" + escape(t) + "</p>" },
                imageUrl = it.optString("image").ifEmpty { null } ?: it.optString("banner_image").ifEmpty { null },
                published = Dates.parse(it.optString("date_published")) ?: Dates.parse(it.optString("date_modified")),
            )
        }
        return ParsedFeed(o.optString("title").ifEmpty { null }, o.optString("home_page_url").ifEmpty { null }, 0, items)
    }
}
