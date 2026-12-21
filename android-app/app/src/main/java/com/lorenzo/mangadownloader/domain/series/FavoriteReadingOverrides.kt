package com.lorenzo.mangadownloader.domain.series

import com.lorenzo.mangadownloader.app.FavoriteManga
import com.lorenzo.mangadownloader.data.model.canonicalKey
import com.lorenzo.mangadownloader.data.model.matchKeys
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Stato di lettura scelto a mano per un preferito, con il momento della scelta. Lo stato è
 * salvato come nome (come gli altri enum del backup): uno stato rinominato o di una versione
 * futura rende illeggibile solo questa voce ([state] = `null`), non tutto il backup.
 */
@Serializable
data class FavoriteReadingOverride(
    @SerialName("state") val stateName: String,
    val setAtMillis: Long,
) {
    constructor(state: FavoriteReadingState, setAtMillis: Long) : this(state.name, setAtMillis)

    val state: FavoriteReadingState?
        get() = FavoriteReadingState.entries.firstOrNull { it.name == stateName }
}

/**
 * Stati di lettura scelti a mano, sopra quello automatico ([favoriteReadingInfoByKey]).
 * Indicizzati come gli scaffali ([FavoriteShelves]): chiave canonica del preferito, letta su
 * **tutti** i suoi alias ([matchKeys]), così la promozione `title:` → `anilist:` non chiede di
 * migrare questo store. Le voci dei preferiti rimossi restano (la rimozione si annulla dallo
 * snackbar). Tutto puro.
 */
@Serializable
data class FavoriteReadingOverrides(
    val byKey: Map<String, FavoriteReadingOverride> = emptyMap(),
) {
    /** L'override del preferito; fra più alias vince il più recente. Quelli illeggibili non contano. */
    fun overrideOf(favorite: FavoriteManga): FavoriteReadingOverride? =
        favorite.matchKeys()
            .mapNotNull(byKey::get)
            .filter { it.state != null }
            .maxByOrNull(FavoriteReadingOverride::setAtMillis)

    /** Imposta [state] (o con `null` torna automatico); gli alias si consolidano sulla chiave canonica. */
    fun withOverride(favorite: FavoriteManga, state: FavoriteReadingState?, nowMillis: Long): FavoriteReadingOverrides {
        val cleared = byKey - favorite.matchKeys()
        return copy(
            byKey = if (state == null) {
                cleared
            } else {
                cleared + (favorite.canonicalKey() to FavoriteReadingOverride(state, nowMillis))
            },
        )
    }
}

/**
 * Lo stato che l'utente vede. "Da leggere" e "In pausa" scelti a mano valgono finché non si
 * legge di nuovo: una lettura successiva alla scelta li fa tornare automatici. Gli altri
 * restano finché l'utente non sceglie "Automatico".
 */
fun effectiveReadingState(auto: FavoriteReadingInfo, override: FavoriteReadingOverride?): FavoriteReadingState {
    val manual = override?.state ?: return auto.state
    val decays = manual == FavoriteReadingState.TO_READ || manual == FavoriteReadingState.PAUSED
    return if (decays && auto.lastReadAtMillis > override.setAtMillis) auto.state else manual
}

/** Unione per il ripristino "unisci": per ogni chiave vince la scelta più recente. */
fun mergeFavoriteReadingOverrides(
    current: FavoriteReadingOverrides,
    incoming: FavoriteReadingOverrides,
): FavoriteReadingOverrides {
    val merged = current.byKey.toMutableMap()
    incoming.byKey.forEach { (key, override) ->
        val existing = merged[key]
        if (existing == null || override.setAtMillis > existing.setAtMillis) merged[key] = override
    }
    return FavoriteReadingOverrides(merged)
}
