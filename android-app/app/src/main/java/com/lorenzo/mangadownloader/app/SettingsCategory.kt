package com.lorenzo.mangadownloader.app

/**
 * Sotto-pagine delle Impostazioni. Prima era un'unica schermata lunghissima; ora la radice
 * elenca le categorie (col riepilogo dei valori) e ognuna apre la sua pagina
 * ([MangaUiState.settingsCategory]).
 */
enum class SettingsCategory(val title: String) {
    APPEARANCE("Aspetto"),
    READING("Lettore"),
    DOWNLOADS("Download e memoria"),
    SOURCES("Fonti"),
    ACCOUNT("Account e backup"),
    PRIVACY("Privacy e controllo genitori"),
    LABS("Labs"),
    INFO("Informazioni"),
}
