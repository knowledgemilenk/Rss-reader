package com.vigil.reader

import android.app.Application
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.vigil.reader.data.AppDatabase
import com.vigil.reader.data.ExportFormat
import com.vigil.reader.data.ListFilter
import com.vigil.reader.data.Mode
import com.vigil.reader.data.Prefs
import com.vigil.reader.data.Queries
import com.vigil.reader.data.Repository
import com.vigil.reader.data.StarterFeeds
import com.vigil.reader.parse.OpmlFeed
import com.vigil.reader.sync.Adaptive
import com.vigil.reader.sync.Notifier
import com.vigil.reader.sync.SyncEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SyncEndToEndTest {
    @Test fun fullCycle() = runBlocking {
        if (System.getenv("E2E") == null) return@runBlocking
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
        val prefs = Prefs(ctx)
        val engine = SyncEngine(ctx, db, prefs, Notifier(ctx))
        val repo = Repository(ctx, db, prefs)

        val added = repo.addFeeds(StarterFeeds.all.map { OpmlFeed(it.title, it.url, null, it.folder) })
        assertEquals(StarterFeeds.all.size, added.added)
        db.misc().insertKeyword(com.vigil.reader.data.Keyword(term = "microsoft", kind = 0))

        val first = engine.sync(force = true)
        println("FIRST  $first")
        assertTrue(first.newArticles > 300)

        val due = engine.sync(force = false)
        println("DUE    $due")
        assertEquals(0, due.checked)

        val again = engine.sync(force = true)
        println("AGAIN  $again")
        assertTrue(again.newArticles < 20)

        engine.refreshKev(null)
        val kev = db.misc().kevIds().size
        println("KEV entries $kev")

        val ids = db.articles().ids(Queries.ids(ListFilter(), true))
        val cve = db.articles().count(Queries.count(ListFilter(mode = Mode.CVE), true))
        val watch = db.articles().count(Queries.count(ListFilter(mode = Mode.WATCH), true))
        val search = db.articles().count(Queries.count(ListFilter(query = "ransomware"), true))
        val dups = db.articles().count(Queries.count(ListFilter(), false)) - ids.size
        println("ARTICLES ${ids.size} cve=$cve watch/kev=$watch search(ransomware)=$search collapsedDuplicates=$dups")

        val out = File(ctx.cacheDir, "export.md")
        val n = repo.exportArticles(Uri.fromFile(out), ListFilter(from = System.currentTimeMillis() - 3 * 86_400_000L), ExportFormat.MARKDOWN)
        println("EXPORT $n articles, ${out.length()} bytes\n" + out.readText().lines().take(8).joinToString("\n"))

        println("SCHEDULE (base 60 min, adaptive):")
        db.feeds().all().sortedBy { it.title }.forEach { f ->
            val i = Adaptive.intervalMin(60, true, f.postIntervalMin, f.unchangedStreak, f.ttlMin, f.intervalOverrideMin, f.priority, f.errorCount)
            println("  %-34s posts~%6s  check every %5s %s".format(f.title.take(34), if (f.postIntervalMin > 0) "${f.postIntervalMin}m" else "?", "${i}m", f.lastError ?: ""))
        }
        println("CHECKS/HOUR adaptive=%.1f fixed=%.1f".format(
            Adaptive.checksPerHour(60, true, db.feeds().scheduleInputs()), Adaptive.checksPerHour(60, false, db.feeds().scheduleInputs()),
        ))
        engine.cleanup(30)
    }
}
