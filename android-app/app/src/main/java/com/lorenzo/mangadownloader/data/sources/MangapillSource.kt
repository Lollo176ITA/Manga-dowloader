package com.lorenzo.mangadownloader.data.sources

import android.content.Context
import com.lorenzo.mangadownloader.R
import com.lorenzo.mangadownloader.data.library.DownloadStorage
import com.lorenzo.mangadownloader.data.library.LibraryRepository
import com.lorenzo.mangadownloader.data.model.ChapterEntry
import com.lorenzo.mangadownloader.data.model.MangaDetails
import com.lorenzo.mangadownloader.data.model.MangaSearchResult
import com.lorenzo.mangadownloader.data.model.UserFacingStateException
import com.lorenzo.mangadownloader.data.model.UserMessage
import com.lorenzo.mangadownloader.data.model.mangaStatusFromText
import com.lorenzo.mangadownloader.data.network.MangaNetworkClient
import com.lorenzo.mangadownloader.domain.isAdultGenre
import java.util.Locale
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

class MangapillSource(
    context: Context,
    networkClient: MangaNetworkClient,
    libraryRepository: LibraryRepository = LibraryRepository(context),
) : BaseMangaSource(context, networkClient, libraryRepository) {
    override val descriptor = Companion.descriptor

    override val invalidChapterUrlMessage: String =
        "URL manga o capitolo Mangapill non valido"

    override fun canHandleUrl(url: String): Boolean = handlesUrl(url)

    override fun searchManga(query: String): List<MangaSearchResult> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            return emptyList()
        }
        val url = "https://mangapill.com/search".toHttpUrl()
            .newBuilder()
            .addQueryParameter("q", trimmed)
            .build()
            .toString()

        return parseSearchResults(fetchString(url), url)
    }

    override fun fetchMangaDetails(mangaUrl: String): MangaDetails {
        val canonical = canonicalMangaUrl(mangaUrl)
            ?: throw IllegalArgumentException("URL manga non valido")
        return parseMangaDetails(fetchString(canonical), canonical)
    }

    override fun fetchPageImageUrls(chapterUrl: String): List<String> {
        return parsePageImageUrls(fetchString(chapterUrl), chapterUrl)
    }

    override fun canonicalMangaUrl(url: String): String? = canonicalSeriesUrl(url)

    companion object : MangaSourceSpec {
        override val descriptor = MangaSourceDescriptor(
            id = MangaSourceIds.MANGAPILL,
            displayName = "Mangapill",
            shortName = "MP",
            language = MangaSourceLanguage.ENG,
        )

        override val networkDomain = "mangapill.com"

        override fun create(
            context: Context,
            networkClient: MangaNetworkClient,
            libraryRepository: LibraryRepository,
        ): MangaSource = MangapillSource(context, networkClient, libraryRepository)

        private val mangaRegex =
            Regex("""^https?://mangapill\.com/manga/([^/?#]+)(?:/([^/?#]+))?""", RegexOption.IGNORE_CASE)
        private val chapterRegex =
            Regex("""^https?://mangapill\.com/chapters/([^/]+)/""", RegexOption.IGNORE_CASE)
        private val chapterNumberInTitle =
            Regex("""chapter\s+(\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)
        private val chapterNumberInUrl =
            Regex("""chapter-(\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)

        override fun handlesUrl(url: String): Boolean {
            return canonicalSeriesUrl(url) != null
        }

        override fun canonicalSeriesUrl(url: String): String? {
            val normalized = url.trim()
            val mangaMatch = mangaRegex.find(normalized)
            if (mangaMatch != null) {
                val id = mangaMatch.groupValues[1]
                return "https://mangapill.com/manga/$id"
            }
            val chapterMatch = chapterRegex.find(normalized)
            if (chapterMatch != null) {
                val mangaId = chapterMatch.groupValues[1].substringBefore('-')
                if (mangaId.isNotBlank()) {
                    return "https://mangapill.com/manga/$mangaId"
                }
            }
            return null
        }

        /** Estrae i risultati di ricerca dall'HTML della pagina `/search`. */
        fun parseSearchResults(raw: String, baseUrl: String): List<MangaSearchResult> {
            return parseSearchResults(Jsoup.parse(raw, baseUrl))
        }

        /** Estrae titolo, copertina e capitoli dall'HTML della pagina manga. */
        fun parseMangaDetails(raw: String, mangaUrl: String): MangaDetails {
            val canonical = canonicalSeriesUrl(mangaUrl)
                ?: throw IllegalArgumentException("URL manga non valido")
            return parseMangaDetails(Jsoup.parse(raw, canonical), canonical)
        }

        /** Estrae gli URL delle immagini di un capitolo dall'HTML del reader. */
        fun parsePageImageUrls(raw: String, chapterUrl: String): List<String> {
            return parsePageImageUrls(Jsoup.parse(raw, chapterUrl), chapterUrl)
        }

        private fun parseSearchResults(document: Document): List<MangaSearchResult> {
            val accumulated = linkedMapOf<String, SearchCardData>()

            for (anchor in document.select("""a[href^="/manga/"]""")) {
                val mangaUrl = canonicalSeriesUrl(anchor.absUrl("href")) ?: continue

                val image = anchor.selectFirst("img")
                val cover = image?.let { img ->
                    sequenceOf("data-src", "src")
                        .firstOrNull { attr ->
                            val value = img.attr(attr).trim()
                            value.isNotBlank() && !value.startsWith("data:")
                        }
                        ?.let { attr -> img.absUrl(attr) }
                }

                // L'alt della copertina è composto dal sito come "titolo + titolo
                // alternativo" (spesso identici: "One Piece One Piece"), quindi il
                // titolo affidabile è il div visibile della card; l'alt vale solo
                // come ultima risorsa, dimezzato quando le due metà coincidono.
                val heading = anchor.selectFirst("div.line-clamp-2")?.text()?.trim()
                    ?.takeIf { it.isNotBlank() }
                val fallback = firstNonBlankTrimmed(
                    anchor.attr("title"),
                    anchor.text(),
                    image?.attr("alt")?.let(::collapseDoubledTitle),
                )

                val entry = accumulated.getOrPut(mangaUrl) { SearchCardData() }
                // I generi sono chip testuali nella card del risultato ("Ecchi", "Romance"...).
                if (!entry.isAdult) {
                    entry.isAdult = searchResultCard(anchor) { canonicalSeriesUrl(it.absUrl("href")) }
                        .select("div")
                        .any { isAdultGenre(it.ownText()) }
                }
                if (entry.cover == null) {
                    entry.cover = cover
                }
                if (heading != null && !entry.titleFromHeading) {
                    entry.title = heading
                    entry.titleFromHeading = true
                } else if (entry.title == null) {
                    entry.title = fallback
                }
            }

            return accumulated.entries.mapNotNull { (mangaUrl, entry) ->
                val cover = entry.cover
                val title = entry.title?.trim().orEmpty().ifBlank {
                    mangaUrl.substringAfterLast('/').replace('-', ' ').trim()
                }
                if (title.isBlank()) {
                    null
                } else {
                    MangaSearchResult(
                        sourceId = MangaSourceIds.MANGAPILL,
                        title = title,
                        mangaUrl = mangaUrl,
                        coverUrl = cover,
                        isAdult = entry.isAdult,
                    )
                }
            }
        }

        /** Titolo e cover accumulati per URL canonico dai vari anchor della stessa card. */
        private class SearchCardData(
            var title: String? = null,
            var titleFromHeading: Boolean = false,
            var cover: String? = null,
            var isAdult: Boolean = false,
        )

        /**
         * Se [text] è la stessa stringa ripetuta due volte separata da uno spazio,
         * ne restituisce una sola metà (altrimenti la stringa trimmata invariata).
         */
        private fun collapseDoubledTitle(text: String): String {
            val trimmed = text.trim()
            val half = trimmed.length / 2
            if (trimmed.length % 2 == 1 &&
                trimmed[half] == ' ' &&
                trimmed.regionMatches(0, trimmed, half + 1, half)
            ) {
                return trimmed.substring(0, half)
            }
            return trimmed
        }

        private fun parseMangaDetails(document: Document, canonical: String): MangaDetails {
            val title = document.selectFirst("h1")?.text()?.trim().orEmpty().ifBlank { "manga" }
            val cover = findCoverImage(document)
            val chapters = parseChapterEntries(document)
            return MangaDetails(
                sourceId = MangaSourceIds.MANGAPILL,
                title = title,
                coverUrl = cover,
                mangaUrl = canonical,
                chapters = chapters,
                description = parseDescription(document),
                status = mangaStatusFromText(statusTextNearLabel(document, "Status", "Stato")),
            )
        }

        private fun parseChapterEntries(document: Document): List<ChapterEntry> {
            // Raccolta grezza: URL → (numero, gruppo). Mangapill può pubblicare la stessa
            // serie da più gruppi di scanlation, con capitoli numerati uguali ma URL diversi.
            val raw = linkedMapOf<String, Pair<String, String>>()

            for (link in document.select("""#chapters a[href^="/chapters/"]""")) {
                if (link.attr("href").trim().isBlank()) {
                    continue
                }
                val chapterUrl = link.absUrl("href")
                val title = link.attr("title").trim().ifBlank { link.text().trim() }
                val numberText = chapterNumberInTitle.find(title)?.groupValues?.getOrNull(1)
                    ?: chapterNumberInUrl.find(chapterUrl)?.groupValues?.getOrNull(1)
                    ?: continue

                raw[chapterUrl] = numberText to groupLabel(title)
            }

            if (raw.isEmpty()) {
                throw UserFacingStateException("Nessun capitolo trovato sulla pagina manga", UserMessage(R.string.error_no_chapters))
            }

            // Il gruppo più numeroso è quello "principale" e resta senza variante: il suo nome
            // file e le sue chiavi restano identici alle versioni precedenti dell'app, così i
            // capitoli già scaricati non diventano orfani. Solo gli altri vengono qualificati.
            val mainGroup = raw.values
                .groupingBy { (_, group) -> group }
                .eachCount()
                .maxByOrNull { (_, count) -> count }
                ?.key

            val entries = raw.map { (chapterUrl, data) ->
                val (numberText, group) = data
                val numberValue = DownloadStorage.parseChapterValueOrNull(numberText)
                    ?: throw IllegalArgumentException("Numero capitolo non valido: $numberText")

                ChapterEntry(
                    numberText = numberText,
                    numberValue = numberValue,
                    url = chapterUrl,
                    slug = chapterUrl.substringAfterLast('/'),
                    variantTag = group.takeIf { it != mainGroup },
                )
            }

            return entries.sortedBy { it.numberValue }
        }

        /**
         * Il gruppo di scanlation dedotto dal titolo dell'anchor: Mangapill antepone
         * `Group N` solo dal secondo in poi (`" Group 2 Chapter 1"`), quindi un titolo senza
         * prefisso è per convenzione il primo gruppo.
         */
        private fun groupLabel(title: String): String {
            val prefix = chapterNumberInTitle.find(title)
                ?.let { title.substring(0, it.range.first) }
                ?.trim()
                .orEmpty()
            return prefix.ifBlank { "Group 1" }
        }

        private fun parsePageImageUrls(document: Document, chapterUrl: String): List<String> {
            val selectors = listOf(
                "chapter-page img.js-page",
                "chapter-page picture img",
                "img.page-image",
            )

            val ordered = linkedSetOf<String>()
            for (selector in selectors) {
                for (image in document.select(selector)) {
                    val attr = if (image.attr("data-src").isNotBlank()) "data-src" else "src"
                    if (image.attr(attr).trim().isBlank()) {
                        continue
                    }
                    ordered.add(image.absUrl(attr))
                }
            }

            if (ordered.isEmpty()) {
                throw UserFacingStateException("Nessuna immagine trovata per il capitolo", UserMessage(R.string.error_no_images))
            }

            return ordered.toList()
        }

        private fun findCoverImage(document: Document): String? {
            val candidates = listOf(
                "figure img",
                "picture img",
                "div.flex img",
                "img",
            )
            for (selector in candidates) {
                for (image in document.select(selector)) {
                    val attr = if (image.attr("data-src").isNotBlank()) "data-src" else "src"
                    val src = image.attr(attr).trim()
                    if (src.isBlank()) {
                        continue
                    }
                    if (looksLikeCover(src, image)) {
                        return image.absUrl(attr)
                    }
                }
            }
            return null
        }

        private fun looksLikeCover(src: String, image: Element): Boolean {
            val lowered = src.lowercase(Locale.US)
            if ("mangapill.com" in lowered || "cdn.mangapill" in lowered || "cover" in lowered) {
                return true
            }
            val alt = image.attr("alt").lowercase(Locale.US)
            return alt.isNotBlank() && alt != "logo"
        }

    }
}
