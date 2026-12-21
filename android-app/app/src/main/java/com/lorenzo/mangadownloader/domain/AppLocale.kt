package com.lorenzo.mangadownloader.domain

import android.content.res.Resources
import com.lorenzo.mangadownloader.R
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Lingua dei testi mostrati, non del telefono: su un telefono in spagnolo l'app è in inglese, e
 * date e numeri devono esserlo anche loro.
 */
fun Resources.appLocale(): Locale = Locale.forLanguageTag(getString(R.string.common_locale_tag))

/** Data estesa: "4 gennaio 2026" / "4 January 2026". */
fun LocalDate.longLabel(resources: Resources): String =
    format(DateTimeFormatter.ofPattern("d MMMM yyyy", resources.appLocale()))

/** "Oggi", "Ieri" o data estesa: intestazione dei gruppi-giorno. */
fun dayLabel(day: LocalDate, today: LocalDate, resources: Resources): String = when (day) {
    today -> resources.getString(R.string.common_today)
    today.minusDays(1) -> resources.getString(R.string.common_yesterday)
    else -> day.longLabel(resources)
}

/** Numero col separatore delle migliaia della lingua dell'app (4.820 / 4,820). */
fun formatStatNumber(value: Int, resources: Resources): String =
    NumberFormat.getIntegerInstance(resources.appLocale()).format(value.toLong())
