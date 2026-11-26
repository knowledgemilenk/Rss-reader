package com.vigil.reader.parse

data class ParsedItem(
    val guid: String,
    val url: String?,
    val title: String,
    val author: String?,
    val summaryHtml: String?,
    val contentHtml: String?,
    val imageUrl: String?,
    val published: Long?,
)

data class ParsedFeed(
    val title: String?,
    val siteUrl: String?,
    val ttlMin: Int,
    val items: List<ParsedItem>,
)

class FeedFormatException(msg: String) : Exception(msg)
