package com.vigil.reader.data

data class StarterFeed(val title: String, val url: String, val folder: String, val priority: Boolean = false)

/** Curated, verified security sources. */
object StarterFeeds {
    val all = listOf(
        StarterFeed("CISA Advisories", "https://www.cisa.gov/cybersecurity-advisories/all.xml", "Advisories", true),
        StarterFeed("NCSC UK", "https://www.ncsc.gov.uk/api/1/services/v1/all-rss-feed.xml", "Advisories"),
        StarterFeed("CERT-FR", "https://cert.cyber.gouv.fr/feed/", "Advisories"),
        StarterFeed("CERT/CC Vulnerability Notes", "https://www.kb.cert.org/vuls/atomfeed/", "Advisories", true),
        StarterFeed("SANS Internet Storm Center", "https://isc.sans.edu/rssfeed_full.xml", "Advisories"),

        StarterFeed("Zero Day Initiative", "https://www.zerodayinitiative.com/rss/published/", "Vulnerabilities"),
        StarterFeed("Exploit-DB", "https://www.exploit-db.com/rss.xml", "Vulnerabilities"),
        StarterFeed("Full Disclosure", "https://seclists.org/rss/fulldisclosure.rss", "Vulnerabilities"),
        StarterFeed("CVEfeed Latest", "https://cvefeed.io/rssfeed/latest.xml", "Vulnerabilities"),

        StarterFeed("BleepingComputer", "https://www.bleepingcomputer.com/feed/", "News"),
        StarterFeed("The Hacker News", "https://feeds.feedburner.com/TheHackersNews", "News"),
        StarterFeed("Krebs on Security", "https://krebsonsecurity.com/feed/", "News"),
        StarterFeed("The Record", "https://therecord.media/feed", "News"),
        StarterFeed("SecurityWeek", "https://www.securityweek.com/feed/", "News"),
        StarterFeed("Dark Reading", "https://www.darkreading.com/rss.xml", "News"),
        StarterFeed("Help Net Security", "https://www.helpnetsecurity.com/feed/", "News"),
        StarterFeed("Ars Technica Security", "https://arstechnica.com/security/feed/", "News"),
        StarterFeed("The Register Security", "https://www.theregister.com/security/headlines.atom", "News"),
        StarterFeed("Schneier on Security", "https://www.schneier.com/feed/atom/", "News"),
        StarterFeed("Troy Hunt", "https://www.troyhunt.com/rss/", "News"),

        StarterFeed("Google Project Zero", "https://projectzero.google/feed.xml", "Research"),
        StarterFeed("Google Security Blog", "https://feeds.feedburner.com/GoogleOnlineSecurityBlog", "Research"),
        StarterFeed("Microsoft Security Blog", "https://www.microsoft.com/en-us/security/blog/feed/", "Research"),
        StarterFeed("Unit 42", "https://unit42.paloaltonetworks.com/feed/", "Research"),
        StarterFeed("Cisco Talos", "https://blog.talosintelligence.com/rss/", "Research"),
        StarterFeed("Securelist (Kaspersky)", "https://securelist.com/feed/", "Research"),
        StarterFeed("ESET WeLiveSecurity", "https://www.welivesecurity.com/en/rss/feed/", "Research"),
        StarterFeed("SentinelLabs", "https://www.sentinelone.com/labs/feed/", "Research"),
        StarterFeed("Check Point Research", "https://research.checkpoint.com/feed/", "Research"),
        StarterFeed("PortSwigger Research", "https://portswigger.net/research/rss", "Research"),
        StarterFeed("Recorded Future", "https://www.recordedfuture.com/feed", "Research"),
        StarterFeed("Huntress", "https://www.huntress.com/blog/rss.xml", "Research"),
        StarterFeed("Rapid7", "https://www.rapid7.com/rss.xml", "Research"),
        StarterFeed("Tenable", "https://www.tenable.com/blog/feed", "Research"),
        StarterFeed("Qualys", "https://blog.qualys.com/feed", "Research"),
        StarterFeed("CrowdStrike", "https://www.crowdstrike.com/en-us/blog/feed", "Research"),
        StarterFeed("Malwarebytes Labs", "https://www.malwarebytes.com/blog/feed/index.xml", "Research"),
        StarterFeed("Cloudflare Security", "https://blog.cloudflare.com/tag/security/rss/", "Research"),
    )
}
