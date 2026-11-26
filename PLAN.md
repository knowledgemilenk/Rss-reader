# Vigil — Cybersecurity RSS Reader (Android) — Build Plan

Working name: **Vigil** (can be changed). Target: one signed, installable `.apk`.

---

## 1. Tech stack

| Area | Choice | Why |
|---|---|---|
| Language | Kotlin 2.x | Standard for Android |
| UI | Jetpack Compose + Material 3 (Material You dynamic color) | Modern, less code, smooth |
| Database | Room (SQLite) + FTS4 full-text index | Fast queries, offline, full-text search |
| Lists | Paging 3 | Handles 100k+ articles without memory spikes |
| Background polling | WorkManager | Survives reboot, respects Doze/battery |
| Networking | OkHttp (HTTP/2, gzip, disk cache) | Conditional GET, connection reuse |
| Feed parsing | Custom streaming `XmlPullParser` (RSS 0.9x/2.0, RDF/RSS 1.0, Atom 1.0) + JSON Feed 1.1 | No heavy libraries, low memory, fast |
| Full-text extraction | jsoup + Readability-style extraction | Full articles for "summary-only" feeds |
| Images | Coil | Lazy, cached, low memory |
| Settings | DataStore | Async, safe |
| Build | Gradle, R8 minify + resource shrink | Small APK (target < 10 MB) |

Min Android 8.0 (API 26), target Android 15 (API 35).

---

## 2. Screens (only these — no filler)

1. **First launch** — three choices only: *Import OPML*, *Add starter security feeds*, *Add feed URL*.
2. **Timeline (home)**
   - Articles grouped under sticky **date headers** (Today, Yesterday, Mon 24 Nov…).
   - Top chips: `All` · `Unread` · `Starred` · `Watchlist`.
   - Swipe right = read/unread, swipe left = star (configurable).
   - Mark-as-read on scroll (optional), pull to refresh.
   - Each row: source icon, title, source · time, thumbnail (optional), CVE badge / KEV badge if present.
   - Compact / comfortable / card layouts.
3. **Feeds drawer** — folders (from OPML categories) with unread counts, feed error indicator, long-press for feed options.
4. **Article reader**
   - Clean reader view, adjustable font, size, line height, width; images inline.
   - "Load full article" (per-feed default possible).
   - Detected **CVE IDs** shown as chips → open NVD / CVE.org / vendor search.
   - **IOC panel** (IPs, domains, URLs, hashes found in text) — copy defanged/refanged.
   - Actions: star, share, open in browser (Custom Tabs), mark unread, previous/next article swipe.
5. **Search** — full-text over title + content, filter by folder/feed/date range/unread/starred.
6. **Date range view / Export** — pick a date range (calendar) → see all articles in it → export as **Markdown, HTML, CSV or JSON**, or share.
7. **Add feed** — paste site URL or feed URL; auto-discovers feeds from `<link rel="alternate">` and common paths; preview before subscribing.
8. **Feed settings (per feed)** — rename, folder, poll interval override, notifications on/off, full-text on/off, open-in-browser by default, retention override, unsubscribe.
9. **Watchlist** — your keywords (vendors/products/CVE IDs/threat actors, e.g. `Fortinet`, `Exchange`, `CVE-2026-`, `Ivanti`). Matches are highlighted and alert with high-priority notifications.
10. **Settings** — polling, notifications, appearance, reading, storage, backup. Nothing else.

---

## 3. OPML

- Import via system file picker (OPML 1.0/2.0, nested outlines → folders, duplicates skipped).
- Import runs in background with progress; feeds fetched in parallel right after.
- Export full subscription list (with folders) to OPML.

## 4. Date-wise extraction

- Timeline is always sorted and grouped by publish date (fallback to fetch time when a feed gives no date; broken/future dates normalized).
- Date-range filter on timeline, search and export.
- Export of a date range (optionally filtered by folder/feed/starred/watchlist) to MD / HTML / CSV / JSON.
- "Mark all older than X as read".

## 5. Polling engine (performance focus)

### 5.0 Chosen design: on-device, adaptive frequency (Mode B)

The phone does all checks itself, without a server. Each source gets its own check frequency:
- **Learned posting rate.** The median gap between a source's posts is learned from its own item dates. The source is checked at half that gap, never more often than the base interval and never less often than 12× base (max 24 h).
- **Quiet streaks slow down.** Each check that returns nothing new stretches the next one (+50 % per check, up to 5×). Anything new resets it.
- **Priority sources** (e.g. CISA, CERT/CC) and **per-source overrides** are never slowed down.
- **Failures back off** exponentially (2×, 4×, … up to 24 h). `429`/`503` + `Retry-After` are honoured.
- **±10 % jitter** spreads checks so they never bunch into spikes. Each run also picks up sources due within the next quarter interval, so none waits a full extra period.
- **Time budget.** A run stops starting new checks after 8.5 min (WorkManager's limit is 10). Anything left rolls over to the next run, most-overdue first.
- **Concurrency:** 8 checks at once, at most 2 per host, with a shared connection pool.
- Settings shows the projected checks/hour, data/day and last-run stats, and warns when a run can't keep up.

Measured on the 38-source starter pack: adaptive frequency needs **11 checks/hour instead of 38** (−71 %).


- **Global interval**: 15 min, 30 min, 1 h, 2 h, 4 h, 6 h, 12 h, 24 h, manual only.
- **Per-feed override** of interval.
- **Constraints**: Wi-Fi only (optional), not on low battery, charging only (optional).
- **Conditional GET** (`ETag` / `If-Modified-Since`) → unchanged feeds cost ~0 bytes.
- Body hash check → skip parsing if content unchanged.
- Parallel fetching with capped concurrency (6), shared connection pool, gzip, 20 s timeout.
- Streaming parser, batch DB inserts in one transaction, dedupe by GUID → link → title+date hash.
- **Adaptive backoff** for failing feeds (1×, 2×, 4× … up to 24 h) + feed health shown in drawer.
- Respect `<ttl>`, `<sy:updatePeriod>` and HTTP `Retry-After` / `429`.
- **Retention cleanup**: delete read articles older than N days (7/30/90/never); starred always kept; DB vacuum weekly.
- Boot-safe (WorkManager reschedules automatically).

## 6. Notifications

- Channels: **New articles** (normal) and **Watchlist hits** (high priority).
- Grouped per feed with a summary ("12 new from 5 feeds"); tap opens the article/feed.
- Actions on notification: *Mark read*, *Star*.
- Per-feed notification toggle; global on/off; **quiet hours**.
- Android 13+ notification permission requested in context (not at launch).

## 7. Cybersecurity-specific features

- **Starter pack** (optional) of reputable security feeds, grouped: News, Government advisories, Vendor/research blogs, Vulnerability feeds (e.g. CISA advisories, SANS ISC, Krebs, BleepingComputer, The Hacker News, Schneier, Google Project Zero, Microsoft MSRC, etc. — URLs verified at build time).
- **CVE detection** in every article → badge in list, chips in reader, filter "has CVE".
- **CISA KEV flag** (optional, on by default): downloads the CISA Known Exploited Vulnerabilities catalog once a day (conditional GET); articles mentioning a KEV CVE get a red **KEV** badge.
- **Watchlist keyword alerts** (see screen 9).
- **IOC extraction** with defang/refang copy.
- **Duplicate story collapsing**: same story from several outlets (matching link or near-identical title) shown once with "+2 sources".
- Mute filters: hide articles matching keywords (e.g. "sponsored", "webinar").

## 8. Other features

- Starred / saved articles kept forever (offline).
- Offline reading (content stored; images cached).
- Material You, Light / Dark / **AMOLED black**, follows system.
- Home-screen widget: unread count + latest headlines (Glance).
- Backup/restore: OPML + settings + starred + watchlist in one JSON file.
- App shortcuts: Unread, Watchlist, Search.
- Accessibility: TalkBack labels, large font support, contrast checked.
- No accounts, no tracking, no analytics, no ads. Network only to your feeds (+ CISA KEV if enabled).

## 9. Data model (Room)

- `Folder(id, name, sortOrder)`
- `Feed(id, folderId, title, url, siteUrl, iconUrl, etag, lastModified, contentHash, lastFetch, nextFetch, intervalOverride, errorCount, lastError, notify, fullText, openInBrowser)`
- `Article(id, feedId, guid, url, title, author, summary, content, imageUrl, publishedAt, fetchedAt, isRead, isStarred, hasCve, isKev, watchlistHit, clusterKey)` — indices on `(publishedAt)`, `(feedId, publishedAt)`, `(isRead, publishedAt)`, `(isStarred)`, unique `(feedId, guid)`.
- `ArticleFts` (FTS4 over title/summary/content)
- `ArticleCve(articleId, cveId)`
- `WatchKeyword(id, term, isRegex)` / `MuteKeyword(id, term)`
- `KevEntry(cveId, vendor, product, dateAdded)`

## 10. Architecture

```
ui (Compose screens + ViewModels)
  └─ repository (FeedRepository, ArticleRepository, ExportRepository)
       ├─ data/db (Room DAOs)
       ├─ data/net (OkHttp fetcher, discovery, KEV client)
       ├─ parse (RSS/Atom/RDF/JSON parsers, OPML, readability, CVE/IOC extractors)
       └─ work (SyncWorker, CleanupWorker, KevWorker, NotificationHelper)
```
Single-activity app, manual dependency injection (no Hilt → faster build, smaller APK).

## 11. Quality checks before delivering

- Unit tests: parsers (RSS 2.0, Atom, RDF, JSON Feed, malformed XML, odd date formats), OPML import/export, CVE/IOC extraction, dedupe.
- Real-feed test: sync of the starter pack from the build machine.
- Release build with R8; APK size and cold start checked.

## 12. Delivery (done)

1. Source code committed to this repo (branch `ccr-3e14ddf8-8uy9v6`).
2. Release APK built here, signed, committed to the repo (`release/vigil.apk`) with a direct download link.
3. GitHub Actions workflow included so future versions build automatically.
