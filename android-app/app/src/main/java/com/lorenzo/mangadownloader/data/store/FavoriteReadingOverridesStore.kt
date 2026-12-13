package com.lorenzo.mangadownloader.data.store

import android.content.SharedPreferences
import com.lorenzo.mangadownloader.domain.series.FavoriteReadingOverrides

/** Persistenza degli stati di lettura scelti a mano. Tollerante: JSON illeggibile → nessuno. */
class FavoriteReadingOverridesStore(private val prefs: SharedPreferences) {

    fun read(): FavoriteReadingOverrides = prefs.readJson(KEY_FAVORITE_READING_OVERRIDES_JSON, FavoriteReadingOverrides())

    fun write(overrides: FavoriteReadingOverrides) {
        prefs.writeJson(KEY_FAVORITE_READING_OVERRIDES_JSON, overrides)
    }

    /** Legge, trasforma e riscrive: parte sempre dal disco, non da una copia in memoria. */
    fun update(transform: (FavoriteReadingOverrides) -> FavoriteReadingOverrides): FavoriteReadingOverrides {
        val updated = transform(read())
        write(updated)
        return updated
    }

    private companion object {
        const val KEY_FAVORITE_READING_OVERRIDES_JSON = "favorite_reading_overrides_json"
    }
}
