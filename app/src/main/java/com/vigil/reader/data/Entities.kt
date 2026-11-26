package com.vigil.reader.data

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "folders", indices = [Index(value = ["name"], unique = true)])
data class Folder(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val sortOrder: Int = 0,
)

@Entity(
    tableName = "feeds",
    indices = [Index(value = ["url"], unique = true), Index("folderId"), Index("nextFetchAt")],
)
data class Feed(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val folderId: Long? = null,
    val title: String,
    val url: String,
    val siteUrl: String? = null,
    val etag: String? = null,
    val lastModified: String? = null,
    val contentHash: Long = 0,
    val lastFetchAt: Long = 0,
    val nextFetchAt: Long = 0,
    /** Learned median minutes between posts (0 = unknown). */
    val postIntervalMin: Int = 0,
    /** Consecutive checks that returned nothing new. */
    val unchangedStreak: Int = 0,
    val errorCount: Int = 0,
    val lastError: String? = null,
    /** Publisher-advertised minimum refresh (ttl / sy:updatePeriod), minutes. */
    val ttlMin: Int = 0,
    /** 0 = automatic. */
    val intervalOverrideMin: Int = 0,
    /** Always checked at the base interval, never slowed down. */
    val priority: Boolean = false,
    val notify: Boolean = true,
    val fullText: Boolean = false,
    val openInBrowser: Boolean = false,
)

@Entity(
    tableName = "articles",
    foreignKeys = [ForeignKey(entity = Feed::class, parentColumns = ["id"], childColumns = ["feedId"], onDelete = ForeignKey.CASCADE)],
    indices = [
        Index(value = ["feedId", "guid"], unique = true),
        Index("publishedAt"),
        Index(value = ["feedId", "publishedAt"]),
        Index(value = ["isRead", "publishedAt"]),
        Index(value = ["feedId", "isRead"]),
        Index("isStarred"),
        Index("clusterKey"),
    ],
)
data class Article(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val feedId: Long,
    val guid: String,
    val url: String?,
    val title: String,
    val author: String?,
    /** Plain-text snippet. */
    val summary: String,
    /** Sanitized-later HTML from the feed. */
    val content: String?,
    val fullContent: String? = null,
    val imageUrl: String?,
    val publishedAt: Long,
    val fetchedAt: Long,
    val isRead: Boolean = false,
    val isStarred: Boolean = false,
    /** Comma separated CVE ids. */
    val cves: String? = null,
    val isKev: Boolean = false,
    val watchHit: Boolean = false,
    val muted: Boolean = false,
    val clusterKey: Long = 0,
    /** Id of the first article of the same story, 0 if this is the first. */
    val duplicateOf: Long = 0,
    val dupCount: Int = 0,
)

@Fts4(contentEntity = Article::class)
@Entity(tableName = "articles_fts")
data class ArticleFts(val title: String, val summary: String)

@Entity(tableName = "tombstones", primaryKeys = ["feedId", "guidHash"])
data class Tombstone(val feedId: Long, val guidHash: Long, val deletedAt: Long)

@Entity(tableName = "keywords", indices = [Index(value = ["kind", "term"], unique = true)])
data class Keyword(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val term: String,
    /** 0 = watch, 1 = mute. */
    val kind: Int,
)

@Entity(tableName = "kev")
data class KevEntry(
    @PrimaryKey val cveId: String,
    val vendor: String,
    val product: String,
    val name: String,
    val dateAdded: String,
)

data class ArticleRow(
    val id: Long,
    val feedId: Long,
    val title: String,
    val summary: String,
    val imageUrl: String?,
    val url: String?,
    val publishedAt: Long,
    val isRead: Boolean,
    val isStarred: Boolean,
    val cves: String?,
    val isKev: Boolean,
    val watchHit: Boolean,
    val dupCount: Int,
    val feedTitle: String,
    val openInBrowser: Boolean,
)

data class FeedWithUnread(
    @Embedded val feed: Feed,
    @ColumnInfo(name = "unread") val unread: Int,
)

data class ExportRow(
    @Embedded val article: Article,
    @ColumnInfo(name = "feedTitle") val feedTitle: String,
)

data class IdGuid(val id: Long, val feedId: Long, val guid: String)
data class IdCves(val id: Long, val cves: String)
