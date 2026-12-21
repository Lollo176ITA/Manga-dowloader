package com.lorenzo.mangadownloader.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lorenzo.mangadownloader.R
import com.lorenzo.mangadownloader.app.MangaUiState
import com.lorenzo.mangadownloader.data.library.DownloadedSeries
import com.lorenzo.mangadownloader.domain.appLocale
import com.lorenzo.mangadownloader.domain.formatStatNumber
import com.lorenzo.mangadownloader.domain.home.computeHomeStats
import com.lorenzo.mangadownloader.domain.home.topReadSeries
import com.lorenzo.mangadownloader.domain.longLabel
import com.lorenzo.mangadownloader.domain.reading.ReadingDayStats
import com.lorenzo.mangadownloader.domain.reading.bestReadingDay
import com.lorenzo.mangadownloader.domain.reading.chapterCountLabel
import com.lorenzo.mangadownloader.domain.reading.currentReadingStreak
import com.lorenzo.mangadownloader.domain.reading.diaryDayOf
import com.lorenzo.mangadownloader.domain.reading.diaryTotalsBetween
import com.lorenzo.mangadownloader.domain.reading.lastDiaryDays
import com.lorenzo.mangadownloader.domain.reading.longestReadingStreak
import com.lorenzo.mangadownloader.domain.reading.pageCountLabel
import com.lorenzo.mangadownloader.ui.components.EmptyState
import com.lorenzo.mangadownloader.ui.components.MangaRowCard
import com.lorenzo.mangadownloader.ui.components.icon
import java.time.LocalDate
import java.time.format.TextStyle

/**
 * Pagina Statistiche (dal "Vedi tutto" del blocco Home): il quadro completo delle letture.
 * Tutto è derivato da memoria ([ReadChapterMemory]) e diario ([ReadingDayStats]) persistenti,
 * quindi i numeri non calano eliminando i download. Stateless: consuma lo stato e delega.
 */
@Composable
fun StatsScreen(
    state: MangaUiState,
    padding: PaddingValues,
    onOpenSeries: (DownloadedSeries) -> Unit,
) {
    val resources = LocalResources.current
    val today = remember { LocalDate.now() }
    val memory = state.readingMemory
    val diary = state.readingDiary
    val stats = remember(state.library, state.favorites, memory) {
        computeHomeStats(state.library, state.favorites.size, memory)
    }
    val week = remember(diary) { diaryTotalsBetween(diary, today.minusDays(6), today) }
    val month = remember(diary) { diaryTotalsBetween(diary, today.withDayOfMonth(1), today) }
    val streak = remember(diary) { currentReadingStreak(diary, today) }
    val longestStreak = remember(diary) { longestReadingStreak(diary) }
    val bestDay = remember(diary) { bestReadingDay(diary) }
    val lastWeek = remember(diary) { lastDiaryDays(diary, days = 7, today = today) }
    val topSeries = remember(memory, state.library) { topReadSeries(memory, state.library) }

    if (stats.isEmpty() && diary.isEmpty()) {
        EmptyState(
            icon = Icons.Filled.BarChart,
            title = stringResource(R.string.stats_empty_title),
            description = stringResource(R.string.stats_empty_description),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        )
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "summary") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatsTile(formatStatNumber(stats.chaptersRead, resources), stringResource(R.string.stats_chapters_read), Modifier.weight(1f))
                    StatsTile(formatStatNumber(stats.pagesRead, resources), stringResource(R.string.stats_pages_read), Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatsTile(formatStatNumber(stats.seriesReadCount, resources), stringResource(R.string.stats_series_read), Modifier.weight(1f))
                    StatsTile(formatStatNumber(stats.seriesCount, resources), stringResource(R.string.stats_series_in_library), Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatsTile(
                        value = formatStatNumber(streak, resources),
                        label = pluralStringResource(R.plurals.stats_streak_days, streak),
                        modifier = Modifier.weight(1f),
                    )
                    StatsTile(formatStatNumber(stats.favoritesCount, resources), stringResource(R.string.common_favorites), Modifier.weight(1f))
                }
            }
        }

        item(key = "week-header") { StatsSectionTitle(stringResource(R.string.stats_this_week)) }
        item(key = "week") {
            StatsCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    PeriodSummary(
                        label = stringResource(R.string.stats_last_7_days),
                        stats = week,
                        modifier = Modifier.weight(1f),
                    )
                    PeriodSummary(
                        label = stringResource(R.string.stats_this_month),
                        stats = month,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(14.dp))
                WeekBarChart(days = lastWeek)
            }
        }

        if (bestDay != null || longestStreak > 0) {
            item(key = "records-header") { StatsSectionTitle(stringResource(R.string.stats_records)) }
            item(key = "records") {
                StatsCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        bestDay?.let { (day, dayStats) ->
                            RecordRow(
                                label = stringResource(R.string.stats_best_day),
                                value = "${chapterCountLabel(dayStats.chaptersRead, resources)} · ${day.longLabel(resources)}",
                            )
                        }
                        if (longestStreak > 0) {
                            RecordRow(
                                label = stringResource(R.string.stats_longest_streak),
                                value = pluralStringResource(R.plurals.stats_day_count, longestStreak, longestStreak),
                            )
                        }
                        diary.maxByOrNull { it.value.pagesRead }
                            ?.takeIf { it.value.pagesRead > 0 }
                            ?.let { (dayKey, dayStats) ->
                                RecordRow(
                                    label = stringResource(R.string.stats_most_pages_in_a_day),
                                    value = pageCountLabel(dayStats.pagesRead, resources) +
                                        (diaryDayOf(dayKey)?.let { " · ${it.longLabel(resources)}" } ?: ""),
                                )
                            }
                    }
                }
            }
        }

        if (topSeries.isNotEmpty()) {
            item(key = "top-header") { StatsSectionTitle(stringResource(R.string.stats_top_series)) }
            item(key = "top") {
                // Le righe sono già card ([MangaRowCard]): niente contenitore [StatsCard] esterno.
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    topSeries.forEachIndexed { index, entry ->
                        MangaRowCard(
                            coverModel = entry.series?.coverFile,
                            title = entry.title,
                            subtitle = chapterCountLabel(entry.chaptersRead, resources),
                            onClick = entry.series?.let { series -> { onOpenSeries(series) } },
                            onClickLabel = stringResource(R.string.stats_open_series),
                            leading = {
                                Text(
                                    text = "${index + 1}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.width(18.dp),
                                )
                            },
                        )
                    }
                }
            }
        }

    }
}

@Composable
private fun StatsSectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .padding(top = 8.dp)
            .semantics { heading() },
    )
}

@Composable
private fun StatsCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
    ) {
        Column(modifier = Modifier.padding(14.dp), content = content)
    }
}

@Composable
private fun StatsTile(value: String, label: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.semantics(mergeDescendants = true) {},
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PeriodSummary(label: String, stats: ReadingDayStats, modifier: Modifier = Modifier) {
    val resources = LocalResources.current
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = chapterCountLabel(stats.chaptersRead, resources),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = pageCountLabel(stats.pagesRead, resources),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Barre degli ultimi 7 giorni (capitoli; con soli avanzamenti pagina la barra è minima). */
@Composable
fun WeekBarChart(
    days: List<Pair<LocalDate, ReadingDayStats>>,
    modifier: Modifier = Modifier,
    barMaxHeight: Int = 64,
) {
    val locale = LocalResources.current.appLocale()
    val maxChapters = days.maxOfOrNull { it.second.chaptersRead } ?: 0
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        days.forEach { (day, stats) ->
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (stats.chaptersRead > 0) {
                    Text(
                        text = "${stats.chaptersRead}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(2.dp))
                }
                val height = when {
                    stats.chaptersRead > 0 && maxChapters > 0 ->
                        (barMaxHeight * stats.chaptersRead / maxChapters).coerceAtLeast(8)
                    stats.hasActivity -> 6
                    else -> 3
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(height.dp)
                        .clip(MaterialTheme.shapes.extraSmall)
                        .background(
                            if (stats.hasActivity) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                        ),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = day.dayOfWeek.getDisplayName(TextStyle.NARROW, locale),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun RecordRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
