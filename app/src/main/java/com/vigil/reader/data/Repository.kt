package com.vigil.reader.data

import android.content.Context
import android.net.Uri
import android.util.Xml
import androidx.room.withTransaction
import com.vigil.reader.parse.Opml
import com.vigil.reader.parse.OpmlFeed
import com.vigil.reader.parse.Text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

enum class ExportFormat(val ext: String, val mime: String) {
    MARKDOWN("md", "text/markdown"), HTML("html", "text/html"), CSV("csv", "text/csv"), JSON("json", "application/json")
}

class Repository(private val context: Context, private val db: AppDatabase, private val prefs: Prefs) {

    data class AddResult(val added: Int, val skipped: Int)

    /** Bulk insert in one transaction; handles very large OPML files quickly. */
    suspend fun addFeeds(feeds: List<OpmlFeed>, priorityUrls: Set<String> = emptySet()): AddResult = withContext(Dispatchers.IO) {
        var added = 0
        db.withTransaction {
            val folderIds = HashMap<String, Long>()
            for (name in feeds.mapNotNull { it.folder }.distinct()) {
                val existing = db.feeds().folderByName(name)
                folderIds[name] = existing?.id ?: db.feeds().insertFolder(Folder(name = name))
            }
            feeds.chunked(500).forEach { chunk ->
                val ids = db.feeds().insertAll(chunk.map {
                    Feed(
                        title = it.title, url = it.xmlUrl, siteUrl = it.htmlUrl,
                        folderId = it.folder?.let(folderIds::get), priority = it.xmlUrl in priorityUrls,
                    )
                })
                added += ids.count { it > 0 }
            }
        }
        AddResult(added, feeds.size - added)
    }

    suspend fun addFeed(url: String, title: String, siteUrl: String?, folder: String?): Long = withContext(Dispatchers.IO) {
        db.feeds().byUrl(url)?.let { return@withContext it.id }
        val folderId = folder?.takeIf { it.isNotBlank() }?.let { name ->
            db.feeds().folderByName(name)?.id ?: db.feeds().insertFolder(Folder(name = name))
        }
        db.feeds().insert(Feed(title = title, url = url, siteUrl = siteUrl, folderId = folderId))
    }

    suspend fun importOpml(uri: Uri): AddResult = withContext(Dispatchers.IO) {
        val list = context.contentResolver.openInputStream(uri)!!.use { Opml.parse(it, Xml.newPullParser()) }
        addFeeds(list)
    }

    suspend fun exportOpml(uri: Uri) = withContext(Dispatchers.IO) {
        val folders = db.feeds().folders().associateBy { it.id }
        val feeds = db.feeds().all().map { OpmlFeed(it.title, it.url, it.siteUrl, it.folderId?.let { id -> folders[id]?.name }) }
        context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(Opml.write(feeds).toByteArray()) }
    }

    suspend fun exportArticles(uri: Uri, filter: ListFilter, format: ExportFormat): Int = withContext(Dispatchers.IO) {
        val rows = db.articles().export(Queries.export(filter, true))
        context.contentResolver.openOutputStream(uri, "wt")!!.use { writeExport(it, rows, format) }
        rows.size
    }

    private fun writeExport(out: OutputStream, rows: List<ExportRow>, format: ExportFormat) {
        val zone = ZoneId.systemDefault()
        val dayFmt = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy")
        val timeFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
        fun day(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).format(dayFmt)
        fun time(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).format(timeFmt)
        fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        val w = out.bufferedWriter()
        when (format) {
            ExportFormat.MARKDOWN -> {
                w.write("# Vigil export\n")
                var current = ""
                for (r in rows) {
                    val d = day(r.article.publishedAt)
                    if (d != current) { current = d; w.write("\n## $d\n\n") }
                    val a = r.article
                    w.write("- [${a.title.replace("[", "\\[").replace("]", "\\]")}](${a.url ?: ""}) — ${r.feedTitle}")
                    a.cves?.let { w.write(" · ${it.replace(",", ", ")}") }
                    if (a.isKev) w.write(" · KEV")
                    w.write("\n")
                    if (a.summary.isNotBlank()) w.write("  > ${Text.plain(a.summary, 300)}\n")
                }
            }
            ExportFormat.HTML -> {
                w.write("<!doctype html><meta charset=utf-8><title>Vigil export</title><style>body{font:16px/1.5 system-ui;max-width:760px;margin:2em auto;padding:0 1em}h2{margin-top:2em;border-bottom:1px solid #ccc}li{margin:.6em 0}small{color:#666}</style><h1>Vigil export</h1>")
                var current = ""
                for (r in rows) {
                    val d = day(r.article.publishedAt)
                    if (d != current) { if (current.isNotEmpty()) w.write("</ul>"); current = d; w.write("<h2>${esc(d)}</h2><ul>") }
                    val a = r.article
                    w.write("<li><a href=\"${esc(a.url ?: "")}\">${esc(a.title)}</a><br><small>${esc(r.feedTitle)} · ${time(a.publishedAt)}${a.cves?.let { " · " + esc(it.replace(",", ", ")) } ?: ""}${if (a.isKev) " · KEV" else ""}</small></li>")
                }
                if (current.isNotEmpty()) w.write("</ul>")
            }
            ExportFormat.CSV -> {
                fun q(s: String?) = "\"" + (s ?: "").replace("\"", "\"\"") + "\""
                w.write("date,source,title,url,cves,kev,starred,read,summary\n")
                for (r in rows) {
                    val a = r.article
                    w.write(listOf(q(time(a.publishedAt)), q(r.feedTitle), q(a.title), q(a.url), q(a.cves?.replace(",", " ")), a.isKev.toString(), a.isStarred.toString(), a.isRead.toString(), q(Text.plain(a.summary, 500))).joinToString(","))
                    w.write("\n")
                }
            }
            ExportFormat.JSON -> {
                val arr = JSONArray()
                for (r in rows) {
                    val a = r.article
                    arr.put(JSONObject().apply {
                        put("date", Instant.ofEpochMilli(a.publishedAt).toString()); put("source", r.feedTitle); put("title", a.title)
                        put("url", a.url ?: ""); put("author", a.author ?: ""); put("summary", a.summary)
                        put("cves", JSONArray(a.cves?.split(",") ?: emptyList<String>())); put("kev", a.isKev)
                        put("starred", a.isStarred); put("read", a.isRead)
                    })
                }
                w.write(arr.toString(2))
            }
        }
        w.flush()
    }

    suspend fun backup(uri: Uri) = withContext(Dispatchers.IO) {
        val folders = db.feeds().folders().associateBy { it.id }
        val o = JSONObject()
        o.put("version", 1)
        o.put("feeds", JSONArray().apply {
            db.feeds().all().forEach { f ->
                put(JSONObject().apply {
                    put("title", f.title); put("url", f.url); put("siteUrl", f.siteUrl ?: ""); put("folder", f.folderId?.let { folders[it]?.name } ?: "")
                    put("interval", f.intervalOverrideMin); put("priority", f.priority); put("notify", f.notify)
                    put("fullText", f.fullText); put("browser", f.openInBrowser)
                })
            }
        })
        o.put("keywords", JSONArray().apply { db.misc().keywords().forEach { put(JSONObject().put("term", it.term).put("kind", it.kind)) } })
        val feedUrls = db.feeds().all().associate { it.id to it.url }
        o.put("starred", JSONArray().apply {
            db.articles().starred().forEach { a ->
                put(JSONObject().apply {
                    put("feed", feedUrls[a.feedId]); put("guid", a.guid); put("url", a.url ?: ""); put("title", a.title)
                    put("summary", a.summary); put("content", a.fullContent ?: a.content ?: ""); put("published", a.publishedAt); put("cves", a.cves ?: "")
                })
            }
        })
        context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(o.toString().toByteArray()) }
    }

    suspend fun restore(uri: Uri): Int = withContext(Dispatchers.IO) {
        val text = context.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }
        val o = JSONObject(text)
        val feeds = o.optJSONArray("feeds") ?: JSONArray()
        val list = (0 until feeds.length()).map { feeds.getJSONObject(it) }
        addFeeds(list.map { OpmlFeed(it.getString("title"), it.getString("url"), it.optString("siteUrl").ifEmpty { null }, it.optString("folder").ifEmpty { null }) })
        db.withTransaction {
            list.forEach { j ->
                db.feeds().byUrl(j.getString("url"))?.let { f ->
                    db.feeds().update(f.copy(
                        intervalOverrideMin = j.optInt("interval"), priority = j.optBoolean("priority"), notify = j.optBoolean("notify", true),
                        fullText = j.optBoolean("fullText"), openInBrowser = j.optBoolean("browser"),
                    ))
                }
            }
            o.optJSONArray("keywords")?.let { k ->
                for (i in 0 until k.length()) k.getJSONObject(i).let { db.misc().insertKeyword(Keyword(term = it.getString("term"), kind = it.getInt("kind"))) }
            }
            o.optJSONArray("starred")?.let { s ->
                val now = System.currentTimeMillis()
                for (i in 0 until s.length()) {
                    val j = s.getJSONObject(i)
                    val feed = db.feeds().byUrl(j.optString("feed")) ?: continue
                    db.articles().insertAll(listOf(Article(
                        feedId = feed.id, guid = j.getString("guid"), url = j.optString("url").ifEmpty { null }, title = j.getString("title"),
                        author = null, summary = j.optString("summary"), content = j.optString("content").ifEmpty { null }, imageUrl = null,
                        publishedAt = j.optLong("published", now), fetchedAt = now, isRead = true, isStarred = true,
                        cves = j.optString("cves").ifEmpty { null },
                    )))
                }
            }
        }
        list.size
    }
}
