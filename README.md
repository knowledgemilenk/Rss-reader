# Vigil: a cybersecurity RSS reader for Android

**Download:** [`release/vigil.apk`](release/vigil.apk). Android 8.0+, about 2.3 MB, signed.

Install: open the APK on your phone and allow "Install unknown apps" for your browser or file manager when Android asks.

## Features
- **OPML** import/export with folders. Handles very large lists: one bulk transaction per import.
- **Date-wise timeline** grouped by day, a date-range filter, and **export of any date range** to Markdown, HTML, CSV or JSON.
- **Efficient polling**:
  - Each source is checked at its own learned frequency, so quiet sources are checked less often.
  - Conditional GET (ETag / Last-Modified) plus content hashing, so unchanged feeds are skipped cheaply.
  - Capped concurrency, exponential backoff for failing sources, and `Retry-After` support.
  - Wi-Fi-only, charging-only and battery-not-low constraints.
  - Base interval from 15 min to 24 h, or manual. Per-source override and priority.
- **Notifications**: grouped per source, with Mark read / Star actions and quiet hours. A separate high-priority channel for **watchlist** keywords and **CISA KEV** hits.
- **Security tools**:
  - CVE detection with links to NVD.
  - CISA Known Exploited Vulnerabilities badges.
  - IOC extraction (IPs, domains, URLs, hashes, emails) with defang/refang copy.
  - Mute words.
  - Duplicate-story collapsing across sources.
- **Reading**:
  - Clean reader with full-article extraction, adjustable text size and serif font.
  - Scripts are disabled in the reader for safety.
  - Offline storage, star/save, full-text search, swipe actions, mark-read-on-scroll.
- 38 verified security sources in an optional **starter pack** (advisories, vulnerabilities, news, research).
- Material You, light/dark/black themes, a home-screen widget, app shortcuts, and backup/restore.
- No accounts, analytics or ads. Source icons are generated locally, so there are no third-party favicon requests.

## Build
```
./gradlew assembleRelease      # app/build/outputs/apk/release/app-release.apk
./gradlew testDebugUnitTest    # parser, dates, OPML, CVE/IOC, scheduling tests
E2E=1 ./gradlew testDebugUnitTest --tests '*SyncEndToEndTest*'   # live sync against the starter pack
```
The release signing key is in `keystore/`, so new builds install as updates over old ones.
