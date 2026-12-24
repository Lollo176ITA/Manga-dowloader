package com.lorenzo.mangadownloader.domain.reading

import android.content.res.Resources
import com.lorenzo.mangadownloader.R
import com.lorenzo.mangadownloader.data.model.ChapterEntry
import com.lorenzo.mangadownloader.domain.formatStatNumber

/** "Capitolo" seguito da un numero: la parola che le etichette salvate contengono sempre in italiano. */
private val SAVED_CHAPTER_WORD = Regex("""\bCapitolo(?=\s+\d)""")

/**
 * Etichetta di capitolo pronta da mostrare. Metadati, cronologia e feed salvano "Capitolo 12"
 * qualunque sia la lingua (è anche nei backup): si traduce solo qui, quando si mostra.
 */
fun localizedChapterLabel(label: String, resources: Resources): String =
    SAVED_CHAPTER_WORD.replace(label, Regex.escapeReplacement(resources.getString(R.string.common_chapter_word)))

fun ChapterEntry.localizedLabel(resources: Resources): String =
    localizedChapterLabel(displayLabel(), resources)

fun ChapterEntry.localizedShortLabel(resources: Resources): String =
    localizedChapterLabel(displayShortLabel(), resources)

/** "1 capitolo" / "4.820 capitoli". */
fun chapterCountLabel(count: Int, resources: Resources): String =
    resources.getQuantityString(R.plurals.common_chapter_count, count, formatStatNumber(count, resources))

/** "1 pagina" / "4.820 pagine". */
fun pageCountLabel(count: Int, resources: Resources): String =
    resources.getQuantityString(R.plurals.common_page_count, count, formatStatNumber(count, resources))

/** [count] nell'unità di [chapters]: "3 capitoli", "3 volumi" o, se misti, "3 elementi". */
fun readingUnitCountLabel(chapters: List<ChapterEntry>, count: Int, resources: Resources): String {
    val prefix = chapters
        .map { it.labelPrefix.trim().lowercase() }
        .filter(String::isNotBlank)
        .distinct()
        .singleOrNull()
    val plural = when (prefix) {
        "capitolo" -> R.plurals.common_chapter_count
        "volume" -> R.plurals.common_volume_count
        else -> R.plurals.common_item_count
    }
    return resources.getQuantityString(plural, count, formatStatNumber(count, resources))
}
