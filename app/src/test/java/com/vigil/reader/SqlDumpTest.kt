package com.vigil.reader

import com.vigil.reader.data.ListFilter
import com.vigil.reader.data.Mode
import com.vigil.reader.data.Queries
import org.junit.Test
import java.io.File

class SqlDumpTest {
    @Test fun dump() {
        val out = System.getenv("SQL_OUT") ?: return
        val filters = listOf(
            ListFilter(), ListFilter(mode = Mode.UNREAD, feedId = 1), ListFilter(mode = Mode.STARRED, folderId = 1),
            ListFilter(mode = Mode.WATCH, query = "fortinet rce", from = 0, to = Long.MAX_VALUE), ListFilter(mode = Mode.CVE, query = "x"),
        )
        val sb = StringBuilder()
        fun add(q: androidx.sqlite.db.SimpleSQLiteQuery) {
            val args = arrayOfNulls<Any>(q.argCount)
            val rec = object : androidx.sqlite.db.SupportSQLiteProgram {
                override fun bindNull(index: Int) { args[index - 1] = null }
                override fun bindLong(index: Int, value: Long) { args[index - 1] = value }
                override fun bindDouble(index: Int, value: Double) { args[index - 1] = value }
                override fun bindString(index: Int, value: String) { args[index - 1] = value }
                override fun bindBlob(index: Int, value: ByteArray) { args[index - 1] = value }
                override fun clearBindings() {}
                override fun close() {}
            }
            q.bindTo(rec)
            sb.append(q.sql).append("\u0001").append(args.joinToString("\u0002") { it.toString() }).append("\n")
        }
        for (f in filters) for (h in listOf(true, false)) {
            add(Queries.list(f, h)); add(Queries.ids(f, h, true)); add(Queries.count(f, h))
            add(Queries.neighbor(f, h, 100, 5, true)); add(Queries.neighbor(f, h, 100, 5, false)); add(Queries.export(f, h))
        }
        File(out).writeText(sb.toString())
    }
}
