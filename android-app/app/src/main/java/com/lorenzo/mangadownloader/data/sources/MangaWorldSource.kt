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
import com.lorenzo.mangadownloader.domain.reading.chapterDateFromItalianDate
import java.math.BigDecimal
import java.util.Locale
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

class MangaWorldSource(
    context: Context,
    networkClient: MangaNetworkClient,
    libraryRepository: LibraryRepository = LibraryRepository(context),
) : BaseMangaSource(context, networkClient, libraryRepository) {
    override val descriptor = Companion.descriptor

    override val invalidChapterUrlMessage: String =
        "URL manga o capitolo MangaWorld non valido"

    override fun canHandleUrl(url: String): Boolean = handlesUrl(url)

    override fun searchManga(query: String): List<MangaSearchResult> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            return emptyList()
        }
        val url = BASE_URL.toHttpUrl()
            .newBuilder()
            .addPathSegment("archive")
            .addQueryParameter("keyword", trimmed)
            .build()
            .toString()

        return parseSearchResults(fetchString(url))
    }

    override fun fetchMangaDetails(mangaUrl: String): MangaDetails {
        val canonical = canonicalMangaUrl(mangaUrl)
            ?: throw IllegalArgumentException("URL manga MangaWorld non valido")
        val document = fetchDocument(canonical)
        return parseMangaDetails(document, canonical)
    }

    override fun canonicalMangaUrl(url: String): String? = canonicalSeriesUrl(url)

    override fun fetchPageImageUrls(chapterUrl: String): List<String> {
        val readerUrl = chapterReaderUrl(chapterUrl)
            ?: throw IllegalArgumentException("URL capitolo MangaWorld non valido")
        val document = fetchDocument(readerUrl)
        return parsePageImageUrls(document, readerUrl)
    }

    override fun normalizeChapterUrlForComparison(url: String): String {
        return normalizedChapterIdentityUrl(url) ?: super.normalizeChapterUrlForComparison(url)
    }

    companion object : MangaSourceSpec {
        override val descriptor = MangaSourceDescriptor(
            id = MangaSourceIds.MANGA_WORLD,
            displayName = "MangaWorld",
            shortName = "MW",
            language = MangaSourceLanguage.ITA,
        )

        override val networkDomain = "mangaworld.mx"

        override fun create(
            context: Context,
            networkClient: MangaNetworkClient,
            libraryRepository: LibraryRepository,
        ): MangaSource = MangaWorldSource(context, networkClient, libraryRepository)

        /**
         * Dominio con cui le serie sono salvate. Il sito ha traslocato su `mangaworld.me`
         * (2026-11): le richieste ci arrivano da `sources.json` o, prima che il file sia
         * scaricato, dal redirect 301 del dominio vecchio.
         */
        private const val BASE_URL = "https://www.mangaworld.mx/"

        /** Qualunque dominio `mangaworld.<tld>`: i link letti dal sito nuovo restano validi. */
        private const val HOST_PATTERN = """(?:www\.)?mangaworld\.[a-z]{2,}"""
        private val mangaRegex =
            Regex(
                """^https?://$HOST_PATTERN/manga/(\d+)(?:/[^/?#]+)?/?(?:[?#].*)?$""",
                RegexOption.IGNORE_CASE,
            )
        private val readRegex =
            Regex(
                """^https?://$HOST_PATTERN/manga/(\d+)(?:/([^/?#]+))?/read/([^/?#]+)(?:/\d+)?""",
                RegexOption.IGNORE_CASE,
            )
        private val readingEntryRegex =
            Regex("""(capitolo|volume)\s+(\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)
        private val oneshotRegex = Regex("""\bone[\s-]?shot\b""", RegexOption.IGNORE_CASE)

        override fun handlesUrl(url: String): Boolean {
            return canonicalSeriesUrl(url) != null || chapterReaderUrl(url) != null
        }

        override fun canonicalSeriesUrl(url: String): String? {
            val normalized = url.trim()
            readRegex.find(normalized)?.let { match ->
                return "${BASE_URL}manga/${match.groupValues[1]}"
            }
            mangaRegex.find(normalized)?.let { match ->
                return "${BASE_URL}manga/${match.groupValues[1]}"
            }
            return null
        }

        fun parseSearchResults(raw: String): List<MangaSearchResult> {
            return parseSearchResults(Jsoup.parse(raw, BASE_URL))
        }

        fun parseMangaDetails(raw: String, mangaUrl: String): MangaDetails {
            return parseMangaDetails(Jsoup.parse(raw, mangaUrl), mangaUrl)
        }

        fun parsePageImageUrls(raw: String, chapterUrl: String): List<String> {
            return parsePageImageUrls(Jsoup.parse(raw, chapterUrl), chapterUrl)
        }

        private fun parseSearchResults(document: Document): List<MangaSearchResult> {
            val results = linkedMapOf<String, MangaSearchResult>()
            // Archivio: `<article class="card archive-card">` dentro `.archive-grid`, con la
            // copertina in `a.card-cover` e il titolo in `.card-title a`.
            val selectors = """.archive-grid a.card-cover[href*="/manga/"], .archive-grid .card-title a[href*="/manga/"]"""
            for (anchor in document.select(selectors)) {
                val mangaUrl = canonicalSeriesUrl(anchor.absUrl("href")) ?: continue
                val entry = anchor.closest(".card")
                val title = firstNonBlankTrimmed(
                    anchor.attr("title"),
                    anchor.text(),
                    entry?.selectFirst(".card-title")?.text(),
                    entry?.selectFirst("img")?.attr("alt"),
                ) ?: continue
                val cover = entry?.selectFirst("img")
                    ?.let { image ->
                        firstNonBlankTrimmed(image.absUrl("src"), image.absUrl("data-src"))
                    }
                results[mangaUrl] = MangaSearchResult(
                    sourceId = MangaSourceIds.MANGA_WORLD,
                    title = title,
                    mangaUrl = mangaUrl,
                    coverUrl = cover,
                    // "Generi:" della card: link `archive?genre=<slug>` (adulti, ecchi, hentai...).
                    isAdult = entry?.select("a[href*=genre=]").orEmpty().any { link ->
                        isAdultGenre(link.text()) ||
                            isAdultGenre(link.attr("href").substringAfter("genre=").substringBefore('&'))
                    },
                )
            }
            return results.values.toList()
        }

        private fun parseMangaDetails(document: Document, mangaUrl: String): MangaDetails {
            val canonical = canonicalSeriesUrl(mangaUrl)
                ?: throw IllegalArgumentException("URL manga MangaWorld non valido")
            val title = document.selectFirst("h1.manga-title")?.text()?.trim()
                ?: document.selectFirst("h1")?.text()?.trim()
                ?: "manga"
            val cover = firstNonBlankTrimmed(
                document.selectFirst("""meta[property="og:image"]""")?.attr("content"),
            )
            val description = parseDescription(document, ".manga-plot")
            val chapters = parseChapters(document)
            return MangaDetails(
                sourceId = MangaSourceIds.MANGA_WORLD,
                title = title,
                coverUrl = cover,
                mangaUrl = canonical,
                chapters = chapters,
                description = description,
                status = mangaStatusFromText(statusTextNearLabel(document, "Stato", "Status")),
            )
        }

        private fun parseChapters(document: Document): List<ChapterEntry> {
            // `.volume-list` contiene un `.volume` per volume (nome in `.volume-name`, capitoli
            // in `ul.volume-chapters`) oppure, per le serie senza volumi, un solo
            // `ul.single-chapters`. Ogni capitolo è un `a.ch` con nome in `.ch-name`.
            val entries = linkedMapOf<String, ChapterEntry>()
            val oneshots = linkedMapOf<String, ChapterEntry>()
            for (volume in document.select(".volume-list .volume")) {
                val volumeText = volume.selectFirst(".volume-name")?.text()?.trim()
                collectChapterEntries(
                    target = entries,
                    oneshots = oneshots,
                    anchors = volume.select("""a.ch[href*="/read/"]"""),
                    volumeText = volumeText,
                )
            }

            val ungroupedAnchors = document.select(""".volume-list a.ch[href*="/read/"]""")
                .filter { anchor -> anchor.closest(".volume") == null }
            collectChapterEntries(
                target = entries,
                oneshots = oneshots,
                anchors = ungroupedAnchors,
                volumeText = null,
            )

            // Un oneshot conta come capitolo 1, ma solo se la serie non ha capitoli numerati:
            // altrimenti ci sarebbero due "capitolo 1".
            if (entries.isEmpty()) {
                entries.putAll(oneshots)
            }

            if (entries.isEmpty()) {
                throw UserFacingStateException("Nessun capitolo trovato sulla pagina manga", UserMessage(R.string.error_no_chapters))
            }

            return entries.values.sortedBy { it.numberValue }
        }

        private fun collectChapterEntries(
            target: LinkedHashMap<String, ChapterEntry>,
            oneshots: LinkedHashMap<String, ChapterEntry>,
            anchors: Iterable<Element>,
            volumeText: String?,
        ) {
            for (anchor in anchors) {
                val href = anchor.absUrl("href").ifBlank { anchor.attr("href").trim() }
                val chapterUrl = chapterReaderUrl(href) ?: continue
                val title = firstNonBlankTrimmed(
                    anchor.selectFirst(".ch-name")?.text(),
                    anchor.selectFirst("span")?.text(),
                    anchor.attr("title"),
                    anchor.text(),
                ) ?: continue
                val entryMatch = readingEntryRegex.find(title)
                if (entryMatch == null) {
                    if (oneshotRegex.containsMatchIn(title)) {
                        oneshots[chapterUrl] = chapterEntry(anchor, chapterUrl, "1", "Capitolo", volumeText)
                    }
                    continue
                }
                val labelPrefix = entryMatch.groupValues[1]
                    .lowercase(Locale.US)
                    .replaceFirstChar { it.titlecase(Locale.US) }
                target[chapterUrl] = chapterEntry(
                    anchor = anchor,
                    chapterUrl = chapterUrl,
                    numberText = entryMatch.groupValues[2].trim(),
                    labelPrefix = labelPrefix,
                    volumeText = volumeText,
                )
            }
        }

        private fun chapterEntry(
            anchor: Element,
            chapterUrl: String,
            numberText: String,
            labelPrefix: String,
            volumeText: String?,
        ): ChapterEntry {
            val numberValue = DownloadStorage.parseChapterValueOrNull(numberText)
                ?: numberText.toBigDecimalOrNull()
                ?: BigDecimal(numberText)
            val normalizedVolumeText = volumeText?.takeIf(String::isNotBlank)
            return ChapterEntry(
                numberText = numberText,
                numberValue = numberValue,
                url = chapterUrl,
                slug = chapterSlug(chapterUrl, numberText),
                volumeText = normalizedVolumeText.takeUnless { labelPrefix == "Volume" },
                labelPrefix = labelPrefix,
                // MangaWorld mette la data dentro l'anchor, dopo il nome del capitolo:
                // `<span class="ch-date">03 Maggio 2022</span>`. In italiano per esteso.
                publishedAtMillis = chapterDateFromItalianDate(
                    anchor.selectFirst(".ch-date")?.text(),
                ),
            )
        }

        private fun parsePageImageUrls(document: Document, chapterUrl: String): List<String> {
            val ordered = linkedSetOf<String>()
            for (image in document.select("""img.reader-page""")) {
                val src = firstNonBlankTrimmed(
                    image.absUrl("data-src"),
                    image.absUrl("src"),
                    image.attr("data-src"),
                    image.attr("src"),
                ) ?: continue
                ordered.add(src)
            }
            if (ordered.isEmpty()) {
                throw UserFacingStateException("Nessuna immagine trovata per il capitolo", UserMessage(R.string.error_no_images))
            }
            return ordered.toList()
        }

        private fun chapterReaderUrl(url: String): String? {
            val normalized = url.trim()
            val match = readRegex.find(normalized) ?: return null
            val mangaId = match.groupValues[1]
            val slug = match.groupValues.getOrNull(2).orEmpty()
            val chapterId = match.groupValues[3]
            return buildString {
                append(BASE_URL)
                append("manga/")
                append(mangaId)
                if (slug.isNotBlank()) {
                    append('/')
                    append(slug)
                }
                append("/read/")
                append(chapterId)
                append("?style=list")
            }
        }

        private fun normalizedChapterIdentityUrl(url: String): String? {
            val match = readRegex.find(url.trim()) ?: return null
            return "${BASE_URL}manga/${match.groupValues[1]}/read/${match.groupValues[3]}"
        }

        private fun chapterSlug(chapterUrl: String, numberText: String): String {
            val id = readRegex.find(chapterUrl)?.groupValues?.getOrNull(3)
                ?: chapterUrl.substringBefore('?').substringAfterLast('/')
            val chapter = numberText.lowercase(Locale.US).replace('.', '-')
            return "capitolo-$chapter-$id"
        }

    }
}
