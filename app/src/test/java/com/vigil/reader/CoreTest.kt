package com.vigil.reader

import com.vigil.reader.data.Queries
import com.vigil.reader.parse.Dates
import com.vigil.reader.parse.FeedParser
import com.vigil.reader.parse.Intel
import com.vigil.reader.parse.Opml
import com.vigil.reader.parse.OpmlFeed
import com.vigil.reader.sync.Adaptive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.kxml2.io.KXmlParser
import java.time.Instant

class CoreTest {
    private val parser = FeedParser { KXmlParser() }

    @Test fun rss2() {
        val xml = """<?xml version="1.0"?><rss version="2.0" xmlns:content="http://purl.org/rss/1.0/modules/content/" xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:media="http://search.yahoo.com/mrss/">
<channel><title>Sec &amp; News</title><link>https://ex.com</link><ttl>30</ttl>
<item><title>Critical flaw CVE-2026-12345 exploited</title><link>https://ex.com/a</link><guid isPermaLink="false">a1</guid>
<pubDate>Tue, 24 Nov 2026 10:00:00 GMT</pubDate><dc:creator>Jane</dc:creator>
<description><![CDATA[<p>Summary <b>bold</b></p>]]></description><content:encoded><![CDATA[<p>Body <img src="https://ex.com/i.png"></p>]]></content:encoded>
<media:thumbnail url="https://ex.com/t.jpg"/></item>
<item><title>Second</title><link>https://ex.com/b</link><pubDate>Mon, 23 Nov 2026 10:00:00 +0000</pubDate></item>
</channel></rss>"""
        val f = parser.parse(xml.toByteArray())
        assertEquals("Sec & News", f.title)
        assertEquals(30, f.ttlMin)
        assertEquals(2, f.items.size)
        val a = f.items[0]
        assertEquals("a1", a.guid)
        assertEquals("https://ex.com/a", a.url)
        assertEquals("Jane", a.author)
        assertEquals("https://ex.com/t.jpg", a.imageUrl)
        assertTrue(a.contentHtml!!.contains("Body"))
        assertEquals(Instant.parse("2026-11-24T10:00:00Z").toEpochMilli(), a.published)
        assertEquals("https://ex.com/b", f.items[1].guid)
    }

    @Test fun atom() {
        val xml = """<feed xmlns="http://www.w3.org/2005/Atom"><title>Blog</title><link rel="self" href="https://b.com/feed"/><link href="https://b.com/"/>
<entry><title type="html">A &lt;i&gt;post&lt;/i&gt;</title><link rel="alternate" href="https://b.com/p"/><id>tag:b,1</id>
<updated>2026-11-20T08:00:00Z</updated><published>2026-11-19T08:00:00+02:00</published><author><name>Bob</name></author>
<content type="xhtml"><div xmlns="http://www.w3.org/1999/xhtml"><p>Hello &amp; bye</p></div></content></entry></feed>"""
        val f = parser.parse(xml.toByteArray())
        assertEquals("https://b.com/", f.siteUrl)
        val e = f.items.single()
        assertEquals("A post", e.title)
        assertEquals("https://b.com/p", e.url)
        assertEquals("Bob", e.author)
        assertEquals(Instant.parse("2026-11-19T06:00:00Z").toEpochMilli(), e.published)
        assertTrue(e.contentHtml!!.contains("<p>Hello &amp; bye</p>"))
    }

    @Test fun rdf() {
        val xml = """<rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#" xmlns="http://purl.org/rss/1.0/" xmlns:dc="http://purl.org/dc/elements/1.1/">
<channel><title>R</title></channel><item><title>X</title><link>https://r.com/x</link><dc:date>2026-11-01T00:00:00Z</dc:date></item></rdf:RDF>"""
        val f = parser.parse(xml.toByteArray())
        assertEquals(1, f.items.size)
        assertNotNull(f.items[0].published)
    }

    @Test fun jsonFeed() {
        val json = """{"version":"https://jsonfeed.org/version/1.1","title":"J","items":[{"id":"1","url":"https://j.com/1","title":"T","content_html":"<p>x</p>","date_published":"2026-11-02T00:00:00Z"}]}"""
        val f = parser.parse(json.toByteArray())
        assertEquals("J", f.title)
        assertEquals("T", f.items.single().title)
    }

    @Test(expected = Exception::class) fun htmlIsNotAFeed() {
        parser.parse("<html><body>hi</body></html>".toByteArray())
    }

    @Test fun dates() {
        val t = Instant.parse("2026-11-24T10:00:00Z").toEpochMilli()
        assertEquals(t, Dates.parse("Tue, 24 Nov 2026 10:00:00 GMT"))
        assertEquals(t, Dates.parse("24 Nov 2026 10:00:00 +0000"))
        assertEquals(t, Dates.parse("Tue, 24 Nov 2026 05:00:00 EST"))
        assertEquals(t, Dates.parse("Tue, 24 Nov 26 10:00 GMT"))
        assertEquals(t, Dates.parse("2026-11-24T10:00:00Z"))
        assertEquals(t, Dates.parse("2026-11-24T10:00:00.000+00:00"))
        assertEquals(t, Dates.parse("2026-11-24 10:00:00"))
        assertEquals(t, Dates.parse("Tuesday, 24 Nov 2026 10:00:00 +00:00"))
        assertEquals(Instant.parse("2026-11-25T08:00:00Z").toEpochMilli(), Dates.parse("Nov 25, 2026 00:00:00-0800"))
        assertEquals(t, Dates.parse("2026-11-24T10:00:00+0000"))
        assertNull(Dates.parse("garbage"))
    }

    @Test fun opmlRoundTrip() {
        val feeds = listOf(OpmlFeed("A & B", "https://a.com/feed", null, null), OpmlFeed("C", "https://c.com/rss", "https://c.com", "Folder"))
        val parsed = Opml.parse(Opml.write(feeds).byteInputStream(), KXmlParser())
        assertEquals(feeds, parsed)
    }

    @Test fun opmlNested() {
        val x = """<opml><body><outline text="News"><outline text="X" xmlUrl="https://x/feed"/><outline text="Sub"><outline title="Y" xmlUrl="https://y/feed"/></outline></outline><outline text="Z" xmlUrl="https://z"/></body></opml>"""
        val p = Opml.parse(x.byteInputStream(), KXmlParser())
        assertEquals(listOf("News", "Sub", null), p.map { it.folder })
    }

    @Test fun cves() {
        assertEquals(listOf("CVE-2026-1234", "CVE-2025-1234567"), Intel.cves("cve-2026-1234 and CVE-2025-1234567, CVE-2026-1234 again", "CVE-99-1"))
    }

    @Test fun iocs() {
        val text = "C2 at 185.220.101[.]4 and hxxps://evil-domain[.]ru/payload.exe, drop badstuff[.]top. Hash " +
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855 version 1.2.3.4 from report.pdf"
        val r = Intel.iocs(text)
        val values = r.map { it.value }
        assertTrue(values.contains("185.220.101.4"))
        assertTrue(values.contains("https://evil-domain.ru/payload.exe"))
        assertTrue(values.contains("badstuff.top"))
        assertTrue(values.any { it.startsWith("e3b0c442") })
        assertTrue(values.none { it == "1.2.3.4" })
        assertTrue(values.none { it == "report.pdf" })
        assertTrue(values.none { it == "evil-domain.ru" })
        assertEquals("hxxps://evil[.]com/x", Intel.defang("https://evil.com/x"))
    }

    @Test fun adaptive() {
        // Posts every 12h, base 1h → checked every 6h.
        assertEquals(360, Adaptive.intervalMin(60, true, 720, 0, 0, 0, false, 0))
        // Fast poster is never checked more often than the base.
        assertEquals(60, Adaptive.intervalMin(60, true, 10, 0, 0, 0, false, 0))
        // Weekly poster is capped at 12× base.
        assertEquals(720, Adaptive.intervalMin(60, true, 10080, 0, 0, 0, false, 0))
        // Priority and non-adaptive stay at base.
        assertEquals(60, Adaptive.intervalMin(60, true, 10080, 5, 0, 0, true, 0))
        assertEquals(60, Adaptive.intervalMin(60, false, 10080, 5, 0, 0, false, 0))
        // Override wins; errors back off.
        assertEquals(15, Adaptive.intervalMin(60, true, 10080, 0, 0, 15, false, 0))
        assertEquals(240, Adaptive.intervalMin(60, true, 0, 0, 0, 0, false, 2))
        // Unchanged streak slows down.
        assertTrue(Adaptive.intervalMin(60, true, 180, 4, 0, 0, false, 0) > Adaptive.intervalMin(60, true, 180, 0, 0, 0, false, 0))
        val h = 3_600_000L
        assertEquals(120, Adaptive.medianGapMin(listOf(0L, 2 * h, 4 * h, 6 * h, 9 * h).map { it + 1 }))
    }

    @Test fun ftsSanitize() {
        assertEquals("\"fortinet\"* \"rce\"*", Queries.ftsExpression("  fortinet \"rce\" "))
        assertNull(Queries.ftsExpression("\"\" *"))
    }
}
