package com.vigil.reader.parse

/** Security-specific extraction: CVE ids and indicators of compromise. */
object Intel {
    private val cve = Regex("\\bCVE-(\\d{4})-(\\d{4,7})\\b", RegexOption.IGNORE_CASE)

    fun cves(vararg texts: String?): List<String> {
        val set = LinkedHashSet<String>()
        for (t in texts) {
            if (t.isNullOrEmpty()) continue
            for (m in cve.findAll(t)) {
                set += "CVE-${m.groupValues[1]}-${m.groupValues[2]}"
                if (set.size >= 30) return set.toList()
            }
        }
        return set.toList()
    }

    enum class IocType(val label: String) { URL("URLs"), DOMAIN("Domains"), IPV4("IPv4"), IPV6("IPv6"), SHA256("SHA-256"), SHA1("SHA-1"), MD5("MD5"), EMAIL("Emails") }

    data class Ioc(val type: IocType, val value: String)

    private val ipv4 = Regex("\\b((?:25[0-5]|2[0-4]\\d|1?\\d?\\d)(?:\\.(?:25[0-5]|2[0-4]\\d|1?\\d?\\d)){3})\\b")
    private val ipv6 = Regex("\\b(?:[0-9a-fA-F]{1,4}:){7}[0-9a-fA-F]{1,4}\\b")
    private val sha256 = Regex("\\b[a-fA-F0-9]{64}\\b")
    private val sha1 = Regex("\\b[a-fA-F0-9]{40}\\b")
    private val md5 = Regex("\\b[a-fA-F0-9]{32}\\b")
    private val url = Regex("\\b(?:https?|hxxps?|fxp|ftp)://[^\\s\"'<>()]+", RegexOption.IGNORE_CASE)
    private val email = Regex("\\b[\\w.+-]+@[\\w-]+(?:\\.[\\w-]+)+\\b")
    private val domain = Regex("\\b(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+(?:[a-z]{2,24})\\b", RegexOption.IGNORE_CASE)

    private val commonTlds = setOf(
        "com", "net", "org", "io", "ru", "cn", "info", "biz", "xyz", "top", "co", "uk", "de", "fr", "gov", "edu", "us", "in",
        "me", "cc", "tk", "su", "onion", "site", "online", "app", "dev", "pw", "club", "live", "shop", "link", "click", "ir", "kp",
    )
    private val fileExt = setOf("exe", "dll", "js", "php", "html", "htm", "aspx", "jsp", "png", "jpg", "gif", "zip", "rar", "pdf", "doc", "docx", "xls", "lnk", "ps1", "bat", "sh", "py", "txt", "json", "xml")

    /** Converts defanged notation (hxxp, [.], (.), [dot], [@]) back to real values for matching. */
    fun refang(s: String): String = s
        .replace(Regex("(?i)hxxp"), "http").replace(Regex("(?i)fxp"), "ftp")
        .replace(Regex("\\[\\.]|\\(\\.\\)|\\{\\.}|\\[dot]|\\(dot\\)", RegexOption.IGNORE_CASE), ".")
        .replace(Regex("\\[@]|\\[at]|\\(at\\)", RegexOption.IGNORE_CASE), "@")
        .replace("[:]", ":").replace("[://]", "://")

    fun defang(s: String): String = s
        .replace(Regex("(?i)^http"), "hxxp").replace(Regex("(?i)^ftp"), "fxp")
        .replace(".", "[.]").replace("@", "[@]")

    fun iocs(plainText: String, ignoreHosts: Set<String> = emptySet()): List<Ioc> {
        val text = refang(plainText)
        val out = LinkedHashMap<String, Ioc>()
        fun add(t: IocType, v: String) { if (out.size < 500) out.putIfAbsent(v.lowercase(), Ioc(t, v)) }
        val hashes = HashSet<String>()
        sha256.findAll(text).forEach { add(IocType.SHA256, it.value); hashes += it.value.lowercase() }
        sha1.findAll(text).forEach { if (hashes.none { h -> h.contains(it.value.lowercase()) }) { add(IocType.SHA1, it.value); hashes += it.value.lowercase() } }
        md5.findAll(text).forEach { if (hashes.none { h -> h.contains(it.value.lowercase()) }) add(IocType.MD5, it.value) }
        val urlHosts = HashSet<String>()
        url.findAll(text).forEach {
            val v = it.value.trimEnd('.', ',', ';', ':')
            val host = v.substringAfter("://").substringBefore('/').substringBefore(':').lowercase()
            urlHosts += host
            if (ignoreHosts.none { h -> host == h || host.endsWith(".$h") }) add(IocType.URL, v)
        }
        ipv4.findAll(text).forEach { m ->
            val v = m.value
            val ver = Regex("(?i)(version|v|build)\\s*$").containsMatchIn(text.substring(maxOf(0, m.range.first - 10), m.range.first))
            if (!ver && v != "0.0.0.0" && !v.startsWith("127.")) add(IocType.IPV4, v)
        }
        ipv6.findAll(text).forEach { add(IocType.IPV6, it.value) }
        email.findAll(text).forEach { add(IocType.EMAIL, it.value) }
        domain.findAll(text).forEach { m ->
            val v = m.value.lowercase().trimEnd('.')
            val tld = v.substringAfterLast('.')
            if (tld in fileExt || tld !in commonTlds) return@forEach
            if (ignoreHosts.any { h -> v == h || v.endsWith(".$h") }) return@forEach
            if (v in urlHosts) return@forEach
            if (text.getOrNull(m.range.first - 1) == '@') return@forEach
            add(IocType.DOMAIN, v)
        }
        return out.values.toList()
    }
}
