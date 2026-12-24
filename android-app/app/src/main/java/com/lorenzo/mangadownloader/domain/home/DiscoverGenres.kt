package com.lorenzo.mangadownloader.domain.home

import androidx.annotation.StringRes
import com.lorenzo.mangadownloader.R

/**
 * Generi curati per "Esplora per genere" (blocco Scopri): etichetta mostrata in UI e
 * nome genre dell'API AniList (inglese, passato a `fetchMedia(genre = ...)`). Enum puro (niente
 * Compose) così lo stato UI e i test JVM non dipendono dalla grafica.
 */
enum class DiscoverGenre(@param:StringRes val labelRes: Int, val apiGenre: String) {
    ACTION(R.string.enum_genre_action, "Action"),
    ADVENTURE(R.string.enum_genre_adventure, "Adventure"),
    COMEDY(R.string.enum_genre_comedy, "Comedy"),
    DRAMA(R.string.enum_genre_drama, "Drama"),
    FANTASY(R.string.enum_genre_fantasy, "Fantasy"),
    HORROR(R.string.enum_genre_horror, "Horror"),
    MYSTERY(R.string.enum_genre_mystery, "Mystery"),
    ROMANCE(R.string.enum_genre_romance, "Romance"),
    SCI_FI(R.string.enum_genre_sci_fi, "Sci-Fi"),
    SLICE_OF_LIFE(R.string.enum_genre_slice_of_life, "Slice of Life"),
    SPORTS(R.string.enum_genre_sports, "Sports"),
    SUPERNATURAL(R.string.enum_genre_supernatural, "Supernatural"),
}
