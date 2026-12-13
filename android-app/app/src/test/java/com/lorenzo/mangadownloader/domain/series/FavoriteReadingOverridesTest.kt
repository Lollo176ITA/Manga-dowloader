package com.lorenzo.mangadownloader.domain.series

import com.lorenzo.mangadownloader.app.FavoriteManga
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FavoriteReadingOverridesTest {

    private fun favorite(title: String, n: Int, seriesKey: String = "") =
        FavoriteManga("mangapill", title, "https://mangapill.com/manga/$n", null, seriesKey = seriesKey)

    private fun auto(state: FavoriteReadingState, lastReadAt: Long = 0L) =
        FavoriteReadingInfo(state, lastReadAt)

    private fun override(state: FavoriteReadingState, setAt: Long) = FavoriteReadingOverride(state, setAt)

    // --- Stato effettivo ---

    @Test
    fun noOverride_isAutomatic() {
        assertEquals(
            FavoriteReadingState.IN_PROGRESS,
            effectiveReadingState(auto(FavoriteReadingState.IN_PROGRESS, 100L), null),
        )
    }

    @Test
    fun pausedOverride_holdsUntilANewRead() {
        val paused = override(FavoriteReadingState.PAUSED, setAt = 1_000L)
        assertEquals(
            FavoriteReadingState.PAUSED,
            effectiveReadingState(auto(FavoriteReadingState.IN_PROGRESS, lastReadAt = 900L), paused),
        )
        assertEquals(
            FavoriteReadingState.IN_PROGRESS,
            effectiveReadingState(auto(FavoriteReadingState.IN_PROGRESS, lastReadAt = 1_500L), paused),
        )
    }

    @Test
    fun toReadOverride_decaysOnANewRead() {
        val toRead = override(FavoriteReadingState.TO_READ, setAt = 1_000L)
        assertEquals(
            FavoriteReadingState.TO_READ,
            effectiveReadingState(auto(FavoriteReadingState.COMPLETED, lastReadAt = 1_000L), toRead),
        )
        assertEquals(
            FavoriteReadingState.IN_PROGRESS,
            effectiveReadingState(auto(FavoriteReadingState.IN_PROGRESS, lastReadAt = 2_000L), toRead),
        )
    }

    @Test
    fun droppedCompletedAndInProgressOverrides_neverDecay() {
        val laterRead = auto(FavoriteReadingState.TO_READ, lastReadAt = 9_000L)
        listOf(
            FavoriteReadingState.DROPPED,
            FavoriteReadingState.COMPLETED,
            FavoriteReadingState.IN_PROGRESS,
        ).forEach { state ->
            assertEquals(state, effectiveReadingState(laterRead, override(state, setAt = 1_000L)))
        }
    }

    // --- Store puro ---

    @Test
    fun withOverride_setsAndClears() {
        val fav = favorite("One Piece", 1)
        val set = FavoriteReadingOverrides().withOverride(fav, FavoriteReadingState.PAUSED, nowMillis = 42L)
        assertEquals(override(FavoriteReadingState.PAUSED, 42L), set.overrideOf(fav))
        assertTrue(set.withOverride(fav, null, nowMillis = 50L).byKey.isEmpty())
    }

    @Test
    fun override_survivesPromotionToAniListKey_throughTitleAlias() {
        val before = favorite("One Piece", 1)
        val overrides = FavoriteReadingOverrides().withOverride(before, FavoriteReadingState.DROPPED, nowMillis = 1L)
        val promoted = before.copy(seriesKey = SeriesIdentity.keyForAniList(21))
        assertEquals(FavoriteReadingState.DROPPED, overrides.overrideOf(promoted)?.state)

        // Cambiandolo, la voce si consolida sulla chiave nuova e l'alias vecchio sparisce.
        val updated = overrides.withOverride(promoted, FavoriteReadingState.PAUSED, nowMillis = 2L)
        assertEquals(setOf(SeriesIdentity.keyForAniList(21)), updated.byKey.keys)
        assertNull(updated.withOverride(promoted, null, nowMillis = 3L).overrideOf(before))
    }

    @Test
    fun merge_keepsTheMostRecentOverridePerSeries() {
        val one = favorite("One", 1)
        val two = favorite("Two", 2)
        val current = FavoriteReadingOverrides()
            .withOverride(one, FavoriteReadingState.PAUSED, nowMillis = 100L)
            .withOverride(two, FavoriteReadingState.DROPPED, nowMillis = 500L)
        val incoming = FavoriteReadingOverrides()
            .withOverride(one, FavoriteReadingState.COMPLETED, nowMillis = 300L)
            .withOverride(two, FavoriteReadingState.TO_READ, nowMillis = 200L)
        val merged = mergeFavoriteReadingOverrides(current, incoming)
        assertEquals(FavoriteReadingState.COMPLETED, merged.overrideOf(one)?.state)
        assertEquals(FavoriteReadingState.DROPPED, merged.overrideOf(two)?.state)
    }
}
