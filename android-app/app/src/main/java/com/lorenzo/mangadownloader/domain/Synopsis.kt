package com.lorenzo.mangadownloader.domain

import org.jsoup.parser.Parser

private val lineBreakTag = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE)
private val anyTag = Regex("<[^>]+>")
private val manyBlankLines = Regex("\n\\s*\n\\s*\n")

/**
 * Trama senza residui HTML (`<br>`, tag) né entità, leggibile in un semplice testo: AniList e
 * alcune fonti (Mangapill) la mandano così. `null`/vuoto resta `null`.
 */
fun plainSynopsis(raw: String?): String? {
    val text = raw?.trim()?.takeIf(String::isNotBlank) ?: return null
    val withoutTags = text.replace(lineBreakTag, "\n").replace(anyTag, "")
    // Una sola passata di decodifica: `&amp;lt;` resta il testo letterale `&lt;`.
    return Parser.unescapeEntities(withoutTags, false)
        .replace(manyBlankLines, "\n\n")
        .trim()
        .takeIf(String::isNotBlank)
}
