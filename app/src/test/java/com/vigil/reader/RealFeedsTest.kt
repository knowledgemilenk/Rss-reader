package com.vigil.reader

import com.vigil.reader.parse.FeedParser
import org.junit.Test
import org.kxml2.io.KXmlParser
import java.io.File

class RealFeedsTest {
    @Test fun parseDownloadedFeeds() {
        val dir = System.getenv("FEED_DIR") ?: return
        val p = FeedParser { KXmlParser() }
        File(dir).listFiles()!!.sortedBy { it.name.substringBefore('.').toInt() }.forEach { f ->
            val r = runCatching { p.parse(f.readBytes()) }
            val msg = r.fold({ feed ->
                val dated = feed.items.count { it.published != null }
                "items=${feed.items.size} dated=$dated title=${feed.title} first=${feed.items.firstOrNull()?.title?.take(50)}"
            }, { "ERROR ${it.message}" })
            println("${f.name}: $msg")
        }
    }
}
