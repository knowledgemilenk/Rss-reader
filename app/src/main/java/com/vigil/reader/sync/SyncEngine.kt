package com.vigil.reader.sync

import android.content.Context
import androidx.room.withTransaction
import com.vigil.reader.data.AppDatabase
import com.vigil.reader.data.Article
import com.vigil.reader.data.Feed
import com.vigil.reader.data.Prefs
import com.vigil.reader.data.Tombstone
import com.vigil.reader.net.FeedFetcher
import com.vigil.reader.net.FetchResult
import com.vigil.reader.net.KevClient
import com.vigil.reader.parse.Intel
import com.vigil.reader.parse.Text
import com.vigil.reader.widget.UnreadWidget
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

data class NewArticle(val id: Long, val feedId: Long, val feedTitle: String, val title: String, val watch: Boolean, val kev: Boolean)

data class SyncStats(val checked: Int, val notModified: Int, val newArticles: Int, val errors: Int, val bytes: Long, val durationMs: Long)

class SyncEngine(
    private val context: Context,
    private val db: AppDatabase,
    private val prefs: Prefs,
    private val notifier: Notifier,
) {
    private val fetcher = FeedFetcher(context)
    private val runLock = Mutex()

    companion object {
        const val GLOBAL_CONCURRENCY = 8
        const val PER_HOST_CONCURRENCY = 2
        /** WorkManager stops a worker after 10 minutes; stop starting new checks before that. */
        const val TIME_BUDGET_MS = 8L * 60_000 + 30_000
        private const val DAY_MS = 86_400_000L
    }

    suspend fun sync(
        force: Boolean,
        feedIds: List<Long>? = null,
        progress: suspend (done: Int, total: Int) -> Unit = { _, _ -> },
    ): SyncStats = runLock.withLock {
        val s = prefs.current()
        val base = if (s.baseIntervalMin > 0) s.baseIntervalMin else 60
        val start = System.currentTimeMillis()
        val feedDao = db.feeds()
        val feeds: List<Feed> = when {
            feedIds != null -> feedDao.byIds(feedIds)
            force -> feedDao.all()
            // Include sources that fall due within the next quarter interval so none waits a full extra period.
            else -> feedDao.due(start + base * 60_000L / 4, 100_000)
        }
        val keywords = db.misc().keywords()
        val watch = keywords.filter { it.kind == 0 }.map { it.term.lowercase() }
        val mute = keywords.filter { it.kind == 1 }.map { it.term.lowercase() }
        val kevSet: Set<String> = if (s.kev) db.misc().kevIds().toHashSet() else emptySet()

        val checked = AtomicInteger()
        val notModified = AtomicInteger()
        val errors = AtomicInteger()
        val newCount = AtomicInteger()
        val bytes = AtomicLong()
        val fresh = ConcurrentLinkedQueue<NewArticle>()
        val global = Semaphore(GLOBAL_CONCURRENCY)
        val hosts = ConcurrentHashMap<String, Semaphore>()
        val done = AtomicInteger()
        val deadline = start + TIME_BUDGET_MS

        coroutineScope {
            for (feed in feeds) launch {
                val host = runCatching { java.net.URI(feed.url).host ?: "" }.getOrDefault("")
                hosts.getOrPut(host) { Semaphore(PER_HOST_CONCURRENCY) }.withPermit {
                    global.withPermit {
                        if (System.currentTimeMillis() > deadline) return@withPermit
                        checked.incrementAndGet()
                        val r = fetcher.fetch(feed, conditional = true)
                        bytes.addAndGet(r.bytes)
                        val now = System.currentTimeMillis()
                        try {
                            when (r) {
                                is FetchResult.NotModified -> { notModified.incrementAndGet(); feedDao.update(idle(feed, now, base, s.adaptive, null, null)) }
                                is FetchResult.Unchanged -> { notModified.incrementAndGet(); feedDao.update(idle(feed, now, base, s.adaptive, r.etag, r.lastModified)) }
                                is FetchResult.Failed -> {
                                    errors.incrementAndGet()
                                    val f = feed.copy(errorCount = feed.errorCount + 1, lastError = r.message, lastFetchAt = now)
                                    val wait = maxOf(Adaptive.jitterMs(interval(f, base, s.adaptive)), r.retryAfterSec * 1000)
                                    feedDao.update(f.copy(nextFetchAt = now + wait))
                                }
                                is FetchResult.Updated -> {
                                    val added = store(feed, r, now, base, s.adaptive, s.retentionDays, watch, mute, kevSet)
                                    newCount.addAndGet(added.size)
                                    if (feed.lastFetchAt != 0L && feed.notify) fresh.addAll(added)
                                }
                            }
                        } catch (e: Exception) {
                            errors.incrementAndGet()
                        }
                    }
                }
                progress(done.incrementAndGet(), feeds.size)
            }
        }

        val end = System.currentTimeMillis()
        if (s.kev && end - s.kevFetchedAt > DAY_MS) refreshKev(s.kevEtag)
        if (end - s.cleanupAt > DAY_MS) cleanup(s.retentionDays)
        val stats = SyncStats(checked.get(), notModified.get(), newCount.get(), errors.get(), bytes.get(), end - start)
        prefs.update {
            it.copy(
                lastSyncAt = end, lastChecked = stats.checked, lastNotModified = stats.notModified, lastNew = stats.newArticles,
                lastErrors = stats.errors, lastBytes = stats.bytes, lastDurationMs = stats.durationMs,
            )
        }
        if (fresh.isNotEmpty()) notifier.notifyNew(fresh.toList(), prefs.current())
        UnreadWidget.refresh(context)
        stats
    }

    private fun interval(f: Feed, base: Int, adaptive: Boolean) = Adaptive.intervalMin(
        base, adaptive, f.postIntervalMin, f.unchangedStreak, f.ttlMin, f.intervalOverrideMin, f.priority, f.errorCount,
    )

    private fun idle(feed: Feed, now: Long, base: Int, adaptive: Boolean, etag: String?, lm: String?): Feed {
        val f = feed.copy(
            lastFetchAt = now, errorCount = 0, lastError = null, unchangedStreak = feed.unchangedStreak + 1,
            etag = etag ?: feed.etag, lastModified = lm ?: feed.lastModified,
        )
        return f.copy(nextFetchAt = now + Adaptive.jitterMs(interval(f, base, adaptive)))
    }

    private suspend fun store(
        feed: Feed, r: FetchResult.Updated, now: Long, base: Int, adaptive: Boolean, retentionDays: Int,
        watch: List<String>, mute: List<String>, kevSet: Set<String>,
    ): List<NewArticle> {
        val dao = db.articles()
        val initial = feed.lastFetchAt == 0L
        val existing: Set<String> = if (initial) emptySet() else dao.guids(feed.id).toHashSet()
        val tomb: Set<Long> = if (initial) emptySet() else db.misc().tombstones(feed.id).toHashSet()
        val cutoff = if (retentionDays > 0) now - retentionDays * DAY_MS else 0L
        val title = feed.title.takeIf { it.isNotBlank() && it != feed.url } ?: r.feed.title ?: feed.title

        val candidates = ArrayList<Article>()
        for (item in r.feed.items) {
            if (item.guid in existing || Text.hash(item.guid) in tomb) continue
            val pub = item.published?.takeIf { it <= now + 3_600_000 } ?: now
            if (cutoff > 0 && pub < cutoff) continue
            val summary = Text.plain(item.summaryHtml ?: item.contentHtml, 600)
            val cves = Intel.cves(item.title, item.summaryHtml, item.contentHtml)
            val hay = buildString { append(item.title).append(' ').append(summary).append(' ').append(cves.joinToString(" ")) }.lowercase()
            val muted = mute.any { hay.contains(it) }
            candidates += Article(
                feedId = feed.id, guid = item.guid, url = item.url, title = item.title, author = item.author,
                summary = summary, content = item.contentHtml ?: item.summaryHtml, imageUrl = item.imageUrl,
                publishedAt = pub, fetchedAt = now, isRead = muted, muted = muted,
                cves = cves.takeIf { it.isNotEmpty() }?.joinToString(","),
                isKev = cves.any { it in kevSet },
                watchHit = !muted && watch.any { hay.contains(it) },
                clusterKey = Text.clusterKey(item.title),
            )
        }

        val learned = Adaptive.medianGapMin(r.feed.items.mapNotNull { it.published })
        val out = ArrayList<NewArticle>()
        db.withTransaction {
            val ids = if (candidates.isEmpty()) emptyList() else dao.insertAll(candidates)
            ids.forEachIndexed { i, id ->
                if (id <= 0) return@forEachIndexed
                val a = candidates[i]
                var dup = false
                if (a.clusterKey != 0L) {
                    dao.findCluster(a.clusterKey, feed.id, a.publishedAt - 3 * DAY_MS)?.let { orig ->
                        if (orig != id) { dao.markDuplicate(id, orig); dao.incDup(orig); dup = true }
                    }
                }
                if (!a.muted && !dup) out += NewArticle(id, feed.id, title, a.title, a.watchHit, a.isKev)
            }
            val changed = ids.any { it > 0 }
            val f = feed.copy(
                title = title,
                siteUrl = feed.siteUrl ?: r.feed.siteUrl,
                etag = r.etag, lastModified = r.lastModified, contentHash = r.hash,
                lastFetchAt = now, errorCount = 0, lastError = null,
                unchangedStreak = if (changed) 0 else feed.unchangedStreak + 1,
                postIntervalMin = if (learned > 0) learned else feed.postIntervalMin,
                ttlMin = r.feed.ttlMin,
            )
            db.feeds().update(f.copy(nextFetchAt = now + Adaptive.jitterMs(interval(f, base, adaptive))))
        }
        return out
    }

    suspend fun refreshKev(etag: String?) {
        runCatching {
            val res = KevClient(context).fetch(etag)
            res.entries?.let { db.misc().insertKev(it) }
            prefs.update { it.copy(kevEtag = res.etag ?: "", kevFetchedAt = System.currentTimeMillis()) }
            applyKev()
        }
    }

    suspend fun applyKev() {
        val kev = db.misc().kevIds().toHashSet()
        if (kev.isEmpty()) return
        val ids = db.articles().cveArticlesNotKev().filter { r -> r.cves.split(',').any { it in kev } }.map { it.id }
        ids.chunked(500).forEach { db.articles().setKev(it) }
    }

    suspend fun cleanup(retentionDays: Int) {
        val now = System.currentTimeMillis()
        var removed = 0
        if (retentionDays > 0) {
            val cutoff = now - retentionDays * DAY_MS
            while (true) {
                val batch = db.articles().expired(cutoff)
                if (batch.isEmpty()) break
                db.withTransaction {
                    db.misc().insertTombstones(batch.map { Tombstone(it.feedId, Text.hash(it.guid), now) })
                    batch.map { it.id }.chunked(500).forEach { db.articles().delete(it) }
                }
                removed += batch.size
            }
        }
        db.misc().pruneTombstones(now - 180 * DAY_MS)
        if (removed > 2000) runCatching { db.openHelper.writableDatabase.execSQL("VACUUM") }
        prefs.update { it.copy(cleanupAt = now) }
    }
}
