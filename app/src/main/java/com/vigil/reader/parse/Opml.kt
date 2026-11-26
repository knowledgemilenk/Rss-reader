package com.vigil.reader.parse

import org.xmlpull.v1.XmlPullParser
import java.io.InputStream

data class OpmlFeed(val title: String, val xmlUrl: String, val htmlUrl: String?, val folder: String?)

object Opml {
    fun parse(input: InputStream, parser: XmlPullParser): List<OpmlFeed> {
        runCatching { parser.setFeature("http://xmlpull.org/v1/doc/features.html#relaxed", true) }
        parser.setInput(input, null)
        val out = ArrayList<OpmlFeed>()
        val stack = ArrayList<String?>()
        var ev = parser.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG && parser.name.equals("outline", true)) {
                val xmlUrl = attr(parser, "xmlUrl")
                val text = attr(parser, "title") ?: attr(parser, "text")
                if (!xmlUrl.isNullOrBlank()) {
                    out += OpmlFeed(
                        title = text?.trim()?.ifEmpty { null } ?: xmlUrl,
                        xmlUrl = xmlUrl.trim(),
                        htmlUrl = attr(parser, "htmlUrl"),
                        folder = stack.lastOrNull { it != null },
                    )
                    stack.add(null)
                } else {
                    stack.add(text?.trim()?.ifEmpty { null })
                }
            } else if (ev == XmlPullParser.END_TAG && parser.name.equals("outline", true)) {
                if (stack.isNotEmpty()) stack.removeAt(stack.size - 1)
            }
            ev = parser.next()
        }
        return out.distinctBy { it.xmlUrl }
    }

    private fun attr(p: XmlPullParser, name: String): String? {
        for (i in 0 until p.attributeCount) if (p.getAttributeName(i).equals(name, true)) return p.getAttributeValue(i)
        return null
    }

    fun write(feeds: List<OpmlFeed>): String {
        fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<opml version=\"2.0\">\n<head><title>Vigil subscriptions</title></head>\n<body>\n")
        fun line(f: OpmlFeed, indent: String) {
            sb.append(indent).append("<outline type=\"rss\" text=\"").append(esc(f.title)).append("\" title=\"").append(esc(f.title))
                .append("\" xmlUrl=\"").append(esc(f.xmlUrl)).append('"')
            f.htmlUrl?.let { sb.append(" htmlUrl=\"").append(esc(it)).append('"') }
            sb.append("/>\n")
        }
        feeds.filter { it.folder == null }.forEach { line(it, "  ") }
        feeds.filter { it.folder != null }.groupBy { it.folder!! }.forEach { (folder, list) ->
            sb.append("  <outline text=\"").append(esc(folder)).append("\" title=\"").append(esc(folder)).append("\">\n")
            list.forEach { line(it, "    ") }
            sb.append("  </outline>\n")
        }
        sb.append("</body>\n</opml>\n")
        return sb.toString()
    }
}
