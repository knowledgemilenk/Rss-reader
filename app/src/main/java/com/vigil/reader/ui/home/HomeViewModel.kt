package com.vigil.reader.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.insertSeparators
import androidx.paging.map
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.vigil.reader.VigilApp
import com.vigil.reader.data.ArticleRow
import com.vigil.reader.data.Feed
import com.vigil.reader.data.Folder
import com.vigil.reader.data.ListFilter
import com.vigil.reader.data.Mode
import com.vigil.reader.data.Queries
import com.vigil.reader.data.Settings
import com.vigil.reader.sync.SyncWorker
import com.vigil.reader.ui.Fmt
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ListItem {
    data class Header(val day: Long, val label: String) : ListItem
    data class Row(val row: ArticleRow) : ListItem
}

data class SyncState(val running: Boolean = false, val done: Int = 0, val total: Int = 0)

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as VigilApp
    private val db = app.db

    val filter: StateFlow<ListFilter> = app.currentFilter
    val settings: StateFlow<Settings?> = app.prefs.flow.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val feeds = db.feeds().observeWithUnread().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val folders = db.feeds().observeFolders().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val totalUnread = db.articles().observeUnread().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    private val hideDup = app.prefs.flow.map { it.hideDuplicates }.distinctUntilChanged()

    val items: Flow<PagingData<ListItem>> = combine(filter, hideDup) { f, h -> f to h }
        .flatMapLatest { (f, h) ->
            Pager(PagingConfig(pageSize = 40, prefetchDistance = 60, initialLoadSize = 80, enablePlaceholders = false)) {
                db.articles().paging(Queries.list(f, h))
            }.flow
        }
        .map { pd ->
            pd.map { ListItem.Row(it) }.insertSeparators { before: ListItem.Row?, after: ListItem.Row? ->
                if (after == null) return@insertSeparators null
                val d = Fmt.epochDay(after.row.publishedAt)
                if (before == null || Fmt.epochDay(before.row.publishedAt) != d) ListItem.Header(d, Fmt.day(after.row.publishedAt)) else null
            }
        }
        .cachedIn(viewModelScope)

    private val wm = WorkManager.getInstance(application)
    val sync: StateFlow<SyncState> = combine(
        wm.getWorkInfosForUniqueWorkFlow(SyncWorker.MANUAL),
        wm.getWorkInfosForUniqueWorkFlow(SyncWorker.PERIODIC),
    ) { a, b ->
        val running = (a + b).firstOrNull { it.state == WorkInfo.State.RUNNING }
        if (running == null) SyncState() else SyncState(
            true, running.progress.getInt(SyncWorker.KEY_DONE, 0), running.progress.getInt(SyncWorker.KEY_TOTAL, 0),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SyncState())

    fun setFilter(f: ListFilter) { app.currentFilter.value = f }
    fun setMode(m: Mode) = setFilter(filter.value.copy(mode = m))
    fun showAll() = setFilter(filter.value.copy(feedId = null, folderId = null))
    fun showFeed(id: Long) = setFilter(filter.value.copy(feedId = id, folderId = null))
    fun showFolder(id: Long) = setFilter(filter.value.copy(folderId = id, feedId = null))
    fun setQuery(q: String) = setFilter(filter.value.copy(query = q))
    fun setRange(from: Long?, to: Long?) = setFilter(filter.value.copy(from = from, to = to))

    fun refresh() = SyncWorker.refreshNow(app)
    fun refreshFeed(id: Long) = SyncWorker.refreshNow(app, listOf(id))

    fun toggleRead(r: ArticleRow) = viewModelScope.launch { db.articles().setRead(listOf(r.id), !r.isRead) }
    fun toggleStar(r: ArticleRow) = viewModelScope.launch { db.articles().setStarred(r.id, !r.isStarred) }
    fun markRead(ids: List<Long>) = viewModelScope.launch { ids.chunked(500).forEach { db.articles().setRead(it, true) } }
    fun markUnread(ids: List<Long>) = viewModelScope.launch { ids.chunked(500).forEach { db.articles().setRead(it, false) } }

    /** Marks everything in the current view read; returns ids for undo. */
    suspend fun markAllRead(): List<Long> {
        val ids = db.articles().ids(Queries.ids(filter.value, settings.value?.hideDuplicates ?: true, unreadOnly = true))
        ids.chunked(500).forEach { db.articles().setRead(it, true) }
        return ids
    }

    fun saveFeed(feed: Feed, folderName: String) = viewModelScope.launch {
        val folderId = folderName.trim().takeIf { it.isNotEmpty() }?.let { n ->
            db.feeds().folderByName(n)?.id ?: db.feeds().insertFolder(Folder(name = n))
        }
        val old = db.feeds().get(feed.id)
        var f = feed.copy(folderId = folderId)
        if (old != null && (old.intervalOverrideMin != f.intervalOverrideMin || old.priority != f.priority)) {
            f = f.copy(nextFetchAt = minOf(f.nextFetchAt, System.currentTimeMillis() + (f.intervalOverrideMin.coerceAtLeast(15)) * 60_000L))
        }
        db.feeds().update(f)
    }

    fun deleteFeed(feed: Feed) = viewModelScope.launch {
        db.feeds().delete(feed)
        if (filter.value.feedId == feed.id) showAll()
    }

    fun markFeedRead(feedId: Long) = viewModelScope.launch {
        val ids = db.articles().ids(Queries.ids(ListFilter(feedId = feedId), false, unreadOnly = true))
        ids.chunked(500).forEach { db.articles().setRead(it, true) }
    }

    fun renameFolder(id: Long, name: String) = viewModelScope.launch { if (name.isNotBlank()) db.feeds().renameFolder(id, name.trim()) }
    fun deleteFolder(id: Long) = viewModelScope.launch {
        db.feeds().clearFolder(id); db.feeds().deleteFolder(id)
        if (filter.value.folderId == id) showAll()
    }
}
