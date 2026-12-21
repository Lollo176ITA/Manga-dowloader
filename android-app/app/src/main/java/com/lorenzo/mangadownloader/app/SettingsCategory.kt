package com.lorenzo.mangadownloader.app

import androidx.annotation.StringRes
import com.lorenzo.mangadownloader.R

/**
 * Sotto-pagine delle Impostazioni. Prima era un'unica schermata lunghissima; ora la radice
 * elenca le categorie (col riepilogo dei valori) e ognuna apre la sua pagina
 * ([MangaUiState.settingsCategory]).
 */
enum class SettingsCategory(@param:StringRes val titleRes: Int) {
    APPEARANCE(R.string.enum_settings_category_appearance),
    READING(R.string.enum_settings_category_reading),
    DOWNLOADS(R.string.enum_settings_category_downloads),
    SOURCES(R.string.enum_settings_category_sources),
    ACCOUNT(R.string.enum_settings_category_account),
    PRIVACY(R.string.enum_settings_category_privacy),
    LABS(R.string.enum_settings_category_labs),
    INFO(R.string.enum_settings_category_info),
}
