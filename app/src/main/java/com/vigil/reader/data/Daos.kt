package com.vigil.reader.data

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Update
import androidx.sqlite.db.SupportSQLiteQuery
import kotlinx.coroutines.flow.Flow

@Dao
interface FeedDao {
    @Query(
        """SELECT f.*, IFNULL(u.c, 0) AS unread FROM feeds f
           LEFT JOIN (SELECT feedId, COUNT(*) AS c FROM articles WHERE isRead = 0 AND muted = 0 AND duplicateOf = 0 GROUP BY feedId) u
           ON u.feedId = f.id ORDER BY f.title COLLATE NOCASE"""
    )
    fun observeWithUnread(): Flow<List<FeedWithUnread>>

    @Query("SELECT * FROM feeds ORDER BY title COLLATE NOCASE")
    suspend fun all(): List<Feed>

    @Query("SELECT * FROM feeds WHERE nextFetchAt <= :until ORDER BY nextFetchAt LIMIT :limit")
    suspend fun due(until: Long, limit: Int): List<Feed>

    @Query("SELECT * FROM feeds WHERE id IN (:ids)")
    suspend fun byIds(ids: List<Long>): List<Feed>

    @Query("SELECT * FROM feeds WHERE id = :id")
    suspend fun get(id: Long): Feed?

    @Query("SELECT * FROM feeds WHERE id = :id")
    fun observe(id: Long): Flow<Feed?>

    @Query("SELECT * FROM feeds WHERE url = :url")
    suspend fun byUrl(url: String): Feed?

    @Query("SELECT COUNT(*) FROM feeds")
    fun observeCount(): Flow<Int>

    @Query("SELECT postIntervalMin, intervalOverrideMin, priority, ttlMin, errorCount, unchangedStreak FROM feeds")
    suspend fun scheduleInputs(): List<ScheduleInput>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(feed: Feed): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(feeds: List<Feed>): List<Long>

    @Update
    suspend fun update(feed: Feed)

    @Delete
    suspend fun delete(feed: Feed)

    @Query("UPDATE feeds SET nextFetchAt = 0")
    suspend fun makeAllDue()

    @Query("UPDATE feeds SET folderId = NULL WHERE folderId = :folderId")
    suspend fun clearFolder(folderId: Long)

    @Query("SELECT * FROM folders ORDER BY sortOrder, name COLLATE NOCASE")
    fun observeFolders(): Flow<List<Folder>>

    @Query("SELECT * FROM folders ORDER BY sortOrder, name COLLATE NOCASE")
    suspend fun folders(): List<Folder>

    @Query("SELECT * FROM folders WHERE name = :name")
    suspend fun folderByName(name: String): Folder?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertFolder(folder: Folder): Long

    @Query("UPDATE folders SET name = :name WHERE id = :id")
    suspend fun renameFolder(id: Long, name: String)

    @Query("DELETE FROM folders WHERE id = :id")
    suspend fun deleteFolder(id: Long)
}

data class ScheduleInput(
    val postIntervalMin: Int,
    val intervalOverrideMin: Int,
    val priority: Boolean,
    val ttlMin: Int,
    val errorCount: Int,
    val unchangedStreak: Int,
)

@Dao
interface ArticleDao {
    @RawQuery(observedEntities = [Article::class, Feed::class])
    fun paging(query: SupportSQLiteQuery): PagingSource<Int, ArticleRow>

    @RawQuery
    suspend fun ids(query: SupportSQLiteQuery): List<Long>

    @RawQuery
    suspend fun count(query: SupportSQLiteQuery): Int

    @RawQuery
    suspend fun export(query: SupportSQLiteQuery): List<ExportRow>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(articles: List<Article>): List<Long>

    @Update
    suspend fun update(article: Article)

    @Query("UPDATE articles SET watchHit = :v WHERE title LIKE :p OR summary LIKE :p OR cves LIKE :p")
    suspend fun setWatchLike(p: String, v: Boolean)

    @Query("UPDATE articles SET muted = :v, isRead = CASE WHEN :v THEN 1 ELSE isRead END WHERE isStarred = 0 AND (title LIKE :p OR summary LIKE :p)")
    suspend fun setMutedLike(p: String, v: Boolean)

    @Query("SELECT * FROM articles WHERE id = :id")
    suspend fun get(id: Long): Article?

    @Query("SELECT * FROM articles WHERE id = :id")
    fun observe(id: Long): Flow<Article?>

    @Query("UPDATE articles SET isRead = :read WHERE id IN (:ids)")
    suspend fun setRead(ids: List<Long>, read: Boolean)

    @Query("UPDATE articles SET isStarred = :starred WHERE id = :id")
    suspend fun setStarred(id: Long, starred: Boolean)

    @Query("UPDATE articles SET fullContent = :html WHERE id = :id")
    suspend fun setFullContent(id: Long, html: String)

    @Query("UPDATE articles SET isRead = 1 WHERE isRead = 0 AND publishedAt < :before")
    suspend fun markOlderRead(before: Long): Int

    @Query("SELECT id FROM articles WHERE clusterKey = :key AND feedId != :feedId AND publishedAt > :since AND duplicateOf = 0 LIMIT 1")
    suspend fun findCluster(key: Long, feedId: Long, since: Long): Long?

    @Query("UPDATE articles SET duplicateOf = :original WHERE id = :id")
    suspend fun markDuplicate(id: Long, original: Long)

    @Query("UPDATE articles SET dupCount = dupCount + 1 WHERE id = :id")
    suspend fun incDup(id: Long)

    @Query("SELECT f.title FROM articles a JOIN feeds f ON f.id = a.feedId WHERE a.duplicateOf = :id")
    suspend fun duplicateSources(id: Long): List<String>

    @Query("SELECT id, cves FROM articles WHERE cves IS NOT NULL AND isKev = 0")
    suspend fun cveArticlesNotKev(): List<IdCves>

    @Query("UPDATE articles SET isKev = 1 WHERE id IN (:ids)")
    suspend fun setKev(ids: List<Long>)

    @Query("SELECT id, feedId, guid FROM articles WHERE isStarred = 0 AND isRead = 1 AND publishedAt < :cutoff LIMIT 2000")
    suspend fun expired(cutoff: Long): List<IdGuid>

    @Query("DELETE FROM articles WHERE id IN (:ids)")
    suspend fun delete(ids: List<Long>)

    @Query("SELECT COUNT(*) FROM articles WHERE isRead = 0 AND muted = 0 AND duplicateOf = 0")
    fun observeUnread(): Flow<Int>

    @Query("SELECT COUNT(*) FROM articles WHERE isRead = 0 AND muted = 0 AND duplicateOf = 0")
    suspend fun unreadCount(): Int

    @Query("SELECT title FROM articles WHERE isRead = 0 AND muted = 0 AND duplicateOf = 0 ORDER BY publishedAt DESC LIMIT :n")
    suspend fun latestUnreadTitles(n: Int): List<String>

    @Query("SELECT * FROM articles WHERE isStarred = 1")
    suspend fun starred(): List<Article>

    @Query("SELECT guid FROM articles WHERE feedId = :feedId")
    suspend fun guids(feedId: Long): List<String>

    @Query("SELECT publishedAt FROM articles WHERE feedId = :feedId ORDER BY publishedAt DESC LIMIT 20")
    suspend fun recentDates(feedId: Long): List<Long>
}

@Dao
interface MiscDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTombstones(t: List<Tombstone>)

    @Query("SELECT guidHash FROM tombstones WHERE feedId = :feedId")
    suspend fun tombstones(feedId: Long): List<Long>

    @Query("DELETE FROM tombstones WHERE deletedAt < :before")
    suspend fun pruneTombstones(before: Long)

    @Query("SELECT * FROM keywords ORDER BY term COLLATE NOCASE")
    fun observeKeywords(): Flow<List<Keyword>>

    @Query("SELECT * FROM keywords")
    suspend fun keywords(): List<Keyword>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertKeyword(k: Keyword): Long

    @Delete
    suspend fun deleteKeyword(k: Keyword)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertKev(entries: List<KevEntry>)

    @Query("SELECT cveId FROM kev")
    suspend fun kevIds(): List<String>

    @Query("SELECT * FROM kev WHERE cveId IN (:ids)")
    suspend fun kevFor(ids: List<String>): List<KevEntry>
}
