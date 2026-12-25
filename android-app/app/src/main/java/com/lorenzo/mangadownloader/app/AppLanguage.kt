package com.lorenzo.mangadownloader.app

import android.app.LocaleManager
import android.content.Context
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.annotation.RequiresApi
import com.lorenzo.mangadownloader.data.sources.SearchScope
import com.lorenzo.mangadownloader.domain.appLocale
import java.util.Locale

/**
 * Lingua dell'app. La salva Android ([LocaleManager], da 13): stessa scelta che si trova nelle
 * impostazioni di sistema, e cambiandola il sistema ricrea l'activity. Sotto 13 non si sceglie:
 * l'app segue il telefono.
 */
enum class AppLanguage(val tag: String?) {
    SYSTEM(null),
    ITALIAN("it"),
    ENGLISH("en"),
}

@ChecksSdkIntAtLeast(api = Build.VERSION_CODES.TIRAMISU)
fun canChooseAppLanguage(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
fun currentAppLanguage(context: Context): AppLanguage {
    val locales = context.getSystemService(LocaleManager::class.java).applicationLocales
    if (locales.isEmpty) return AppLanguage.SYSTEM
    return AppLanguage.entries.firstOrNull { it.tag == locales[0].language } ?: AppLanguage.SYSTEM
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
fun setAppLanguage(context: Context, language: AppLanguage) {
    context.getSystemService(LocaleManager::class.java).applicationLocales =
        language.tag?.let(LocaleList::forLanguageTags) ?: LocaleList.getEmptyLocaleList()
}

/** Ambito di ricerca di chi non l'ha mai scelto: le fonti nella lingua dell'app. */
fun defaultSearchScope(resources: Resources): SearchScope =
    if (resources.appLocale().language == Locale.ITALIAN.language) SearchScope.ITA else SearchScope.ENG
