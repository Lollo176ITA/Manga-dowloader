package com.lorenzo.mangadownloader.data.sources

import com.lorenzo.mangadownloader.data.library.DownloadStorage
import com.lorenzo.mangadownloader.data.model.MangaPublicationStatus
import com.lorenzo.mangadownloader.data.model.MangaSearchResult
import com.lorenzo.mangadownloader.data.model.identityKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class MangaSourcesTest {

    @Test
    fun descriptorsForScope_escludeLeFontiDisabilitate() {
        val ids = MangaSourceCatalog
            .descriptorsForScope(SearchScope.ALL, disabledSourceIds = setOf(MangaSourceIds.VYMANGA))
            .map { it.id }
        assertFalse(MangaSourceIds.VYMANGA in ids)
        assertTrue(MangaSourceIds.MANGAPILL in ids)
    }

    @Test
    fun descriptorsForScope_linguaSenzaFontiAttiveRipiegaSulleAltreAttive() {
        val disabled = MangaSourceCatalog.descriptorsForScope(SearchScope.ITA).map { it.id }.toSet()
        val ids = MangaSourceCatalog
            .descriptorsForScope(SearchScope.ITA, disabledSourceIds = disabled)
            .map { it.id }

        // Mai le fonti che l'utente ha spento: si ripiega sulle fonti attive (inglesi).
        assertTrue(ids.none { it in disabled })
        assertEquals(
            MangaSourceCatalog.descriptorsForScope(SearchScope.ENG).map { it.id },
            ids,
        )
    }

    @Test
    fun descriptorsForScope_tutteLeFontiSpenteRipiegaSullElencoCompleto() {
        val tutteSpente = MangaSourceCatalog.descriptors.map { it.id }.toSet()

        // Rete di sicurezza: senza nessuna fonte attiva si torna al catalogo completo,
        // continuando a rispettare lo scope. La ricerca non interroga mai zero fonti.
        assertEquals(
            MangaSourceCatalog.descriptorsForScope(SearchScope.ITA).map { it.id },
            MangaSourceCatalog.descriptorsForScope(SearchScope.ITA, tutteSpente).map { it.id },
        )
        assertEquals(
            MangaSourceCatalog.descriptors.map { it.id },
            MangaSourceCatalog.descriptorsForScope(SearchScope.ALL, tutteSpente).map { it.id },
        )
    }

    @Test
    fun languagesWithEnabledSources_escludeLeLingueSenzaFontiAttive() {
        val engIds = MangaSourceCatalog.descriptorsForScope(SearchScope.ENG).map { it.id }.toSet()

        assertEquals(
            listOf(MangaSourceLanguage.ITA, MangaSourceLanguage.ENG),
            MangaSourceCatalog.languagesWithEnabledSources(emptySet()),
        )
        assertEquals(
            listOf(MangaSourceLanguage.ITA),
            MangaSourceCatalog.languagesWithEnabledSources(engIds),
        )
    }

    @Test
    fun mangapillCanonicalSeriesUrl_normalizesChapterUrl() {
        val normalized = MangapillSource.canonicalSeriesUrl(
            "https://mangapill.com/chapters/12345/berserk-chapter-10",
        )

        assertEquals("https://mangapill.com/manga/12345", normalized)
    }

    @Test
    fun mangapillCanonicalSeriesUrl_stripsMangaSlugForStableIdentity() {
        val normalized = MangapillSource.canonicalSeriesUrl(
            "https://mangapill.com/manga/12345/berserk",
        )

        assertEquals("https://mangapill.com/manga/12345", normalized)
    }

    @Test
    fun sourceCatalog_mangapillIdentityKeyMatchesSluggedAndChapterUrls() {
        val sluggedKey = MangaSourceCatalog.identityKey(
            sourceId = MangaSourceIds.MANGAPILL,
            mangaUrl = "https://mangapill.com/manga/12345/berserk",
        )
        val chapterKey = MangaSourceCatalog.identityKey(
            sourceId = MangaSourceIds.MANGAPILL,
            mangaUrl = "https://mangapill.com/chapters/12345/berserk-chapter-10",
        )

        assertEquals("mangapill::https://mangapill.com/manga/12345", sluggedKey)
        assertEquals(sluggedKey, chapterKey)
    }

    @Test
    fun mangapillSearchResults_mapsCanonicalUrlsAndMergesDuplicateAnchors() {
        val results = MangapillSource.parseSearchResults(
            """
            <div class="container">
              <a href="/manga/12345/berserk">
                <img data-src="https://cdn.mangapill.com/cover/berserk.jpeg" alt="">
              </a>
              <a href="/manga/12345/berserk" title="Berserk">Berserk</a>
              <a href="/manga/678/oyasumi-punpun">
                <img src="https://cdn.mangapill.com/cover/punpun.jpeg" alt="Oyasumi Punpun">
              </a>
            </div>
            """.trimIndent(),
            "https://mangapill.com/search?q=ber",
        )

        assertEquals(2, results.size)
        assertEquals(MangaSourceIds.MANGAPILL, results.first().sourceId)
        assertEquals("Berserk", results.first().title)
        assertEquals("https://mangapill.com/manga/12345", results.first().mangaUrl)
        assertTrue(results.first().coverUrl!!.endsWith("berserk.jpeg"))
        assertEquals("Oyasumi Punpun", results[1].title)
        assertEquals("https://mangapill.com/manga/678", results[1].mangaUrl)
    }

    @Test
    fun mangapillSearchResults_prefersVisibleHeadingOverDoubledImageAlt() {
        // HTML reale delle card di ricerca Mangapill: l'alt della copertina è
        // "titolo + titolo alternativo" concatenati ("One Piece One Piece"),
        // il titolo pulito sta nel div "line-clamp-2" del secondo anchor.
        val results = MangapillSource.parseSearchResults(
            """
            <div class="my-3 grid">
              <div>
                <a href="/manga/2/one-piece" class="relative block">
                  <figure>
                    <img data-src="https://cdn.mangapill.com/i/2.webp" alt="One Piece One Piece">
                  </figure>
                </a>
                <div class="flex flex-col justify-end">
                  <a href="/manga/2/one-piece" class="mb-2">
                    <div class="mt-3 font-black leading-tight line-clamp-2">One Piece</div>
                  </a>
                </div>
              </div>
            </div>
            """.trimIndent(),
            "https://mangapill.com/search?q=one+piece",
        )

        assertEquals(1, results.size)
        assertEquals("One Piece", results.first().title)
        assertTrue(results.first().coverUrl!!.endsWith("2.webp"))
    }

    @Test
    fun mangapillSearchResults_collapsesDoubledAltWhenHeadingMissing() {
        // Senza il div del titolo (layout diverso/futuro) resta solo l'alt:
        // se è la stessa stringa ripetuta due volte va dimezzato, altrimenti
        // va tenuto intatto.
        val results = MangapillSource.parseSearchResults(
            """
            <div>
              <a href="/manga/3259/one-piece-party">
                <img src="https://cdn.mangapill.com/i/3259.webp" alt="One Piece Party One Piece Party">
              </a>
              <a href="/manga/12345/berserk">
                <img src="https://cdn.mangapill.com/i/12345.webp" alt="Berserk">
              </a>
            </div>
            """.trimIndent(),
            "https://mangapill.com/search?q=one+piece",
        )

        assertEquals(2, results.size)
        assertEquals("One Piece Party", results.first().title)
        assertEquals("Berserk", results[1].title)
    }

    @Test
    fun mangapillMangaDetails_sortsChaptersAscendingAndReadsCover() {
        val details = MangapillSource.parseMangaDetails(
            """
            <html><body>
              <h1>Berserk</h1>
              <figure><img data-src="https://cdn.mangapill.com/cover/berserk.jpeg" alt="Berserk"></figure>
              <div id="chapters">
                <a href="/chapters/12345-13900000/berserk-chapter-2" title="Chapter 2">Chapter 2</a>
                <a href="/chapters/12345-13900000/berserk-chapter-10" title="Chapter 10">Chapter 10</a>
                <a href="/chapters/12345-13900000/berserk-chapter-1" title="Chapter 1">Chapter 1</a>
              </div>
            </body></html>
            """.trimIndent(),
            "https://mangapill.com/manga/12345/berserk",
        )

        assertEquals(MangaSourceIds.MANGAPILL, details.sourceId)
        assertEquals("Berserk", details.title)
        assertEquals("https://mangapill.com/manga/12345", details.mangaUrl)
        assertEquals(listOf("1", "2", "10"), details.chapters.map { it.numberText })
        assertTrue(details.chapters.first().url.endsWith("berserk-chapter-1"))
        assertTrue(details.coverUrl!!.endsWith("berserk.jpeg"))
    }

    @Test
    fun mangapillMangaDetails_fallsBackToChapterNumberFromUrl() {
        val details = MangapillSource.parseMangaDetails(
            """
            <html><body>
              <h1>Berserk</h1>
              <div id="chapters">
                <a href="/chapters/12345-13900020/berserk-chapter-2">Leggi</a>
                <a href="/chapters/12345-13900010/berserk-chapter-1">Leggi</a>
              </div>
            </body></html>
            """.trimIndent(),
            "https://mangapill.com/manga/12345/berserk",
        )

        assertEquals(listOf("1", "2"), details.chapters.map { it.numberText })
    }

    @Test
    fun mangapillMangaDetails_qualifiesOnlySecondaryScanlationGroup() {
        // Mangapill pubblica più gruppi per la stessa serie: il titolo dell'anchor antepone
        // "Group N" dal secondo in poi. Il gruppo più numeroso resta senza variante (nomi file
        // e chiavi invariati); gli altri vengono qualificati per non collidere.
        val details = MangapillSource.parseMangaDetails(
            """
            <html><body>
              <h1>Berserk</h1>
              <div id="chapters">
                <a href="/chapters/1-20003000/berserk-chapter-3" title=" Group 2 Chapter 3">Group 2 Chapter 3</a>
                <a href="/chapters/1-20002000/berserk-chapter-2" title=" Group 2 Chapter 2">Group 2 Chapter 2</a>
                <a href="/chapters/1-20001000/berserk-chapter-1" title=" Group 2 Chapter 1">Group 2 Chapter 1</a>
                <a href="/chapters/1-10001000/berserk-chapter-1" title=" Chapter 1">Chapter 1</a>
              </div>
            </body></html>
            """.trimIndent(),
            "https://mangapill.com/manga/1/berserk",
        )

        assertEquals(4, details.chapters.size)
        val chapterOnes = details.chapters.filter { it.numberText == "1" }
        assertEquals(2, chapterOnes.size)

        // Il gruppo maggioritario ("Group 2", 3 capitoli) resta il principale.
        val main = chapterOnes.first { it.url.contains("1-20001000") }
        assertNull(main.variantTag)
        assertEquals("Capitolo 1", main.displayShortLabel())
        assertEquals("chapter_001.cbz", DownloadStorage.buildChapterFileName(main))

        // Quello del gruppo minoritario viene qualificato: etichetta e file distinti.
        val secondary = chapterOnes.first { it.url.contains("1-10001000") }
        assertEquals("Group 1", secondary.variantTag)
        assertEquals("Capitolo 1 (Group 1)", secondary.displayShortLabel())
        assertEquals("chapter_001__Group_1.cbz", DownloadStorage.buildChapterFileName(secondary))
    }

    @Test
    fun mangapillMangaDetails_singleGroupKeepsChaptersUnqualified() {
        // Caso normale (un solo gruppo): nessuna variante, così nulla cambia per le serie
        // già in libreria.
        val details = MangapillSource.parseMangaDetails(
            """
            <html><body>
              <h1>Berserk</h1>
              <div id="chapters">
                <a href="/chapters/12345-2/berserk-chapter-2" title="Chapter 2">Chapter 2</a>
                <a href="/chapters/12345-1/berserk-chapter-1" title="Chapter 1">Chapter 1</a>
              </div>
            </body></html>
            """.trimIndent(),
            "https://mangapill.com/manga/12345/berserk",
        )

        assertTrue(details.chapters.all { it.variantTag == null })
        assertEquals("chapter_001.cbz", DownloadStorage.buildChapterFileName(details.chapters.first()))
    }

    @Test
    fun mangapillChapterPages_readsReaderImagesInOrder() {
        val pages = MangapillSource.parsePageImageUrls(
            """
            <div id="reader">
              <chapter-page><img class="js-page lazy" data-src="https://cdn.mangapill.com/chapters/12345-10/1.png"></chapter-page>
              <chapter-page><img class="js-page lazy" data-src="https://cdn.mangapill.com/chapters/12345-10/2.png"></chapter-page>
            </div>
            """.trimIndent(),
            "https://mangapill.com/chapters/12345-10/berserk-chapter-10",
        )

        assertEquals(2, pages.size)
        assertTrue(pages.first().endsWith("1.png"))
        assertTrue(pages.last().endsWith("2.png"))
    }

    @Test
    fun hastaSearchResponse_mapsAbsoluteUrlsAndSourceId() {
        val results = HastaTeamSource.parseSearchResponse(
            """
            {
              "comics": [
                {
                  "title": "Yotsuba&!",
                  "thumbnail": "https://reader.hastateam.com/storage/comics/yotsuba.jpg",
                  "url": "/comics/yotsuba"
                }
              ]
            }
            """.trimIndent(),
        )

        assertEquals(1, results.size)
        assertEquals(MangaSourceIds.HASTA_TEAM, results.first().sourceId)
        assertEquals("https://reader.hastateam.com/comics/yotsuba", results.first().mangaUrl)
    }

    @Test
    fun hastaMangaDetails_sortsChaptersAscending_andHandlesSubchapter() {
        val details = HastaTeamSource.parseMangaDetails(
            """
            {
              "comic": {
                "title": "Yotsuba&!",
                "thumbnail": "https://reader.hastateam.com/storage/comics/yotsuba.jpg",
                "url": "/comics/yotsuba",
                "chapters": [
                  {
                    "chapter": 2,
                    "subchapter": null,
                    "url": "/read/yotsuba/it/vol/1/ch/2",
                    "slug_lang_vol_ch_sub": "it-1-2-N"
                  },
                  {
                    "chapter": 1,
                    "subchapter": 5,
                    "url": "/read/yotsuba/it/vol/1/ch/1/sub/5",
                    "slug_lang_vol_ch_sub": "it-1-1-5"
                  },
                  {
                    "chapter": 1,
                    "subchapter": null,
                    "url": "/read/yotsuba/it/vol/1/ch/1",
                    "slug_lang_vol_ch_sub": "it-1-1-N"
                  }
                ]
              }
            }
            """.trimIndent(),
        )

        assertEquals(MangaSourceIds.HASTA_TEAM, details.sourceId)
        assertEquals("https://reader.hastateam.com/comics/yotsuba", details.mangaUrl)
        assertEquals(listOf("1", "1.5", "2"), details.chapters.map { it.numberText })
    }

    @Test
    fun hastaChapterPages_readsPagesFromJson() {
        val pages = HastaTeamSource.parseChapterPageUrls(
            """
            {
              "chapter": {
                "pages": [
                  "https://reader.hastateam.com/storage/comics/yotsuba/001.png",
                  "https://reader.hastateam.com/storage/comics/yotsuba/002.png"
                ]
              }
            }
            """.trimIndent(),
        )

        assertEquals(2, pages.size)
        assertTrue(pages.first().endsWith("001.png"))
    }

    @Test
    fun sourceCatalog_resolvesSourceIdAndIdentityKeys() {
        val hastaResolved = MangaSourceCatalog.resolveSourceId(
            sourceId = null,
            url = "https://reader.hastateam.com/read/yotsuba/it/vol/1/ch/1",
        )
        val identityKey = MangaSourceCatalog.identityKey(
            sourceId = MangaSourceIds.HASTA_TEAM,
            mangaUrl = "https://reader.hastateam.com/read/yotsuba/it/vol/1/ch/1",
        )

        assertEquals(MangaSourceIds.HASTA_TEAM, hastaResolved)
        assertEquals(
            "hasta_team::https://reader.hastateam.com/comics/yotsuba",
            identityKey,
        )
    }

    @Test
    fun mangaWorldCanonicalSeriesUrl_normalizesSeriesAndReaderUrls() {
        val series = MangaWorldSource.canonicalSeriesUrl(
            "https://www.mangaworld.mx/manga/2604/return-of-the-blossoming-blade/",
        )
        val chapter = MangaWorldSource.canonicalSeriesUrl(
            "https://www.mangaworld.mx/manga/2604/return-of-the-blossoming-blade/read/61b258ba55fbd201aaff53e9/1?style=list",
        )

        assertEquals("https://www.mangaworld.mx/manga/2604", series)
        assertEquals(series, chapter)
    }

    @Test
    fun mangaWorldCanonicalSeriesUrl_keepsTheSavedDomainForLinksFromTheNewSite() {
        // Il sito è su mangaworld.me: i suoi link devono dare la stessa serie salvata su .mx,
        // anche prima che sources.json riporti le pagine al dominio di partenza.
        assertEquals(
            "https://www.mangaworld.mx/manga/1708",
            MangaWorldSource.canonicalSeriesUrl("https://www.mangaworld.me/manga/1708/one-piece"),
        )
        assertTrue(MangaWorldSource.handlesUrl("https://www.mangaworld.me/manga/1708/one-piece/read/6b03"))
        assertFalse(MangaWorldSource.handlesUrl("https://www.notmangaworld.me/manga/1708/one-piece"))
    }

    @Test
    fun mangaWorldSearchResults_readsArchiveEntries() {
        // Markup reale dell'archivio (2026-11), ridotto.
        val results = MangaWorldSource.parseSearchResults(
            """
            <div class="archive-grid">
              <article class="card archive-card">
                <a class="card-cover" href="https://www.mangaworld.me/manga/1738/solo-leveling" tabindex="-1" title="Solo Leveling">
                  <img src="https://cdn.mangaworld.me/mangas/5f7a.jpg?1" alt="Solo Leveling" loading="lazy">
                </a>
                <div class="card-body">
                  <div class="card-tags">
                    <a class="tag" href="https://www.mangaworld.me/archive?type=manhwa">Manhwa</a>
                    <a class="status is-completed" href="https://www.mangaworld.me/archive?status=completed">Finito</a>
                  </div>
                  <h3 class="card-title"><a href="https://www.mangaworld.me/manga/1738/solo-leveling" title="Solo Leveling">Solo Leveling</a></h3>
                  <dl class="fact-list">
                    <div><dt>Generi:</dt><dd><a href="https://www.mangaworld.me/archive?genre=azione">Azione</a></dd></div>
                  </dl>
                </div>
              </article>
            </div>
            """.trimIndent(),
        )

        assertEquals(1, results.size)
        assertEquals(MangaSourceIds.MANGA_WORLD, results.first().sourceId)
        assertEquals("Solo Leveling", results.first().title)
        assertEquals("https://www.mangaworld.mx/manga/1738", results.first().mangaUrl)
        assertEquals("https://cdn.mangaworld.me/mangas/5f7a.jpg?1", results.first().coverUrl)
        assertFalse(results.first().isAdult)
    }

    @Test
    fun mangaWorldSearchResults_ignoresCardsOutsideTheArchiveGrid() {
        val results = MangaWorldSource.parseSearchResults(
            """
            <aside><article class="card"><h3 class="card-title"><a href="https://www.mangaworld.me/manga/1/berserk">Berserk</a></h3></article></aside>
            <div class="archive-grid"></div>
            """.trimIndent(),
        )

        assertTrue(results.isEmpty())
    }

    @Test
    fun mangaWorldMangaDetails_sortsChaptersAscending() {
        val details = MangaWorldSource.parseMangaDetails(
            """
            <head>
              <meta property="og:image" content="https://cdn.mangaworld.me/mangas/cover.png">
              <meta property="og:description" content="Descrizione breve dei meta.">
            </head>
            <h1 class="manga-title display">Auto Hunting</h1>
            <dl class="fact-list"><div><dt>Stato:</dt><dd><a href="https://www.mangaworld.me/archive?status=ongoing">In corso</a></dd></div></dl>
            <section class="panel"><h2 class="panel-title display">Trama</h2><p class="manga-plot">Una seconda vita piena di magia e mostri.</p></section>
            <a class="btn btn-primary read-next" href="https://www.mangaworld.me/manga/2128/auto-hunting/read/chapter-1" data-read-next>Continua: <span>Capitolo 01</span></a>
            <div class="volume-list" data-chapters-list>
              <ul class="ch-list single-chapters">
                <li class="ch-row"><a class="ch" href="https://www.mangaworld.me/manga/2128/auto-hunting/read/chapter-2" title="Auto Hunting Capitolo 02 Scan ITA"><span class="ch-label"><span class="ch-name">Capitolo 02</span></span><span class="ch-date">08 Novembre 2026</span></a></li>
                <li class="ch-row"><a class="ch" href="https://www.mangaworld.me/manga/2128/auto-hunting/read/chapter-1" title="Auto Hunting Capitolo 01 Scan ITA"><span class="ch-label"><span class="ch-name">Capitolo 01</span></span><span class="ch-date">01 Novembre 2026</span></a></li>
              </ul>
            </div>
            """.trimIndent(),
            "https://www.mangaworld.me/manga/2128/auto-hunting",
        )

        assertEquals(MangaSourceIds.MANGA_WORLD, details.sourceId)
        assertEquals("Auto Hunting", details.title)
        assertEquals("https://www.mangaworld.mx/manga/2128", details.mangaUrl)
        assertEquals("https://cdn.mangaworld.me/mangas/cover.png", details.coverUrl)
        assertEquals(listOf("01", "02"), details.chapters.map { it.numberText })
        assertEquals(
            "https://www.mangaworld.mx/manga/2128/auto-hunting/read/chapter-1?style=list",
            details.chapters.first().url,
        )
        assertEquals("Una seconda vita piena di magia e mostri.", details.description)
        assertEquals(MangaPublicationStatus.ONGOING, details.status)
    }

    @Test
    fun mangaWorldMangaDetails_readsVolumeGroupsWhenPresent() {
        val details = MangaWorldSource.parseMangaDetails(
            """
            <h1 class="manga-title display">Shingeki no Kyojin</h1>
            <div class="volume-list" data-chapters-list>
              <div class="volume">
                <div class="volume-row"><button class="volume-head" type="button"><span class="volume-name">Volume 02</span><span class="volume-count">0/1 letti</span></button></div>
                <ul class="ch-list volume-chapters">
                  <li class="ch-row"><a class="ch" href="https://www.mangaworld.me/manga/1816/shingeki-no-kyojin/read/chapter-5" title="Shingeki no Kyojin Capitolo 05 Scan ITA"><span class="ch-label"><span class="ch-name">Capitolo 05</span></span></a></li>
                </ul>
              </div>
              <div class="volume">
                <div class="volume-row"><button class="volume-head" type="button"><span class="volume-name">Volume 01</span><span class="volume-count">0/1 letti</span></button></div>
                <ul class="ch-list volume-chapters">
                  <li class="ch-row"><a class="ch" href="https://www.mangaworld.me/manga/1816/shingeki-no-kyojin/read/chapter-1" title="Shingeki no Kyojin Capitolo 01 Scan ITA"><span class="ch-label"><span class="ch-name">Capitolo 01</span></span></a></li>
                </ul>
              </div>
            </div>
            """.trimIndent(),
            "https://www.mangaworld.me/manga/1816/shingeki-no-kyojin",
        )

        assertEquals(listOf("01", "05"), details.chapters.map { it.numberText })
        assertEquals(listOf("Volume 01", "Volume 02"), details.chapters.map { it.volumeText })
        assertEquals("Volume 01 - Capitolo 1", details.chapters.first().displayLabel())
    }

    @Test
    fun mangaWorldMangaDetails_readsVolumeOnlyEntries() {
        val details = MangaWorldSource.parseMangaDetails(
            """
            <h1 class="manga-title display">20th Century Boys</h1>
            <div class="volume-list" data-chapters-list>
              <div class="volume">
                <div class="volume-row"><button class="volume-head" type="button"><span class="volume-name">Volume 02</span></button></div>
                <ul class="ch-list volume-chapters">
                  <li class="ch-row"><a class="ch" href="https://www.mangaworld.me/manga/2726/20th-century-boys/read/volume-2" title="20th Century Boys Volume 02 Scan ITA"><span class="ch-label"><span class="ch-name">Volume 02</span></span></a></li>
                </ul>
              </div>
              <div class="volume">
                <div class="volume-row"><button class="volume-head" type="button"><span class="volume-name">Volume 01</span></button></div>
                <ul class="ch-list volume-chapters">
                  <li class="ch-row"><a class="ch" href="https://www.mangaworld.me/manga/2726/20th-century-boys/read/volume-1" title="20th Century Boys Volume 01 Scan ITA"><span class="ch-label"><span class="ch-name">Volume 01</span></span></a></li>
                </ul>
              </div>
            </div>
            """.trimIndent(),
            "https://www.mangaworld.me/manga/2726/20th-century-boys",
        )

        assertEquals(listOf("01", "02"), details.chapters.map { it.numberText })
        assertEquals(listOf("Volume", "Volume"), details.chapters.map { it.labelPrefix })
        assertTrue(details.chapters.none { it.volumeText != null })
        assertEquals("Volume 1", details.chapters.first().displayLabel())
    }

    @Test
    fun mangaWorldMangaDetails_readsAOneshotAsChapterOne() {
        // manga/3294: l'unico capitolo si chiama "Oneshot", senza numero.
        val details = MangaWorldSource.parseMangaDetails(
            """
            <h1 class="manga-title display">Nami VS Kalifa</h1>
            <div class="volume-list" data-chapters-list>
              <ul class="ch-list single-chapters">
                <li class="ch-row"><a class="ch" href="https://www.mangaworld.me/manga/3294/nami-vs-kalifa/read/649af99e8e54383f7f49f1ff" title="Nami VS Kalifa Oneshot Scan ITA"><span class="ch-label"><span class="ch-name">Oneshot</span></span><span class="ch-date">27 Giugno 2023</span></a></li>
              </ul>
            </div>
            """.trimIndent(),
            "https://www.mangaworld.me/manga/3294/nami-vs-kalifa",
        )

        val chapter = details.chapters.single()
        assertEquals("1", chapter.numberText)
        assertEquals("Capitolo 1", chapter.displayLabel())
        assertEquals(
            "https://www.mangaworld.mx/manga/3294/nami-vs-kalifa/read/649af99e8e54383f7f49f1ff?style=list",
            chapter.url,
        )
    }

    @Test
    fun mangaWorldMangaDetails_dropsAOneshotNextToNumberedChapters() {
        val details = MangaWorldSource.parseMangaDetails(
            """
            <div class="volume-list" data-chapters-list>
              <ul class="ch-list single-chapters">
                <li class="ch-row"><a class="ch" href="https://www.mangaworld.me/manga/5/x/read/b"><span class="ch-label"><span class="ch-name">Oneshot</span></span></a></li>
                <li class="ch-row"><a class="ch" href="https://www.mangaworld.me/manga/5/x/read/a"><span class="ch-label"><span class="ch-name">Capitolo 1</span></span></a></li>
              </ul>
            </div>
            """.trimIndent(),
            "https://www.mangaworld.me/manga/5/x",
        )

        assertEquals("altrimenti ci sarebbero due capitoli 1", listOf("1"), details.chapters.map { it.numberText })
        assertTrue(details.chapters.single().url.contains("/read/a"))
    }

    @Test
    fun mangaWorldChapterPages_readsListReaderImages() {
        val pages = MangaWorldSource.parsePageImageUrls(
            """
            <img class="logo-for-dark" src="/assets/mw/img/logo-dark.svg" alt="MangaWorld">
            <img class="reader-page" src="https://cdn.mangaworld.me/chapters/series/chapter/1.jpg" alt="Pagina 1" decoding="async" data-reader-image>
            <img class="reader-page" src="https://cdn.mangaworld.me/chapters/series/chapter/2.png" alt="Pagina 2" loading="lazy" decoding="async" data-reader-image>
            """.trimIndent(),
            "https://www.mangaworld.mx/manga/2604/return-of-the-blossoming-blade/read/61b258ba55fbd201aaff53e9/1?style=list",
        )

        assertEquals(2, pages.size)
        assertTrue(pages.first().endsWith("1.jpg"))
        assertTrue(pages.last().endsWith("2.png"))
    }

    @Test
    fun sourceCatalog_resolvesMangaWorldUrlAndIdentityKey() {
        val resolved = MangaSourceCatalog.resolveSourceId(
            sourceId = null,
            url = "https://www.mangaworld.mx/manga/2604/return-of-the-blossoming-blade/read/61b258ba55fbd201aaff53e9/1?style=list",
        )
        val identityKey = MangaSourceCatalog.identityKey(
            sourceId = MangaSourceIds.MANGA_WORLD,
            mangaUrl = "https://www.mangaworld.mx/manga/2604/return-of-the-blossoming-blade",
        )

        assertEquals(MangaSourceIds.MANGA_WORLD, resolved)
        assertEquals("manga_world::https://www.mangaworld.mx/manga/2604", identityKey)
    }

    @Test
    fun hastaChapterApiUrl_convertsReaderUrlToApiUrl() {
        val apiUrl = HastaTeamSource.chapterApiUrl(
            "https://reader.hastateam.com/read/yotsuba/it/vol/1/ch/1/sub/5#1",
        )

        assertNotNull(apiUrl)
        assertEquals(
            "https://reader.hastateam.com/api/read/yotsuba/it/vol/1/ch/1/sub/5",
            apiUrl,
        )
    }

    @Test
    fun hastaFilterByTitle_supportsBlankAndSingleLetterQueries() {
        val results = listOf(
            MangaSearchResult(
                sourceId = MangaSourceIds.HASTA_TEAM,
                title = "Yotsuba&!",
                mangaUrl = "https://reader.hastateam.com/comics/yotsuba",
                coverUrl = null,
            ),
            MangaSearchResult(
                sourceId = MangaSourceIds.HASTA_TEAM,
                title = "Berserk",
                mangaUrl = "https://reader.hastateam.com/comics/berserk",
                coverUrl = null,
            ),
            MangaSearchResult(
                sourceId = MangaSourceIds.HASTA_TEAM,
                title = "Alive",
                mangaUrl = "https://reader.hastateam.com/comics/alive",
                coverUrl = null,
            ),
        )

        assertEquals(
            listOf("Alive", "Berserk", "Yotsuba&!"),
            HastaTeamSource.run {
                results
                    .filterByTitle("")
                    .sortedAlphabetically()
                    .map(MangaSearchResult::title)
            },
        )
        assertEquals(
            listOf("Berserk"),
            HastaTeamSource.run {
                results
                    .filterByTitle("k")
                    .sortedAlphabetically()
                    .map(MangaSearchResult::title)
            },
        )
    }

    @Test
    fun sourceCatalog_groupsSourcesByLanguage() {
        val ita = MangaSourceCatalog.descriptorsForScope(SearchScope.ITA).map { it.id }
        val eng = MangaSourceCatalog.descriptorsForScope(SearchScope.ENG).map { it.id }

        assertEquals(listOf(MangaSourceIds.HASTA_TEAM, MangaSourceIds.MANGA_WORLD), ita)
        assertEquals(
            listOf(
                MangaSourceIds.MANGAPILL,
                MangaSourceIds.VYMANGA,
                MangaSourceIds.ASURA_SCANS,
                MangaSourceIds.DEMONIC_SCANS,
                MangaSourceIds.TCB_SCANS,
                MangaSourceIds.WEEB_CENTRAL,
            ),
            eng,
        )
        // Ogni fonte appartiene a esattamente una lingua: ITA+ENG coprono tutto il catalogo.
        assertEquals(
            MangaSourceCatalog.descriptors.map { it.id }.toSet(),
            (ita + eng).toSet(),
        )
    }

    @Test
    fun sourceCatalog_scopeAllUsesFullCatalogAndRejectsLegacySource() {
        assertEquals(
            MangaSourceCatalog.descriptors,
            MangaSourceCatalog.descriptorsForScope(SearchScope.ALL),
        )
        assertThrows(IllegalArgumentException::class.java) {
            MangaSourceCatalog.descriptorsForScope(SearchScope.SOURCE)
        }
    }

    @Test
    fun sourceCatalog_languageOfResolvesAndFallsBack() {
        assertEquals(MangaSourceLanguage.ITA, MangaSourceCatalog.languageOf(MangaSourceIds.MANGA_WORLD))
        assertEquals(MangaSourceLanguage.ENG, MangaSourceCatalog.languageOf(MangaSourceIds.VYMANGA))
        // Id sconosciuto → lingua della fonte di default (Mangapill, ENG).
        assertEquals(MangaSourceLanguage.ENG, MangaSourceCatalog.languageOf("boh"))
    }

    @Test
    fun searchScope_forLanguageMapsBothLanguages() {
        assertEquals(SearchScope.ITA, SearchScope.forLanguage(MangaSourceLanguage.ITA))
        assertEquals(SearchScope.ENG, SearchScope.forLanguage(MangaSourceLanguage.ENG))
    }

    @Test
    fun interleaveBySource_alternatesSourcesPreservingEachOrder() {
        val combined = MangaSourceCatalog.interleaveBySource(
            listOf(
                listOf("a1", "a2", "a3", "a4"),
                listOf("b1"),
                listOf("c1", "c2"),
            ),
        )

        // 1° di ogni fonte, poi i 2°, ...: fonti mescolate, ordine interno intatto.
        assertEquals(listOf("a1", "b1", "c1", "a2", "c2", "a3", "a4"), combined)
    }

    @Test
    fun interleaveBySource_handlesEmptyInputs() {
        assertEquals(emptyList<String>(), MangaSourceCatalog.interleaveBySource<String>(emptyList()))
        assertEquals(
            listOf("a1", "a2"),
            MangaSourceCatalog.interleaveBySource(listOf(emptyList(), listOf("a1", "a2"))),
        )
    }

    @Test
    fun mangaWorldSearchResults_readsMinifiedUnquotedMarkupWithAltTitleMatch() {
        // Archivio MangaWorld minificato, con attributi senza virgolette, in risposta a
        // keyword="demon slayer": il server matcha il titolo inglese alternativo ma espone
        // quello canonico "Kimetsu no Yaiba".
        val results = MangaWorldSource.parseSearchResults(
            """
            <div class=archive-grid><article class="card archive-card"><a class=card-cover href=https://www.mangaworld.me/manga/716/kimetsu-no-yaiba title="Kimetsu no Yaiba"><img src=https://cdn.mangaworld.me/mangas/5f77ef0f640268083d44369e.jpg?178 alt="Kimetsu no Yaiba"></a><div class=card-body><h3 class=card-title><a href=https://www.mangaworld.me/manga/716/kimetsu-no-yaiba title="Kimetsu no Yaiba">Kimetsu no Yaiba</a></h3></div></article></div>
            """.trimIndent(),
        )

        assertEquals(1, results.size)
        assertEquals("Kimetsu no Yaiba", results.first().title)
        assertEquals("https://www.mangaworld.mx/manga/716", results.first().mangaUrl)
    }

    @Test
    fun mangaSource_exposesPublicChapterPageUrlApiForStreamingReader() {
        assertTrue(
            MangaSource::class.java.methods.any { method ->
                method.name == "fetchChapterPageImageUrls" &&
                    method.parameterTypes.toList() == listOf(String::class.java)
            },
        )
    }

    @Test
    fun vyMangaCanonicalSeriesUrl_normalizesChapterAndNetUrls() {
        val series = VyMangaSource.canonicalSeriesUrl(
            "https://vymanga.com/manga/kajiya-de-hajimeru-isekai-slow-life",
        )
        val chapter = VyMangaSource.canonicalSeriesUrl(
            "https://vymanga.com/manga/kajiya-de-hajimeru-isekai-slow-life/chapter-31.1",
        )
        val netMirror = VyMangaSource.canonicalSeriesUrl(
            "https://vymanga.net/manga/kajiya-de-hajimeru-isekai-slow-life",
        )

        assertEquals("https://vymanga.com/manga/kajiya-de-hajimeru-isekai-slow-life", series)
        assertEquals(series, chapter)
        assertEquals(series, netMirror)
    }

    @Test
    fun vyMangaSearchResults_mapsComicItems() {
        val results = VyMangaSource.parseSearchResults(
            """
            <div class="row book-list">
              <div class="col-lg-2 col-md-3 col-4">
                <div class="comic-item">
                  <a href="/manga/kajiya-de-hajimeru-isekai-slow-life">
                    <div class="comic-image">
                      <img class="image lozad" data-src="https://cdnxyz.xyz/web/cover/64366/thumbnail.png" src="/web/img/blank.gif" title="Kajiya de Hajimeru Isekai Slow Life" alt="Kajiya de Hajimeru Isekai Slow Life"/>
                      <span class="tray-item">Chapter 31 : Ch 31 1</span>
                    </div>
                    <div class="comic-title"> Kajiya de Hajimeru Isekai Slow Life </div>
                  </a>
                </div>
              </div>
            </div>
            """.trimIndent(),
            "https://vymanga.com/search?q=kajiya",
        )

        assertEquals(1, results.size)
        assertEquals(MangaSourceIds.VYMANGA, results.first().sourceId)
        assertEquals("Kajiya de Hajimeru Isekai Slow Life", results.first().title)
        assertEquals(
            "https://vymanga.com/manga/kajiya-de-hajimeru-isekai-slow-life",
            results.first().mangaUrl,
        )
        assertTrue(results.first().coverUrl!!.endsWith("thumbnail.png"))
    }

    @Test
    fun vyMangaSearchResults_mapsRedesignedCards() {
        // Markup reale di mangavyvy.com dopo il restyling (2026-12).
        val results = VyMangaSource.parseSearchResults(
            """
            <div class="row book-list">
              <div class="col-lg-2 col-md-3  col-4 ">
                <article class="comic-card tw:group">
                  <a href="/manga/one-piece-lqj66v1" class="tw:block">
                    <div class="tw:relative">
                      <img class=" v2-cover" src="https://pvzcdelcc.xyz/web/cover/55/thumbnail.png" data-loaded="true" title="One Piece" alt="One Piece">
                      <span class="v2-card-updated" title="Updated 1mo ago">1mo</span>
                    </div>
                    <h3 class="tw:mt-2">One Piece</h3>
                    <p class="tw:mt-0.5">Ch. 1199</p>
                  </a>
                </article>
              </div>
            </div>
            """.trimIndent(),
            "https://mangavyvy.com/search?q=one+piece",
        )

        val result = results.single()
        assertEquals("One Piece", result.title)
        assertEquals("https://vymanga.com/manga/one-piece-lqj66v1", result.mangaUrl)
        assertEquals("https://pvzcdelcc.xyz/web/cover/55/thumbnail.png", result.coverUrl)
    }

    @Test
    fun vyMangaMangaDetails_readsRedesignedPage() {
        val details = VyMangaSource.parseMangaDetails(
            """
            <html><head>
              <meta property="og:image" content="https://pvzcdelcc.xyz/og.png">
              <meta property="og:description" content="Read One Piece Chapter 1199 online free. Gol D. Roger, a man...">
            </head><body>
              <div class="v2-manga-hero">
                <img class="manga-cover-bg" src="https://pvzcdelcc.xyz/web/cover/55/bg.png">
                <img class="manga-cover-main tw:relative" src="https://pvzcdelcc.xyz/web/cover/55/thumbnail.png">
                <div class="v2-hero-head">
                  <h1 class="title tw:m-0">One Piece</h1>
                  <div>
                    <span><i class="fas fa-bookmark"></i> 6,735 followers</span>
                    <span><span class="tw:rounded-full">Ongoing</span></span>
                  </div>
                </div>
              </div>
              <div class="summary"><p class="title">Summary</p><div class="content"> Gol D. Roger, a man referred to as the "Pirate King". </div></div>
              <div class="div-chapter mt-5" id="v2-chapters"><div class="list-group v2-ch-list">
                <a class="list-group-item list-chapter" href="https://aovheroes.com/rds/br/rdsd?data=B" id="chapter-2"><span class="v2-ch-name"><b>Chapter 2</b>: May 5, 2020 </span> <span class="v2-ch-date">Nov 19, 2026</span></a>
                <a class="list-group-item list-chapter v2-ch-extra" href="https://aovheroes.com/rds/br/rdsd?data=A" id="chapter-1"><span class="v2-ch-name"><b>Chapter 1</b>: Romance Dawn </span> <span class="v2-ch-date">Dec 26, 2021</span></a>
              </div></div>
            </body></html>
            """.trimIndent(),
            "https://vymanga.com/manga/one-piece-lqj66v1",
        )

        assertEquals("One Piece", details.title)
        assertEquals("https://pvzcdelcc.xyz/web/cover/55/thumbnail.png", details.coverUrl)
        assertEquals(MangaPublicationStatus.ONGOING, details.status)
        assertEquals("Gol D. Roger, a man referred to as the \"Pirate King\".", details.description)
        assertEquals(listOf("1", "2"), details.chapters.map { it.numberText })
        // La data è quella della colonna, non quella che compare nel titolo del capitolo.
        assertEquals(
            java.time.LocalDate.of(2026, 11, 19).atStartOfDay(java.time.ZoneId.systemDefault())
                .toInstant().toEpochMilli(),
            details.chapters.last().publishedAtMillis,
        )
    }

    @Test
    fun vyMangaMangaDetails_sortsChaptersAscendingAndBuildsSyntheticUrls() {
        val details = VyMangaSource.parseMangaDetails(
            """
            <html><body>
              <h1 class="title">Kajiya de Hajimeru Isekai Slow Life</h1>
              <div class="img-manga"><img src="https://cdnxyz.xyz/web/cover/64366/thumbnail.png" title="Kajiya" alt="Kajiya"></div>
              <div class="div-chapter">
                <a class="btn btn-success w-100 btn-first-last" href="https://aovheroes.com/rds/br/rdsd?data=FIRST">First Chapter Chapter 1</a>
                <a class="list-group-item list-group-item-action list-chapter" id="chapter-2" href="https://aovheroes.com/rds/br/rdsd?data=BBB">Chapter 2 May 19, 2026</a>
                <a class="list-group-item list-group-item-action list-chapter" id="chapter-10" href="https://aovheroes.com/rds/br/rdsd?data=CCC">Chapter 10 Mar 01, 2026</a>
                <a class="list-group-item list-group-item-action list-chapter" id="chapter-1" href="https://aovheroes.com/rds/br/rdsd?data=DDD">Chapter 1 Jan 01, 2026</a>
              </div>
            </body></html>
            """.trimIndent(),
            "https://vymanga.com/manga/kajiya-de-hajimeru-isekai-slow-life",
        )

        assertEquals(MangaSourceIds.VYMANGA, details.sourceId)
        assertEquals("Kajiya de Hajimeru Isekai Slow Life", details.title)
        assertEquals("https://vymanga.com/manga/kajiya-de-hajimeru-isekai-slow-life", details.mangaUrl)
        // ordine numerico crescente (10 dopo 2), non lessicale; il bottone first-last è escluso
        assertEquals(listOf("1", "2", "10"), details.chapters.map { it.numberText })
        assertEquals(
            "https://vymanga.com/manga/kajiya-de-hajimeru-isekai-slow-life/chapter-1",
            details.chapters.first().url,
        )
        assertEquals(
            java.time.LocalDate.of(2026, 5, 19).atStartOfDay(java.time.ZoneId.systemDefault())
                .toInstant().toEpochMilli(),
            details.chapters.single { it.numberText == "2" }.publishedAtMillis,
        )
        assertTrue(details.coverUrl!!.contains("cdnxyz.xyz"))
    }

    @Test
    fun vyMangaExtractChapterToken_findsFreshTokenById() {
        val token = VyMangaSource.extractChapterToken(
            """
            <div class="div-chapter">
              <a class="list-chapter" id="chapter-2" href="https://aovheroes.com/rds/br/rdsd?data=BBB">Chapter 2</a>
              <a class="list-chapter" id="chapter-10" href="https://aovheroes.com/rds/br/rdsd?data=CCC">Chapter 10</a>
            </div>
            """.trimIndent(),
            "chapter-10",
        )

        assertEquals("https://aovheroes.com/rds/br/rdsd?data=CCC", token)
    }

    @Test
    fun vyMangaReaderImages_readsLozadDataSrcInOrderSkippingAdsAndPlaceholders() {
        val pages = VyMangaSource.parseReaderImageUrls(
            """
            <div id="content-reader">
              <div class="hview mb-2" data-page="0">
                <img class="d-block w-100 lozad" data-src="https://2.bp.blogspot.com/drive-storage/AAA=w700" src="https://2.bp.blogspot.com/drive-storage/AAA=w700" data-loaded="true">
              </div>
              <div id="ads_vertical_reader_1" class="ads_reader hview mb-2">
                <h5>Page of Ads</h5><div id="container-ads"></div>
              </div>
              <div class="hview mb-2" data-page="1">
                <img class="d-block w-100 lozad" data-src="https://2.bp.blogspot.com/drive-storage/BBB=w700" src="https://vymanga.net/web/img/loading.gif">
              </div>
            </div>
            """.trimIndent(),
        )

        assertEquals(2, pages.size)
        assertTrue(pages.first().endsWith("AAA=w700"))
        assertTrue(pages.last().endsWith("BBB=w700"))
        assertTrue(pages.none { it.contains("loading.gif") })
    }

    @Test
    fun sourceCatalog_resolvesVyMangaUrlAndIdentityKey() {
        val resolved = MangaSourceCatalog.resolveSourceId(
            sourceId = null,
            url = "https://vymanga.com/manga/kajiya-de-hajimeru-isekai-slow-life/chapter-10",
        )
        val identityKey = MangaSourceCatalog.identityKey(
            sourceId = MangaSourceIds.VYMANGA,
            mangaUrl = "https://vymanga.com/manga/kajiya-de-hajimeru-isekai-slow-life/chapter-10",
        )

        assertEquals(MangaSourceIds.VYMANGA, resolved)
        assertEquals(
            "vymanga::https://vymanga.com/manga/kajiya-de-hajimeru-isekai-slow-life",
            identityKey,
        )
    }

    @Test
    fun mangapillMangaDetails_readsDescriptionFromOgMeta() {
        val details = MangapillSource.parseMangaDetails(
            """
            <html><head>
              <meta property="og:description" content="Gatsu, il Guerriero Nero, cerca vendetta.">
            </head><body>
              <h1>Berserk</h1>
              <div id="chapters">
                <a href="/chapters/12345-1/berserk-chapter-1" title="Chapter 1">Chapter 1</a>
              </div>
            </body></html>
            """.trimIndent(),
            "https://mangapill.com/manga/12345/berserk",
        )

        assertEquals("Gatsu, il Guerriero Nero, cerca vendetta.", details.description)
    }

    @Test
    fun hastaMangaDetails_readsDescriptionFromJson() {
        val details = HastaTeamSource.parseMangaDetails(
            """
            {
              "comic": {
                "title": "Yotsuba&!",
                "url": "/comics/yotsuba",
                "description": "Le giornate di Yotsuba.",
                "chapters": [
                  { "chapter": 1, "subchapter": null, "url": "/read/yotsuba/it/vol/1/ch/1", "slug_lang_vol_ch_sub": "it-1-1-N" }
                ]
              }
            }
            """.trimIndent(),
        )

        assertEquals("Le giornate di Yotsuba.", details.description)
    }

    @Test
    fun vyMangaMangaDetails_readsChapterDateFromRightAlignedParagraph() {
        // Markup reale di mangavyvy.com (2026-09): numero e data in due <p> dentro l'anchor.
        val details = VyMangaSource.parseMangaDetails(
            """
            <html><body>
              <h1 class="title">Kajiya</h1>
              <div class="div-chapter">
                <a class="list-chapter" id="chapter-1" href="https://aovheroes.com/rds/br/rdsd?data=X">
                  <p>Chapter 1</p><p class="text-right font-italic small">Sep 11, 2026</p>
                </a>
              </div>
            </body></html>
            """.trimIndent(),
            "https://vymanga.com/manga/kajiya",
        )

        assertEquals(
            java.time.LocalDate.of(2026, 9, 11).atStartOfDay(java.time.ZoneId.systemDefault())
                .toInstant().toEpochMilli(),
            details.chapters.single().publishedAtMillis,
        )
    }

    @Test
    fun vyMangaMangaDetails_readsStatusFromPreTitleSpans() {
        // Markup reale di VyManga: etichetta, ":" e valore in tre <span> distinti.
        val details = VyMangaSource.parseMangaDetails(
            """
            <html><body>
              <h1 class="title">Kajiya</h1>
              <p><span class="pre-title">Status</span><span class="space">:</span><span class="text-ongoing">Ongoing</span></p>
              <div class="div-chapter">
                <a class="list-chapter" id="chapter-1" href="https://aovheroes.com/rds/br/rdsd?data=X">Chapter 1</a>
              </div>
            </body></html>
            """.trimIndent(),
            "https://vymanga.com/manga/kajiya",
        )

        assertEquals(MangaPublicationStatus.ONGOING, details.status)
    }

    @Test
    fun vyMangaMangaDetails_readsDescriptionFromOgMeta() {
        val details = VyMangaSource.parseMangaDetails(
            """
            <html><head>
              <meta property="og:description" content="Un fabbro inizia una slow life in un altro mondo.">
            </head><body>
              <h1 class="title">Kajiya</h1>
              <div class="div-chapter">
                <a class="list-chapter" id="chapter-1" href="https://aovheroes.com/rds/br/rdsd?data=X">Chapter 1</a>
              </div>
            </body></html>
            """.trimIndent(),
            "https://vymanga.com/manga/kajiya",
        )

        assertEquals("Un fabbro inizia una slow life in un altro mondo.", details.description)
    }

    @Test
    fun parseDescription_prefersSpecificSelectorThenOgFallback() {
        val withSelector = org.jsoup.Jsoup.parse(
            """<div class="syn">Trama specifica</div><meta property="og:description" content="OG">""",
        )
        assertEquals("Trama specifica", parseDescription(withSelector, ".syn"))

        val ogOnly = org.jsoup.Jsoup.parse("""<meta property="og:description" content="Solo OG">""")
        assertEquals("Solo OG", parseDescription(ogOnly, ".syn"))

        assertNull(parseDescription(org.jsoup.Jsoup.parse("<div>niente meta</div>")))
    }

    @Test
    fun vyMangaToHighResUrl_upgradesBloggerSizeSuffix() {
        assertEquals(
            "https://2.bp.blogspot.com/drive-storage/AAA=s0",
            VyMangaSource.toHighResUrl("https://2.bp.blogspot.com/drive-storage/AAA=w700"),
        )
        // suffisso composito (larghezza+altezza) → originale
        assertEquals(
            "https://2.bp.blogspot.com/drive-storage/BBB=s0",
            VyMangaSource.toHighResUrl("https://2.bp.blogspot.com/drive-storage/BBB=w700-h1000"),
        )
        // nessun suffisso di resize → invariato
        val noSuffix = "https://2.bp.blogspot.com/drive-storage/CCC"
        assertEquals(noSuffix, VyMangaSource.toHighResUrl(noSuffix))
    }

    // --- Asura Scans (API JSON) ---

    @Test
    fun asuraCanonicalSeriesUrl_stripsHashAndNormalizesChapterUrl() {
        val series = AsuraScansSource.canonicalSeriesUrl(
            "https://asurascans.com/comics/chronicles-of-the-demon-faction-f886a8af",
        )
        val chapter = AsuraScansSource.canonicalSeriesUrl(
            "https://asurascans.com/comics/chronicles-of-the-demon-faction-f886a8af/chapter/12",
        )

        assertEquals("https://asurascans.com/comics/chronicles-of-the-demon-faction", series)
        assertEquals(series, chapter)
    }

    @Test
    fun asuraSearchResponse_mapsDataToCleanSeriesUrls() {
        val results = AsuraScansSource.parseSearchResponse(
            """
            {"data":[
              {"slug":"reborn-as-the-heavenly-demon","title":"Reborn As The Heavenly Demon","cover":"https://cdn.asurascans.com/asura-images/covers/reborn-as-the-heavenly-demon.aec242.webp","status":"ongoing","public_url":"/comics/reborn-as-the-heavenly-demon-f886a8af"}
            ]}
            """.trimIndent(),
        )

        assertEquals(1, results.size)
        assertEquals(MangaSourceIds.ASURA_SCANS, results.first().sourceId)
        assertEquals("Reborn As The Heavenly Demon", results.first().title)
        assertEquals("https://asurascans.com/comics/reborn-as-the-heavenly-demon", results.first().mangaUrl)
        assertTrue(results.first().coverUrl!!.endsWith("reborn-as-the-heavenly-demon.aec242.webp"))
    }

    @Test
    fun asuraMangaDetails_sortsChaptersExcludesPremiumAndCleansDescription() {
        val details = AsuraScansSource.parseMangaDetails(
            """
            {"series":{"slug":"chronicles-of-the-demon-faction","title":"Chronicles of the Demon Faction","description":"<p>Chun Hajin.</p><p>Reincarnated.</p>","cover":"https://cdn.asurascans.com/asura-images/covers/chronicles-of-the-demon-faction.d4dcb8.webp","status":"ongoing"}}
            """.trimIndent(),
            """
            {"data":[
              {"number":3,"slug":"chapter-3","is_premium":true},
              {"number":2,"slug":"chapter-2","is_premium":false},
              {"number":10,"slug":"chapter-10","is_premium":false},
              {"number":1,"slug":"chapter-1","is_premium":false}
            ]}
            """.trimIndent(),
            "https://asurascans.com/comics/chronicles-of-the-demon-faction-f886a8af",
        )

        assertEquals(MangaSourceIds.ASURA_SCANS, details.sourceId)
        assertEquals("Chronicles of the Demon Faction", details.title)
        assertEquals("https://asurascans.com/comics/chronicles-of-the-demon-faction", details.mangaUrl)
        // premium (3) escluso, ordine numerico crescente (10 dopo 2)
        assertEquals(listOf("1", "2", "10"), details.chapters.map { it.numberText })
        assertEquals(
            "https://asurascans.com/comics/chronicles-of-the-demon-faction/chapter/1",
            details.chapters.first().url,
        )
        assertEquals(MangaPublicationStatus.ONGOING, details.status)
        // Tag HTML rimossi dalla descrizione.
        val description = details.description.orEmpty()
        assertTrue(description.contains("Chun Hajin"))
        assertFalse(description.contains("<p>"))
    }

    @Test
    fun asuraChapterPages_readsPagesInOrder() {
        val pages = AsuraScansSource.parsePageImageUrls(
            """
            {"data":{"is_locked":false,"chapter":{"number":1,"pages":[
              {"url":"https://cdn.asurascans.com/asura-images/chapters/x/1/001.webp?v=1","width":1200,"height":800},
              {"url":"https://cdn.asurascans.com/asura-images/chapters/x/1/002.webp?v=1","width":800,"height":1200}
            ]}}}
            """.trimIndent(),
        )

        assertEquals(2, pages.size)
        assertTrue(pages.first().endsWith("001.webp?v=1"))
        assertTrue(pages.last().endsWith("002.webp?v=1"))
    }

    @Test
    fun asuraChapterPages_throwsWhenLocked() {
        assertThrows(IllegalStateException::class.java) {
            AsuraScansSource.parsePageImageUrls(
                """{"data":{"is_locked":true,"chapter":{"pages":[]}}}""",
            )
        }
    }

    @Test
    fun sourceCatalog_resolvesAsuraUrlAndIdentityKey() {
        val resolved = MangaSourceCatalog.resolveSourceId(
            sourceId = null,
            url = "https://asurascans.com/comics/chronicles-of-the-demon-faction-f886a8af/chapter/12",
        )
        val identityKey = MangaSourceCatalog.identityKey(
            sourceId = MangaSourceIds.ASURA_SCANS,
            mangaUrl = "https://asurascans.com/comics/chronicles-of-the-demon-faction-f886a8af/chapter/12",
        )

        assertEquals(MangaSourceIds.ASURA_SCANS, resolved)
        assertEquals(
            "asura_scans::https://asurascans.com/comics/chronicles-of-the-demon-faction",
            identityKey,
        )
    }

    // --- DemonicScans (scraping HTML) ---

    @Test
    fun demonicCanonicalSeriesUrl_normalizesMangaAndReaderUrls() {
        val series = DemonicScansSource.canonicalSeriesUrl("https://demonicscans.org/manga/Solo-Leveling")
        val reader = DemonicScansSource.canonicalSeriesUrl(
            "https://demonicscans.org/title/Solo-Leveling/chapter/100/1",
        )

        assertEquals("https://demonicscans.org/manga/Solo-Leveling", series)
        assertEquals(series, reader)
    }

    @Test
    fun demonicSearchResults_mapsAnchorsWithThumbAndTitle() {
        val results = DemonicScansSource.parseSearchResults(
            """
            <a href="/manga/Solo-Leveling">
              <li class="flex flex-row">
                <img src="https://readermc.org/images/thumbnails/Solo-Leveling.webp" class="search-thumb">
                <div class="flex flex-col seach-right justify-space-between">
                  <div>Solo Leveling</div>
                  <div style="font-size:12px">Completed</div>
                </div>
              </li>
            </a>
            """.trimIndent(),
            "https://demonicscans.org/search.php?manga=solo",
        )

        assertEquals(1, results.size)
        assertEquals(MangaSourceIds.DEMONIC_SCANS, results.first().sourceId)
        assertEquals("Solo Leveling", results.first().title)
        assertEquals("https://demonicscans.org/manga/Solo-Leveling", results.first().mangaUrl)
        assertTrue(results.first().coverUrl!!.contains("readermc.org"))
    }

    @Test
    fun demonicMangaDetails_buildsReaderUrlsSortedAndDedupsFirstChapter() {
        val details = DemonicScansSource.parseMangaDetails(
            """
            <html><head>
              <meta property="og:image" content="https://readermc.org/images/thumbnails/Solo-Leveling.webp">
            </head><body>
              <h1>Solo Leveling</h1>
              <ul>
                <li style="width:150px;color:#b2b2b2;">Status</li>
                <li>Completed</li>
              </ul>
              <div class="white-font">10 anni fa si aprirono i Gate.</div>
              <a href="/chaptered.php?manga=6&chapter=0">Read First Chapter</a>
              <div id="chapters-list">
                <a href="/chaptered.php?manga=6&chapter=2">Chapter 2</a>
                <a href="/chaptered.php?manga=6&chapter=10">Chapter 10</a>
                <a href="/chaptered.php?manga=6&chapter=1">Chapter 1</a>
                <a href="/chaptered.php?manga=6&chapter=0">Chapter 0</a>
              </div>
            </body></html>
            """.trimIndent(),
            "https://demonicscans.org/manga/Solo-Leveling",
        )

        assertEquals(MangaSourceIds.DEMONIC_SCANS, details.sourceId)
        assertEquals("Solo Leveling", details.title)
        assertEquals("https://demonicscans.org/manga/Solo-Leveling", details.mangaUrl)
        // Ordine numerico crescente; capitolo 0 deduplicato (bottone + lista).
        assertEquals(listOf("0", "1", "2", "10"), details.chapters.map { it.numberText })
        assertEquals(
            "https://demonicscans.org/title/Solo-Leveling/chapter/0/1",
            details.chapters.first().url,
        )
        assertEquals(MangaPublicationStatus.COMPLETED, details.status)
        assertTrue(details.description!!.contains("Gate"))
    }

    @Test
    fun demonicBackupImageUrl_swapsOnlyTheDemoniclibsHost() {
        assertEquals(
            "https://cdn.librarydm.com/Solo-Leveling/1/1.jpg",
            DemonicScansSource.backupImageUrl("https://cdn.demoniclibs.com/Solo-Leveling/1/1.jpg"),
        )
        assertNull(DemonicScansSource.backupImageUrl("https://mangareadon.org/Solo-Leveling/1/1.jpg"))
    }

    @Test
    fun demonicReaderImages_keepsContentPagesInOrderSkippingAds() {
        val pages = DemonicScansSource.parseReaderImageUrls(
            """
            <div id="chapter-container">
              <img class="imgholder" src="/img/free_ads.jpg">
              <img class="imgholder" src="https://mangareadon.org/Solo-Leveling/1/1.jpg">
              <img class="imgholder" src="https://mangareadon.org/Solo-Leveling/1/2.jpg">
            </div>
            """.trimIndent(),
        )

        assertEquals(2, pages.size)
        assertTrue(pages.first().endsWith("1.jpg"))
        assertTrue(pages.last().endsWith("2.jpg"))
        assertTrue(pages.none { it.contains("free_ads") })
    }

    @Test
    fun sourceCatalog_resolvesDemonicUrlAndIdentityKey() {
        val resolved = MangaSourceCatalog.resolveSourceId(
            sourceId = null,
            url = "https://demonicscans.org/title/Solo-Leveling/chapter/100/1",
        )
        val identityKey = MangaSourceCatalog.identityKey(
            sourceId = MangaSourceIds.DEMONIC_SCANS,
            mangaUrl = "https://demonicscans.org/title/Solo-Leveling/chapter/100/1",
        )

        assertEquals(MangaSourceIds.DEMONIC_SCANS, resolved)
        assertEquals("demonic_scans::https://demonicscans.org/manga/Solo-Leveling", identityKey)
    }

    // --- TCB Scans (scraping HTML, catalogo senza ricerca, URL capitolo sintetico) ---

    @Test
    fun tcbCanonicalSeriesUrl_normalizesSeriesAndSyntheticChapterUrls() {
        val series = TcbScansSource.canonicalSeriesUrl("https://tcbonepiecechapters.com/mangas/5/one-piece")
        val synthetic = TcbScansSource.canonicalSeriesUrl(
            "https://tcbonepiecechapters.com/mangas/5/one-piece/chapters/7995/one-piece-chapter-1188",
        )

        assertEquals("https://tcbonepiecechapters.com/mangas/5/one-piece", series)
        assertEquals(series, synthetic)
        // Un URL capitolo "reale" del sito non incorpora l'id/slug della serie: non è
        // normalizzabile senza rete, quindi canonicalSeriesUrl lo rifiuta correttamente.
        assertNull(
            TcbScansSource.canonicalSeriesUrl(
                "https://tcbonepiecechapters.com/chapters/7995/one-piece-chapter-1188",
            ),
        )
    }

    @Test
    fun tcbParseChapterRef_extractsSeriesAndChapterFromSyntheticUrl() {
        val ref = TcbScansSource.parseChapterRef(
            "https://tcbonepiecechapters.com/mangas/5/one-piece/chapters/7995/one-piece-chapter-1188",
        )

        assertNotNull(ref)
        assertEquals("5", ref!!.seriesId)
        assertEquals("one-piece", ref.seriesSlug)
        assertEquals("7995", ref.chapterId)
        assertEquals("one-piece-chapter-1188", ref.chapterSlug)
    }

    @Test
    fun tcbCatalog_mergesThumbnailAndTitleAnchorsIgnoringLayoutClasses() {
        // La seconda scheda è volutamente priva delle classi Tailwind del layout (`items-center`,
        // `font-bold`): l'accoppiamento thumbnail/titolo deve reggersi solo sull'href condiviso.
        val results = TcbScansSource.parseCatalog(
            """
            <a href="/"><img src="/files/h-logo.png"></a>
            <div class="flex flex-col items-center md:flex-row md:items-start">
                <div class="relative h-24 w-24">
                    <a href="/mangas/5/one-piece">
                        <img src="https://cdn.onepiecechapters.com/file/CDN-M-A-N/one-piece.png" class="w-24 h-24 rounded-lg">
                    </a>
                </div>
                <div class="flex-auto sm:ml-5">
                    <a class="mb-3 text-white text-lg font-bold" href="/mangas/5/one-piece">One Piece</a>
                </div>
            </div>
            <div>
                <a href="/mangas/4/jujutsu-kaisen"><img src="https://altro-cdn.example/jjk.png"></a>
                <a href="/mangas/4/jujutsu-kaisen">Jujutsu Kaisen</a>
            </div>
            """.trimIndent(),
            "https://tcbonepiecechapters.com/projects",
        )

        assertEquals(2, results.size)
        val onePiece = results.first { it.title == "One Piece" }
        assertEquals("https://tcbonepiecechapters.com/mangas/5/one-piece", onePiece.mangaUrl)
        assertTrue(onePiece.coverUrl!!.endsWith("one-piece.png"))

        assertEquals(
            listOf("Jujutsu Kaisen", "One Piece"),
            TcbScansSource.run { results.filterByTitle("").sortedAlphabetically().map { it.title } },
        )
        assertEquals(
            listOf("One Piece"),
            TcbScansSource.run { results.filterByTitle("piece").sortedAlphabetically().map { it.title } },
        )
    }

    @Test
    fun tcbMangaDetails_buildsSyntheticChapterUrlsSortedAscending() {
        val details = TcbScansSource.parseMangaDetails(
            """
            <html><body>
              <a href="/"><img src="/files/h-logo.png"></a>
              <h1 class="my-3 font-bold text-3xl">One Piece </h1>
              <img src="https://cdn.onepiecechapters.com/file/CDN-M-A-N/one-piece-cover.png" alt="One Piece" height="325">
              <a href="/chapters/7995/one-piece-chapter-1188" class="block border p-3 rounded">
                <div class="text-lg font-bold">One Piece  Chapter 1188</div>
                <div class="text-gray-500">Wailing Void</div>
              </a>
              <a href="/chapters/1/one-piece-chapter-1" class="block border p-3 rounded">
                <div class="text-lg font-bold">One Piece  Chapter 1</div>
                <div class="text-gray-500">Romance Dawn</div>
              </a>
              <a href="/chapters/50/one-piece-chapter-10" class="block border p-3 rounded">
                <div class="text-lg font-bold">One Piece  Chapter 10</div>
                <div class="text-gray-500">Ope Ope</div>
              </a>
            </body></html>
            """.trimIndent(),
            "https://tcbonepiecechapters.com/mangas/5/one-piece",
        )

        assertEquals(MangaSourceIds.TCB_SCANS, details.sourceId)
        assertEquals("One Piece", details.title)
        assertEquals("https://tcbonepiecechapters.com/mangas/5/one-piece", details.mangaUrl)
        assertTrue(details.coverUrl!!.endsWith("one-piece-cover.png"))
        // Ordine numerico crescente, non l'ordine "più recente prima" della pagina.
        assertEquals(listOf("1", "10", "1188"), details.chapters.map { it.numberText })
        assertEquals(
            "https://tcbonepiecechapters.com/mangas/5/one-piece/chapters/7995/one-piece-chapter-1188",
            details.chapters.last().url,
        )
    }

    @Test
    fun tcbPageImageUrls_extractsFixedRatioImagesInOrder() {
        val pages = TcbScansSource.parsePageImageUrls(
            """
            <div class="reader">
              <img class="fixed-ratio-content" src="https://cdn.onepiecechapters.com/file/CDN-M-A-N/op_1188_void_001.png">
              <img class="fixed-ratio-content" src="https://cdn.onepiecechapters.com/file/CDN-M-A-N/op_1188_void_002.png">
            </div>
            """.trimIndent(),
        )

        assertEquals(
            listOf(
                "https://cdn.onepiecechapters.com/file/CDN-M-A-N/op_1188_void_001.png",
                "https://cdn.onepiecechapters.com/file/CDN-M-A-N/op_1188_void_002.png",
            ),
            pages,
        )
    }

    @Test
    fun sourceCatalog_resolvesTcbSyntheticChapterUrlAndIdentityKey() {
        val syntheticChapterUrl =
            "https://tcbonepiecechapters.com/mangas/5/one-piece/chapters/7995/one-piece-chapter-1188"
        val resolved = MangaSourceCatalog.resolveSourceId(sourceId = null, url = syntheticChapterUrl)
        val identityKey = MangaSourceCatalog.identityKey(
            sourceId = MangaSourceIds.TCB_SCANS,
            mangaUrl = syntheticChapterUrl,
        )

        assertEquals(MangaSourceIds.TCB_SCANS, resolved)
        assertEquals("tcb_scans::https://tcbonepiecechapters.com/mangas/5/one-piece", identityKey)
    }

    // --- Weeb Central (HTML htmx, lista capitoli completa a parte, URL capitolo sintetico) ---

    @Test
    fun weebCentralCanonicalSeriesUrl_usesOnlyTheSeriesIdAndReadsSyntheticChapterUrls() {
        val withSlug = WeebCentralSource.canonicalSeriesUrl(
            "https://weebcentral.com/series/01J76XYD7E91K8QP6CY0Y53900/Blue-Lock",
        )
        val synthetic = WeebCentralSource.canonicalSeriesUrl(
            "https://weebcentral.com/series/01J76XYD7E91K8QP6CY0Y53900/chapters/01J76XZ2SJ0NRW2KYE07NRP41E",
        )

        // Lo slug è cosmetico (il sito risponde anche senza): l'identità è il solo ULID.
        assertEquals("https://weebcentral.com/series/01J76XYD7E91K8QP6CY0Y53900", withSlug)
        assertEquals(withSlug, synthetic)
        // Il vero URL del reader non incorpora la serie: non normalizzabile senza rete.
        assertNull(WeebCentralSource.canonicalSeriesUrl("https://weebcentral.com/chapters/01J76XZ2SJ0NRW2KYE07NRP41E"))
    }

    @Test
    fun weebCentralChapterIdFromUrl_acceptsSyntheticAndRealReaderUrls() {
        assertEquals(
            "01J76XZ2SJ0NRW2KYE07NRP41E",
            WeebCentralSource.chapterIdFromUrl(
                "https://weebcentral.com/series/01J76XYD7E91K8QP6CY0Y53900/chapters/01J76XZ2SJ0NRW2KYE07NRP41E",
            ),
        )
        assertEquals(
            "01J76XZ2SJ0NRW2KYE07NRP41E",
            WeebCentralSource.chapterIdFromUrl("https://weebcentral.com/chapters/01J76XZ2SJ0NRW2KYE07NRP41E"),
        )
        assertNull(WeebCentralSource.chapterIdFromUrl("https://weebcentral.com/series/01J76XYD7E91K8QP6CY0Y53900"))
    }

    @Test
    fun weebCentralSearchUrl_filtersAdultContentOnlyWhenRequested() {
        assertTrue("adult=Any" in WeebCentralSource.searchUrl("blue lock", hideAdult = false))
        assertTrue("adult=False" in WeebCentralSource.searchUrl("blue lock", hideAdult = true))
    }

    @Test
    fun weebCentralSearchResults_mergesRepeatedAnchorsPerSeries() {
        val results = WeebCentralSource.parseSearchResults(
            """
            <article class="bg-base-300 flex gap-4 p-4">
              <section class="w-full lg:w-[25%]">
                <a href="https://weebcentral.com/series/01J76XYD7E91K8QP6CY0Y53900/Blue-Lock">
                  <article class="hidden lg:block"><picture>
                    <source srcset="https://temp.compsci88.com/cover/normal/01J76XYD7E91K8QP6CY0Y53900.webp">
                    <img src="https://temp.compsci88.com/cover/fallback/01J76XYD7E91K8QP6CY0Y53900.jpg" alt="Blue Lock cover">
                  </picture></article>
                  <article class="lg:hidden relative">
                    <div class="absolute">Official</div>
                    <div class="text-ellipsis truncate text-white">Blue Lock</div>
                  </article>
                </a>
              </section>
              <section class="hidden lg:block">
                <a href="https://weebcentral.com/series/01J76XYD7E91K8QP6CY0Y53900/Blue-Lock" class="line-clamp-1 link">Blue Lock</a>
                <a href="https://weebcentral.com/search?author=Kaneshiro" class="link">Kaneshiro</a>
              </section>
            </article>
            <article class="bg-base-300 flex gap-4 p-4">
              <section>
                <a href="https://weebcentral.com/series/01J76XYEBHMR3FXKZ9X7RNTS7P/Blue-Lock-Episode-Nagi">
                  <img src="https://temp.compsci88.com/cover/fallback/01J76XYEBHMR3FXKZ9X7RNTS7P.jpg" alt="Blue Lock: Episode Nagi cover">
                </a>
              </section>
            </article>
            """.trimIndent(),
            "https://weebcentral.com/search/data",
        )

        assertEquals(2, results.size)
        assertEquals(MangaSourceIds.WEEB_CENTRAL, results.first().sourceId)
        assertEquals("Blue Lock", results[0].title)
        assertEquals("https://weebcentral.com/series/01J76XYD7E91K8QP6CY0Y53900", results[0].mangaUrl)
        assertEquals(
            "https://temp.compsci88.com/cover/fallback/01J76XYD7E91K8QP6CY0Y53900.jpg",
            results[0].coverUrl,
        )
        // Senza div titolo si ripiega sull'alt della copertina, senza il suffisso " cover".
        assertEquals("Blue Lock: Episode Nagi", results[1].title)
    }

    @Test
    fun weebCentralMangaDetails_readsFullChapterListSortedAscendingWithDates() {
        val details = WeebCentralSource.parseMangaDetails(
            seriesHtml = """
                <html><head>
                  <meta property="og:title" content="Blue Lock | Weeb Central">
                  <meta property="og:image" content="https://temp.compsci88.com/cover/fallback/01J76XYD7E91K8QP6CY0Y53900.jpg">
                </head><body>
                  <h1 class="hidden md:block text-2xl font-bold">Blue Lock</h1>
                  <ul>
                    <li><strong>Status: </strong><a href="https://weebcentral.com/search?included_status=Ongoing">Ongoing</a></li>
                    <li><strong>Description</strong><p class="whitespace-pre-wrap break-words">After a disastrous defeat...</p></li>
                  </ul>
                </body></html>
            """.trimIndent(),
            chapterListHtml = """
                <div class="flex items-center">
                  <a href="/chapters/01M380NP1Y90FXGN4WHQA02S4H" class="hover:bg-base-300 flex-1 flex items-center p-2">
                    <span class="me-2"><img src="/static/images/chapter-badge.svg" alt=""></span>
                    <span class="grow flex items-center gap-2">
                      <span class="">Chapter 362</span>
                      <span class="flex gap-1 items-center link-info"><span class="hidden md:inline">Last Read</span></span>
                    </span>
                    <time class="text-datetime opacity-50" datetime="2026-09-23T20:52:46.782Z">2026-09-23T20:52:46.782880Z</time>
                  </a>
                </div>
                <div class="flex items-center">
                  <a href="/chapters/01J76XZ2SJ0NRW2KYE07NRP41G" class="hover:bg-base-300 flex-1 flex items-center p-2">
                    <span class="grow flex items-center gap-2"><span class="">Chapter 10.5</span></span>
                    <time datetime="2020-01-02T00:00:00.000Z">2020-01-02</time>
                  </a>
                </div>
                <div class="flex items-center">
                  <a href="/chapters/01J76XZ2SJ0NRW2KYE07NRP41E" class="hover:bg-base-300 flex-1 flex items-center p-2">
                    <span class="grow flex items-center gap-2"><span class="">Chapter 1</span></span>
                    <time datetime="2018-08-01T00:00:00.000Z">2018-08-01</time>
                  </a>
                </div>
            """.trimIndent(),
            mangaUrl = "https://weebcentral.com/series/01J76XYD7E91K8QP6CY0Y53900/Blue-Lock",
        )

        assertEquals(MangaSourceIds.WEEB_CENTRAL, details.sourceId)
        assertEquals("Blue Lock", details.title)
        assertEquals("https://weebcentral.com/series/01J76XYD7E91K8QP6CY0Y53900", details.mangaUrl)
        assertEquals(
            "https://temp.compsci88.com/cover/fallback/01J76XYD7E91K8QP6CY0Y53900.jpg",
            details.coverUrl,
        )
        assertEquals("After a disastrous defeat...", details.description)
        assertEquals(MangaPublicationStatus.ONGOING, details.status)
        // Ordine numerico crescente, non l'ordine "più recente prima" del sito.
        assertEquals(listOf("1", "10.5", "362"), details.chapters.map { it.numberText })
        assertEquals(
            "https://weebcentral.com/series/01J76XYD7E91K8QP6CY0Y53900/chapters/01J76XZ2SJ0NRW2KYE07NRP41E",
            details.chapters.first().url,
        )
        assertEquals(1790196766782L, details.chapters.last().publishedAtMillis)
        assertTrue(details.chapters.all { it.labelPrefix == "Capitolo" && it.variantTag == null })
    }

    @Test
    fun weebCentralChapterList_givesVariantTagToNonChapterEntriesSharingANumber() {
        val chapters = WeebCentralSource.parseChapterList(
            """
            <a href="/chapters/01J76XZ2SJ0NRW2KYE07NRP41A"><span class="grow"><span class="">Volume 1</span></span></a>
            <a href="/chapters/01J76XZ2SJ0NRW2KYE07NRP41B"><span class="grow"><span class="">Chapter 1</span></span></a>
            """.trimIndent(),
            "https://weebcentral.com/series/01J76XYD7E91K8QP6CY0Y53900",
        )

        assertEquals(2, chapters.size)
        assertEquals("Capitolo", chapters[0].labelPrefix)
        assertNull(chapters[0].variantTag)
        assertEquals("Volume", chapters[1].labelPrefix)
        assertEquals("Volume", chapters[1].variantTag)
        // Nomi file distinti: nessuno dei due sovrascrive l'altro.
        assertFalse(
            DownloadStorage.buildChapterFileName(chapters[0]) == DownloadStorage.buildChapterFileName(chapters[1]),
        )
    }

    @Test
    fun weebCentralPageImageUrls_extractsChapterImagesInOrder() {
        val pages = WeebCentralSource.parsePageImageUrls(
            """
            <section id="chapter-images" class="w-full flex-1 flex flex-col pb-4">
              <img src="https://hot.planeptune.us/manga/Blue-Lock/0001-001.png" class="max-w-full h-auto mx-auto" alt="Page 1"
                   onerror="this.onerror=null; this.src='/static/images/broken_image.jpg'" />
              <img src="https://hot.planeptune.us/manga/Blue-Lock/0001-002.png" class="max-w-full h-auto mx-auto" alt="Page 2" />
            </section>
            """.trimIndent(),
        )

        assertEquals(
            listOf(
                "https://hot.planeptune.us/manga/Blue-Lock/0001-001.png",
                "https://hot.planeptune.us/manga/Blue-Lock/0001-002.png",
            ),
            pages,
        )
    }

    @Test
    fun sourceCatalog_resolvesWeebCentralSyntheticChapterUrlAndIdentityKey() {
        val syntheticChapterUrl =
            "https://weebcentral.com/series/01J76XYD7E91K8QP6CY0Y53900/chapters/01J76XZ2SJ0NRW2KYE07NRP41E"
        val resolved = MangaSourceCatalog.resolveSourceId(sourceId = null, url = syntheticChapterUrl)
        val identityKey = MangaSourceCatalog.identityKey(
            sourceId = MangaSourceIds.WEEB_CENTRAL,
            mangaUrl = "https://weebcentral.com/series/01J76XYD7E91K8QP6CY0Y53900/Blue-Lock",
        )

        assertEquals(MangaSourceIds.WEEB_CENTRAL, resolved)
        assertEquals("weeb_central::https://weebcentral.com/series/01J76XYD7E91K8QP6CY0Y53900", identityKey)
    }

    // --- Filtro adulti: segnale per fonte (verificato sui siti il 2026-09-25) ---

    @Test
    fun mangapillSearchResults_flagsEcchiFromGenreChipsInTheCard() {
        val results = MangapillSource.parseSearchResults(
            """
            <div class="my-3 grid justify-end gap-3 grid-cols-2">
              <div>
                <a href="/manga/4494/to-love-ru" class="relative block">
                  <figure class="w-full h-52 overflow-hidden bg-card rounded-md"><img data-src="https://cdn.example/i/4494.jpg" alt="To Love-Ru To Love-Ru"/></figure>
                </a>
                <div class="flex flex-col justify-end">
                  <a href="/manga/4494/to-love-ru" class="mb-2"><div class="mt-3 font-black leading-tight line-clamp-2">To Love-Ru</div></a>
                  <div class="flex flex-wrap gap-1 mt-1"><div class="text-xs bg-purple-500">manga</div><div class="text-xs bg-green-500">finished</div></div>
                  <div class="flex flex-wrap gap-1 mt-1"><div class="text-xs bg-card">Comedy</div><div class="text-xs bg-card">Ecchi</div></div>
                </div>
              </div>
              <div>
                <a href="/manga/2/one-piece" class="relative block"><figure><img data-src="https://cdn.example/i/2.jpg" alt="One Piece One Piece"/></figure></a>
                <div class="flex flex-col justify-end">
                  <a href="/manga/2/one-piece" class="mb-2"><div class="mt-3 font-black leading-tight line-clamp-2">One Piece</div></a>
                  <div class="flex flex-wrap gap-1 mt-1"><div class="text-xs bg-card">Action</div><div class="text-xs bg-card">Adventure</div></div>
                </div>
              </div>
            </div>
            """.trimIndent(),
            "https://mangapill.com/search?q=x",
        )

        assertEquals(listOf("To Love-Ru" to true, "One Piece" to false), results.map { it.title to it.isAdult })
    }

    @Test
    fun mangapillSearchResults_singleResultDoesNotReadGenresFromThePageForm() {
        // Con un solo risultato la card non ha "vicini": non deve risalire fino al form dei
        // filtri, che elenca tutti i generi (Ecchi compreso).
        val results = MangapillSource.parseSearchResults(
            """
            <body>
              <form action="/search"><label><input type="checkbox" name="genre" value="Ecchi"><div>Ecchi</div></label></form>
              <div class="grid">
                <div>
                  <a href="/manga/2/one-piece"><div class="line-clamp-2">One Piece</div></a>
                  <div class="flex flex-wrap"><div>Action</div></div>
                </div>
              </div>
            </body>
            """.trimIndent(),
            "https://mangapill.com/search?q=one+piece",
        )

        assertEquals(1, results.size)
        assertFalse(results.single().isAdult)
    }

    @Test
    fun mangaWorldSearchResults_flagsAdultGenresFromEntryLinks() {
        val results = MangaWorldSource.parseSearchResults(
            """
            <div class="archive-grid">
              <article class="card archive-card"><a class="card-cover" href="https://www.mangaworld.me/manga/659/to-love-ru" title="To Love Ru"><img src="https://cdn.mangaworld.me/mangas/5f77.png" alt="To Love Ru"></a><div class="card-body"><div class="card-tags"><a class="tag" href="https://www.mangaworld.me/archive?type=manga">Manga</a></div><h3 class="card-title"><a href="https://www.mangaworld.me/manga/659/to-love-ru" title="To Love Ru">To Love Ru</a></h3><dl class="fact-list"><div><dt>Generi:</dt><dd><a href="https://www.mangaworld.me/archive?genre=commedia">Commedia</a>, <a href="https://www.mangaworld.me/archive?genre=ecchi">Ecchi</a></dd></div></dl></div></article>
              <article class="card archive-card"><a class="card-cover" href="https://www.mangaworld.me/manga/1/berserk" title="Berserk"><img src="https://cdn.mangaworld.me/mangas/b.png" alt="Berserk"></a><div class="card-body"><h3 class="card-title"><a href="https://www.mangaworld.me/manga/1/berserk" title="Berserk">Berserk</a></h3><dl class="fact-list"><div><dt>Generi:</dt><dd><a href="https://www.mangaworld.me/archive?genre=azione">Azione</a>, <a href="https://www.mangaworld.me/archive?genre=maturo">Maturo</a></dd></div></dl></div></article>
            </div>
            """.trimIndent(),
        )

        // "Maturo" (violenza) non conta come per adulti: solo espliciti ed ecchi.
        assertEquals(listOf("To Love Ru" to true, "Berserk" to false), results.map { it.title to it.isAdult })
    }

    @Test
    fun hastaSearchResponse_flagsAdultFlagAndAdultGenres() {
        val results = HastaTeamSource.parseSearchResponse(
            """
            {"comics":[
              {"title":"Nana to Kaoru","url":"/comics/nana-to-kaoru","adult":1,"genres":[{"name":"Romance","slug":"romance"}]},
              {"title":"Nisekoi","url":"/comics/nisekoi","adult":0,"genres":[{"name":"Commedia","slug":"commedia"},{"name":"Ecchi","slug":"ecchi"}]},
              {"title":"Yotsuba&!","url":"/comics/yotsuba","adult":0,"genres":[{"name":"Slice of Life","slug":"slice-of-life"}]},
              {"title":"Senza campi","url":"/comics/senza-campi"}
            ]}
            """.trimIndent(),
        )

        assertEquals(
            listOf("Nana to Kaoru" to true, "Nisekoi" to true, "Yotsuba&!" to false, "Senza campi" to false),
            results.map { it.title to it.isAdult },
        )
    }

    @Test
    fun asuraSearchResponse_flagsAdultGenresWhenPresent() {
        val results = AsuraScansSource.parseSearchResponse(
            """
            {"data":[
              {"slug":"solo-leveling","title":"Solo Leveling","genres":[{"id":1,"name":"Action","slug":"action"}]},
              {"slug":"ipotetica","title":"Ipotetica","genres":[{"id":99,"name":"Smut","slug":"smut"}]},
              {"slug":"senza-generi","title":"Senza generi","genres":null}
            ]}
            """.trimIndent(),
        )

        assertEquals(
            listOf("Solo Leveling" to false, "Ipotetica" to true, "Senza generi" to false),
            results.map { it.title to it.isAdult },
        )
    }

    @Test
    fun weebCentralSearchUrl_excludesAdultAndEcchiTagsOnlyWhenRequested() {
        val hidden = WeebCentralSource.searchUrl("to love", hideAdult = true)
        val shown = WeebCentralSource.searchUrl("to love", hideAdult = false)

        listOf("Adult", "Ecchi", "Hentai", "Smut", "Lolicon", "Shotacon").forEach { tag ->
            assertTrue(tag, "excluded_tag=$tag" in hidden)
        }
        assertFalse("excluded_tag" in shown)
    }

    @Test
    fun weebCentralSearchResults_flagsAdultTagsInFullDisplayCards() {
        val results = WeebCentralSource.parseSearchResults(
            """
            <article class="bg-base-300 flex gap-4 p-4">
              <section><a href="https://weebcentral.com/series/01J76XYFEDY9QYKK2P2GH5WXA0/To-LOVE-Ru"><img src="https://temp.compsci88.com/cover/fallback/a.jpg" alt="To LOVE-Ru cover"></a></section>
              <section class="hidden lg:block">
                <a href="https://weebcentral.com/series/01J76XYFEDY9QYKK2P2GH5WXA0/To-LOVE-Ru" class="line-clamp-1 link">To LOVE-Ru</a>
                <div><strong>Author(s): </strong><span><a href="https://weebcentral.com/search?author=Hasemi">Hasemi</a>,</span></div>
                <div class="opacity-70"><strong>Tag(s): </strong><span>Comedy,</span> <span>Ecchi,</span> <span>Harem</span></div>
              </section>
            </article>
            <article class="bg-base-300 flex gap-4 p-4">
              <section><a href="https://weebcentral.com/series/01J76XYD7E91K8QP6CY0Y53900/Blue-Lock"><img src="https://temp.compsci88.com/cover/fallback/b.jpg" alt="Blue Lock cover"></a></section>
              <section class="hidden lg:block">
                <div class="opacity-70"><strong>Tag(s): </strong><span>Drama,</span> <span>Sports</span></div>
              </section>
            </article>
            """.trimIndent(),
            "https://weebcentral.com/search/data",
        )

        assertEquals(listOf("To LOVE-Ru" to true, "Blue Lock" to false), results.map { it.title to it.isAdult })
    }

    @Test
    fun descriptorsForSearch_skipsSourcesWithoutAdultSignalOnlyWithTheFilter() {
        val withFilter = MangaSourceCatalog
            .descriptorsForSearch(SearchScope.ALL, emptySet(), hideAdultContent = true)
            .map { it.id }
        val without = MangaSourceCatalog
            .descriptorsForSearch(SearchScope.ALL, emptySet(), hideAdultContent = false)
            .map { it.id }

        assertFalse(MangaSourceIds.DEMONIC_SCANS in withFilter)
        assertTrue(MangaSourceIds.DEMONIC_SCANS in without)
        // Anche se l'utente ha spento tutto il resto, il ripiego "mai zero fonti" non la
        // rimette in gioco col filtro attivo.
        val allButDemonic = MangaSourceCatalog.descriptors.map { it.id }.toSet() - MangaSourceIds.DEMONIC_SCANS
        assertFalse(
            MangaSourceIds.DEMONIC_SCANS in MangaSourceCatalog
                .descriptorsForSearch(SearchScope.ALL, allButDemonic, hideAdultContent = true)
                .map { it.id },
        )
    }

    // --- VyManga: trasloco su mangavyvy.com (verificato con Playwright il 2026-09-25) ---

    @Test
    fun vyMangaNewDomain_keepsTheSameIdentityAsTheOldOne() {
        val old = VyMangaSource.canonicalSeriesUrl("https://vymanga.com/manga/one-piece")
        val new = VyMangaSource.canonicalSeriesUrl("https://mangavyvy.com/manga/one-piece")
        val mirror = VyMangaSource.canonicalSeriesUrl("https://mangavyvy.net/manga/one-piece/chapter-1193")

        // Preferiti e libreria salvati col vecchio dominio restano la stessa serie.
        assertEquals("https://vymanga.com/manga/one-piece", old)
        assertEquals(old, new)
        assertEquals(old, mirror)
        assertEquals(
            "vymanga::https://vymanga.com/manga/one-piece",
            MangaSourceCatalog.identityKey(MangaSourceIds.VYMANGA, "https://mangavyvy.com/manga/one-piece"),
        )
    }

    @Test
    fun vyMangaLiveUrl_rewritesAnyKnownHostToTheLiveDomain() {
        assertEquals(
            "https://mangavyvy.com/manga/one-piece",
            VyMangaSource.liveUrl("https://vymanga.com/manga/one-piece"),
        )
        assertEquals(
            "https://mangavyvy.com/manga/one-piece",
            VyMangaSource.liveUrl("https://www.vymanga.net/manga/one-piece"),
        )
        // URL di altri host (es. il redirector dei token) restano invariati.
        assertEquals("https://aovheroes.com/rds/x", VyMangaSource.liveUrl("https://aovheroes.com/rds/x"))
    }

    @Test
    fun vyMangaSearchUrl_excludesAdultGenresOnlyWhenGiven() {
        val plain = VyMangaSource.searchUrl("to love ru", excludedGenres = emptyList())
        val filtered = VyMangaSource.searchUrl("to love ru", VyMangaSource.DEFAULT_ADULT_GENRE_VALUES)

        assertTrue(plain.startsWith("https://mangavyvy.com/search?q=to%20love%20ru"))
        assertFalse("exclude_genre" in plain)
        assertEquals(
            VyMangaSource.DEFAULT_ADULT_GENRE_VALUES.size,
            Regex("""exclude_genre%5B%5D=""").findAll(filtered).count(),
        )
        assertTrue("exclude_genre%5B%5D=Ecchi-27-ecchi" in filtered)
    }

    @Test
    fun vyMangaAdultGenreValues_readsExplicitAndEcchiButNotMatureFromThePicker() {
        val values = VyMangaSource.adultGenreValues(
            """
            <div class="check-genre row mb-3">
              <div class="checkbox-genre mr-1 mb-1" data-value="Action-1-action"></div>
              <div class="checkbox-genre mr-1 mb-1" data-value="Ecchi-99-ecchi"></div>
              <div class="checkbox-genre mr-1 mb-1" data-value="Mature-60-mature"></div>
              <div class="checkbox-genre mr-1 mb-1" data-value="R-18-212-r18"></div>
              <div class="checkbox-genre mr-1 mb-1" data-value="Sexual violence-117-sexual_violence"></div>
              <div class="checkbox-genre mr-1 mb-1" data-value="Smut-65-smut"></div>
            </div>
            """.trimIndent(),
        )

        // L'id di Ecchi è cambiato (99): si usa quello della pagina, non quello di default.
        assertEquals(
            listOf("Ecchi-99-ecchi", "R-18-212-r18", "Sexual violence-117-sexual_violence", "Smut-65-smut"),
            values,
        )
    }

    @Test
    fun vyMangaDefaultAdultGenreValues_areAllRecognisedAsAdult() {
        // Se qualcuno aggiunge un valore di default che il filtro non riconosce, la verifica
        // "i valori della pagina coincidono con i default" fallirebbe a ogni ricerca.
        val page = VyMangaSource.DEFAULT_ADULT_GENRE_VALUES.joinToString("") {
            """<div class="checkbox-genre" data-value="$it"></div>"""
        }
        assertEquals(VyMangaSource.DEFAULT_ADULT_GENRE_VALUES, VyMangaSource.adultGenreValues(page))
    }
}
