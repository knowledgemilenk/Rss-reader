package com.vigil.reader.data

import androidx.sqlite.db.SimpleSQLiteQuery

enum class Mode { ALL, UNREAD, STARRED, WATCH, CVE }

data class ListFilter(
    val mode: Mode = Mode.ALL,
    val feedId: Long? = null,
    val folderId: Long? = null,
    val query: String = "",
    val from: Long? = null,
    /** Exclusive end. */
    val to: Long? = null,
)

object Queries {
    private const val ROW_COLUMNS =
        "a.id, a.feedId, a.title, substr(a.summary, 1, 240) AS summary, a.imageUrl, a.url, a.publishedAt, a.isRead, a.isStarred, " +
            "a.cves, a.isKev, a.watchHit, a.dupCount, f.title AS feedTitle, f.openInBrowser AS openInBrowser"

    fun ftsExpression(q: String): String? {
        val terms = q.split(Regex("\\s+")).map { it.replace(Regex("[\"*^():]"), "") }.filter { it.isNotEmpty() }
        if (terms.isEmpty()) return null
        return terms.joinToString(" ") { "\"$it\"*" }
    }

    private fun from(f: ListFilter): String {
        val fts = ftsExpression(f.query) != null
        return "FROM articles a JOIN feeds f ON f.id = a.feedId" + if (fts) " JOIN articles_fts ON articles_fts.rowid = a.id" else ""
    }

    private fun where(f: ListFilter, hideDuplicates: Boolean, args: MutableList<Any>): String {
        val c = ArrayList<String>()
        if (f.mode != Mode.STARRED) c += "a.muted = 0"
        if (hideDuplicates && f.mode != Mode.STARRED) c += "a.duplicateOf = 0"
        when (f.mode) {
            Mode.ALL -> {}
            Mode.UNREAD -> c += "a.isRead = 0"
            Mode.STARRED -> c += "a.isStarred = 1"
            Mode.WATCH -> c += "(a.watchHit = 1 OR a.isKev = 1)"
            Mode.CVE -> c += "a.cves IS NOT NULL"
        }
        f.feedId?.let { c += "a.feedId = ?"; args += it }
        f.folderId?.let { c += "f.folderId = ?"; args += it }
        f.from?.let { c += "a.publishedAt >= ?"; args += it }
        f.to?.let { c += "a.publishedAt < ?"; args += it }
        ftsExpression(f.query)?.let { c += "articles_fts MATCH ?"; args += it }
        return if (c.isEmpty()) "" else " WHERE " + c.joinToString(" AND ")
    }

    fun list(f: ListFilter, hideDuplicates: Boolean): SimpleSQLiteQuery {
        val args = ArrayList<Any>()
        val sql = "SELECT $ROW_COLUMNS ${from(f)}${where(f, hideDuplicates, args)} ORDER BY a.publishedAt DESC, a.id DESC"
        return SimpleSQLiteQuery(sql, args.toTypedArray())
    }

    fun ids(f: ListFilter, hideDuplicates: Boolean, unreadOnly: Boolean = false): SimpleSQLiteQuery {
        val args = ArrayList<Any>()
        var w = where(f, hideDuplicates, args)
        if (unreadOnly) w += if (w.isEmpty()) " WHERE a.isRead = 0" else " AND a.isRead = 0"
        return SimpleSQLiteQuery("SELECT a.id ${from(f)}$w", args.toTypedArray())
    }

    fun count(f: ListFilter, hideDuplicates: Boolean): SimpleSQLiteQuery {
        val args = ArrayList<Any>()
        return SimpleSQLiteQuery("SELECT COUNT(*) ${from(f)}${where(f, hideDuplicates, args)}", args.toTypedArray())
    }

    /** Next (older) or previous (newer) article in the same list. */
    fun neighbor(f: ListFilter, hideDuplicates: Boolean, publishedAt: Long, id: Long, older: Boolean): SimpleSQLiteQuery {
        val args = ArrayList<Any>()
        var w = where(f, hideDuplicates, args)
        val cond = if (older) "(a.publishedAt < ? OR (a.publishedAt = ? AND a.id < ?))" else "(a.publishedAt > ? OR (a.publishedAt = ? AND a.id > ?))"
        w += (if (w.isEmpty()) " WHERE " else " AND ") + cond
        args += publishedAt; args += publishedAt; args += id
        val order = if (older) "a.publishedAt DESC, a.id DESC" else "a.publishedAt ASC, a.id ASC"
        return SimpleSQLiteQuery("SELECT a.id ${from(f)}$w ORDER BY $order LIMIT 1", args.toTypedArray())
    }

    fun export(f: ListFilter, hideDuplicates: Boolean): SimpleSQLiteQuery {
        val args = ArrayList<Any>()
        val sql = "SELECT a.*, f.title AS feedTitle ${from(f)}${where(f, hideDuplicates, args)} ORDER BY a.publishedAt DESC, a.id DESC LIMIT 50000"
        return SimpleSQLiteQuery(sql, args.toTypedArray())
    }
}
