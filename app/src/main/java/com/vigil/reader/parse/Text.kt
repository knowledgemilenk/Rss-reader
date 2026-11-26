package com.vigil.reader.parse

import org.jsoup.parser.Parser

object Text {
    private val tags = Regex("<[^>]*>")
    private val ws = Regex("\\s+")
    private val dropBlocks = Regex("(?is)<(script|style|noscript)[^>]*>.*?</\\1>")
    private val img = Regex("(?is)<img[^>]+src\\s*=\\s*[\"']([^\"']+)[\"']")

    /** Fast HTML → plain text without building a DOM. */
    fun plain(html: String?, max: Int = Int.MAX_VALUE): String {
        if (html.isNullOrEmpty()) return ""
        var s = html
        if (s.length > 200_000) s = s.substring(0, 200_000)
        s = dropBlocks.replace(s, " ")
        s = tags.replace(s, " ")
        s = Parser.unescapeEntities(s, false)
        s = ws.replace(s, " ").trim()
        return if (s.length > max) s.substring(0, max).trimEnd() + "…" else s
    }

    fun firstImage(html: String?): String? {
        if (html.isNullOrEmpty()) return null
        val m = img.find(html) ?: return null
        val u = Parser.unescapeEntities(m.groupValues[1], true)
        return if (u.startsWith("http")) u else null
    }

    /** 64-bit FNV-1a. */
    fun hash(s: String): Long {
        var h = -0x340d631b7bdddcdbL
        for (c in s) {
            h = h xor c.code.toLong()
            h *= 0x100000001b3L
        }
        return h
    }

    fun hash(b: ByteArray): Long {
        var h = -0x340d631b7bdddcdbL
        for (x in b) {
            h = h xor (x.toLong() and 0xff)
            h *= 0x100000001b3L
        }
        return h
    }

    /** Key for collapsing the same story published by several sources. */
    fun clusterKey(title: String): Long {
        val norm = title.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
        if (norm.length < 24) return 0
        return hash(norm)
    }
}
