package com.vigil.reader.parse

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.temporal.ChronoField
import java.util.Locale

/** Lenient date parser covering RFC 822/1123, ISO 8601 and common feed variants. */
object Dates {
    private val zoneFixes = mapOf(
        "UT" to "+0000", "UTC" to "+0000", "GMT" to "+0000", "Z" to "+0000",
        "EST" to "-0500", "EDT" to "-0400", "CST" to "-0600", "CDT" to "-0500",
        "MST" to "-0700", "MDT" to "-0600", "PST" to "-0800", "PDT" to "-0700",
        "CET" to "+0100", "CEST" to "+0200", "BST" to "+0100", "IST" to "+0530",
        "JST" to "+0900", "AEST" to "+1000", "AEDT" to "+1100",
    )

    private val rfc: DateTimeFormatter = DateTimeFormatterBuilder()
        .parseCaseInsensitive().parseLenient()
        .optionalStart().appendPattern("EEE, ").optionalEnd()
        .appendPattern("d MMM ")
        .appendValueReduced(ChronoField.YEAR, 2, 4, 1970)
        .appendPattern(" H:mm")
        .optionalStart().appendPattern(":ss").optionalEnd()
        .appendPattern(" Z")
        .toFormatter(Locale.ENGLISH)

    private val isoNoZone = DateTimeFormatterBuilder()
        .parseCaseInsensitive()
        .append(DateTimeFormatter.ISO_LOCAL_DATE)
        .optionalStart().appendLiteral('T').optionalEnd()
        .optionalStart().appendLiteral(' ').optionalEnd()
        .append(DateTimeFormatter.ISO_LOCAL_TIME)
        .toFormatter(Locale.ENGLISH)

    private val extra = listOf(
        "MMM d, yyyy HH:mm:ssZ", "MMM d, yyyy HH:mm:ss Z", "MMM d, yyyy HH:mm Z", "yyyy-MM-dd'T'HH:mm:ssZ", "yyyy-MM-dd'T'HH:mm:ss.SSSZ",
        "yyyy-MM-dd HH:mm:ss Z", "EEE MMM d HH:mm:ss Z yyyy", "d MMMM yyyy HH:mm:ss Z",
    ).map { DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(it).toFormatter(Locale.ENGLISH) }
    private val extraLocal = listOf("MMM d, yyyy", "MMMM d, yyyy", "d MMM yyyy", "d MMMM yyyy", "yyyy/MM/dd", "dd/MM/yyyy")
        .map { DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(it).toFormatter(Locale.ENGLISH) }

    fun parse(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val s = raw.trim().replace(Regex("\\s+"), " ")
        // ISO 8601 with offset
        runCatching { return OffsetDateTime.parse(s).toInstant().toEpochMilli() }
        runCatching { return ZonedDateTime.parse(s).toInstant().toEpochMilli() }
        runCatching { return OffsetDateTime.parse(s.replace(' ', 'T')).toInstant().toEpochMilli() }
        runCatching { return LocalDateTime.parse(s, isoNoZone).toInstant(ZoneOffset.UTC).toEpochMilli() }
        // RFC 822 family
        var r = s.replace(Regex("^[A-Za-z]+,?\\s*"), { m -> if (m.value.trim().length <= 10) "" else m.value })
        val parts = r.split(' ').toMutableList()
        if (parts.isNotEmpty()) {
            val last = parts.last()
            zoneFixes[last.uppercase()]?.let { parts[parts.size - 1] = it }
            if (Regex("^[+-]\\d{2}:\\d{2}$").matches(last)) parts[parts.size - 1] = last.replace(":", "")
            if (parts.size == 4) parts.add("+0000")
        }
        r = parts.joinToString(" ")
        runCatching { return ZonedDateTime.parse(r, rfc).toInstant().toEpochMilli() }
        for (f in extra) runCatching { return ZonedDateTime.parse(s, f).toInstant().toEpochMilli() }
        for (f in extra) runCatching { return ZonedDateTime.parse(s.replace(Regex("\\.\\d+"), ""), f).toInstant().toEpochMilli() }
        runCatching { return LocalDate.parse(s.take(10)).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli() }
        for (f in extraLocal) runCatching { return LocalDate.parse(s, f).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli() }
        return null
    }
}
