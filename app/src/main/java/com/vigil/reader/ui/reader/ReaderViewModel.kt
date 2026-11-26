package com.vigil.reader.ui.reader

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.vigil.reader.VigilApp
import com.vigil.reader.data.Article
import com.vigil.reader.data.Feed
import com.vigil.reader.data.KevEntry
import com.vigil.reader.data.Queries
import com.vigil.reader.net.Http
import com.vigil.reader.parse.Intel
import com.vigil.reader.parse.Readability
import com.vigil.reader.parse.Text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ReaderContent(
    val article: Article,
    val feed: Feed?,
    val body: String,
    val showingFull: Boolean,
    val kev: List<KevEntry>,
    val alsoOn: List<String>,
)

class ReaderViewModel(application: Application, handle: SavedStateHandle) : AndroidViewModel(application) {
    private val app = application as VigilApp
    private val db = app.db
    private val id: Long = handle["id"] ?: 0L

    private val _content = MutableStateFlow<ReaderContent?>(null)
    val content: StateFlow<ReaderContent?> = _content.asStateFlow()
    val loadingFull = MutableStateFlow(false)
    val message = MutableStateFlow<String?>(null)
    val settings = app.prefs.flow

    private var full = false

    init {
        viewModelScope.launch {
            val a = db.articles().get(id) ?: return@launch
            if (!a.isRead) db.articles().setRead(listOf(id), true)
            val feed = db.feeds().get(a.feedId)
            full = a.fullContent != null || feed?.fullText == true
            render(a.copy(isRead = true), feed)
            if (feed?.fullText == true && a.fullContent == null) fetchFull()
        }
    }

    private suspend fun render(a: Article, feed: Feed?) {
        val c = withContext(Dispatchers.Default) {
            val raw = if (full && a.fullContent != null) a.fullContent else a.content ?: "<p>${a.summary}</p>"
            val body = Readability.sanitize(raw, a.url ?: feed?.siteUrl)
            val cves = a.cves?.split(',').orEmpty()
            ReaderContent(
                article = a, feed = feed, body = body, showingFull = full && a.fullContent != null,
                kev = if (cves.isEmpty()) emptyList() else db.misc().kevFor(cves),
                alsoOn = if (a.dupCount > 0) db.articles().duplicateSources(a.id) else emptyList(),
            )
        }
        _content.value = c
    }

    private suspend fun reload() {
        val a = db.articles().get(id) ?: return
        render(a, _content.value?.feed)
    }

    fun toggleStar() = viewModelScope.launch {
        val a = _content.value?.article ?: return@launch
        db.articles().setStarred(a.id, !a.isStarred); reload()
    }

    fun markUnread() = viewModelScope.launch { db.articles().setRead(listOf(id), false); reload() }

    fun toggleFull() = viewModelScope.launch {
        val a = _content.value?.article ?: return@launch
        if (full) { full = false; reload(); return@launch }
        full = true
        if (a.fullContent == null) fetchFull() else reload()
    }

    private suspend fun fetchFull() {
        val a = _content.value?.article ?: return
        val url = a.url ?: return
        loadingFull.value = true
        val html = withContext(Dispatchers.IO) {
            runCatching {
                Http.client(app).newCall(Http.get(app, url)).execute().use { r ->
                    if (!r.isSuccessful) null else Readability.extract(String(Http.readCapped(r), Charsets.UTF_8), r.request.url.toString())
                }
            }.getOrNull()
        }
        loadingFull.value = false
        if (html == null) { full = false; message.value = "Couldn't extract the full article"; return }
        db.articles().setFullContent(a.id, html)
        // Pick up CVEs that only appear in the full text.
        val more = Intel.cves(Text.plain(html))
        if (more.isNotEmpty()) {
            val merged = (a.cves?.split(',').orEmpty() + more).distinct()
            val kev = db.misc().kevFor(merged).isNotEmpty()
            db.articles().update(db.articles().get(a.id)!!.copy(cves = merged.joinToString(","), isKev = kev || a.isKev))
        }
        reload()
    }

    fun iocs(): List<Intel.Ioc> {
        val c = _content.value ?: return emptyList()
        val hosts = listOfNotNull(c.article.url, c.feed?.siteUrl, c.feed?.url)
            .mapNotNull { runCatching { java.net.URI(it).host?.removePrefix("www.") }.getOrNull() }.toSet()
        return Intel.iocs(Text.plain(c.body), hosts)
    }

    suspend fun neighbor(older: Boolean): Long? {
        val a = _content.value?.article ?: return null
        val hide = app.prefs.current().hideDuplicates
        return db.articles().ids(Queries.neighbor(app.currentFilter.value, hide, a.publishedAt, a.id, older)).firstOrNull()
    }
}
