package com.vigil.reader.parse

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.safety.Safelist

/** Small readability-style extractor that finds the main article body of a web page. */
object Readability {
    private val junk = "script,style,noscript,iframe,form,nav,header,footer,aside,svg,button,input,select,[role=navigation],[role=banner],[role=complementary],[aria-hidden=true]"
    private val negative = Regex("(?i)comment|meta|footer|footnote|sidebar|sponsor|share|social|related|promo|newsletter|subscribe|advert|banner|cookie|popup|modal|nav|menu|breadcrumb|widget|author-bio|tags")
    private val positive = Regex("(?i)article|body|content|entry|main|page|post|text|story")

    val safelist: Safelist = Safelist.relaxed()
        .addTags("figure", "figcaption", "pre", "code", "hr", "mark", "del", "ins", "kbd", "samp", "sup", "sub")
        .addAttributes("img", "srcset")
        .addAttributes("code", "class")
        .preserveRelativeLinks(false)

    fun extract(html: String, baseUrl: String): String? {
        val doc: Document = Jsoup.parse(html, baseUrl)
        doc.select(junk).remove()
        doc.select("article").firstOrNull()?.let { art ->
            if (art.text().length > 600) return clean(art, baseUrl)
        }
        var best: Element? = null
        var bestScore = 0.0
        for (el in doc.select("div,section,main,td")) {
            val ps = el.children().filter { it.tagName() in setOf("p", "pre", "blockquote", "ul", "ol", "h2", "h3", "figure") }
            if (ps.size < 2) continue
            val textLen = ps.sumOf { it.text().length }.toDouble()
            val linkLen = el.select("a").sumOf { it.text().length }.toDouble()
            val all = el.text().length.coerceAtLeast(1).toDouble()
            var score = textLen * (1 - linkLen / all)
            val idc = el.id() + " " + el.className()
            if (negative.containsMatchIn(idc)) score *= 0.3
            if (positive.containsMatchIn(idc)) score *= 1.3
            if (score > bestScore) { bestScore = score; best = el }
        }
        val b = best ?: return null
        if (bestScore < 300) return null
        return clean(b, baseUrl)
    }

    private fun clean(el: Element, baseUrl: String): String {
        el.select("*").forEach { e ->
            val idc = e.id() + " " + e.className()
            if (e.tagName() in setOf("div", "section", "ul") && negative.containsMatchIn(idc) && e.text().length < 400) e.remove()
        }
        el.select("img[data-src]").forEach { it.attr("src", it.absUrl("data-src")) }
        return Jsoup.clean(el.html(), baseUrl, safelist)
    }

    fun sanitize(html: String, baseUrl: String?): String =
        if (baseUrl != null) Jsoup.clean(html, baseUrl, safelist) else Jsoup.clean(html, safelist)
}
