package com.lorenzo.mangadownloader

import android.content.Context
import android.content.res.Resources
import androidx.test.core.app.ApplicationProvider
import com.lorenzo.mangadownloader.app.localErrorMessage
import com.lorenzo.mangadownloader.app.maintenanceLabel
import com.lorenzo.mangadownloader.app.userFacingErrorMessage
import com.lorenzo.mangadownloader.data.model.UserFacingStateException
import com.lorenzo.mangadownloader.data.model.UserMessage
import com.lorenzo.mangadownloader.data.sources.InsufficientStorageException
import com.lorenzo.mangadownloader.domain.formatStatNumber
import com.lorenzo.mangadownloader.domain.longLabel
import com.lorenzo.mangadownloader.domain.reading.chapterCountLabel
import com.lorenzo.mangadownloader.domain.reading.formatChapterDate
import com.lorenzo.mangadownloader.domain.reading.localizedChapterLabel
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Lingua dell'app: italiano sui telefoni in italiano, inglese su tutti gli altri. Il resto dei
 * test gira in italiano (vedi robolectric.properties); qui si controllano le altre lingue.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LocalizationTest {

    private val resources: Resources
        get() = ApplicationProvider.getApplicationContext<Context>().resources

    @Test
    @Config(qualifiers = "en")
    fun inInglese_etichetteDateENumeri() = assertEnglish()

    @Test
    @Config(qualifiers = "es")
    fun inUnaTerzaLingua_tuttoInInglese_dateENumeriCompresi() = assertEnglish()

    private fun assertEnglish() {
        assertEquals("Favorites", resources.getString(R.string.common_favorites))
        assertEquals("1 chapter", chapterCountLabel(1, resources))
        assertEquals("4,820 chapters", chapterCountLabel(4820, resources))
        assertEquals("4,820", formatStatNumber(4820, resources))
        assertEquals("3 May 2022", LocalDate.of(2022, 5, 3).longLabel(resources))
        val day = LocalDate.of(2022, 5, 3).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val dayMillis = 24L * 60 * 60 * 1000
        assertEquals("Today", formatChapterDate(day, day, resources, ZoneOffset.UTC))
        assertEquals("3 days ago", formatChapterDate(day, day + 3 * dayMillis, resources, ZoneOffset.UTC))
        assertEquals("3 May 2022", formatChapterDate(day, day + 30 * dayMillis, resources, ZoneOffset.UTC))
    }

    @Test
    @Config(qualifiers = "en")
    fun leEtichetteSalvateSiTraduconoSoloQuandoSiMostrano() {
        assertEquals("Chapter 12", localizedChapterLabel("Capitolo 12", resources))
        assertEquals("Volume 01 - Chapter 1.5 (Group 2)", localizedChapterLabel("Volume 01 - Capitolo 1.5 (Group 2)", resources))
        assertEquals("Volume 3", localizedChapterLabel("Volume 3", resources))
        // Non è un'etichetta "Capitolo N": un titolo resta com'è.
        assertEquals("Capitolo finale", localizedChapterLabel("Capitolo finale", resources))
    }

    @Test
    fun inItaliano_leEtichetteRestanoIdentiche() {
        assertEquals("Volume 01 - Capitolo 12", localizedChapterLabel("Volume 01 - Capitolo 12", resources))
        assertEquals("4.820 capitoli", chapterCountLabel(4820, resources))
    }

    @Test
    @Config(qualifiers = "en")
    fun inInglese_gliErroriNonMostranoTestoItaliano() {
        fun message(exc: Throwable) = userFacingErrorMessage(resources, exc, "fallback", sourceName = "VyManga")

        assertEquals("VyManga is having a problem: try again shortly.", message(IOException("HTTP 522 su x")))
        assertEquals("fallback", message(IllegalStateException("URL manga non valido")))
        assertEquals(
            "No images found for this chapter",
            message(UserFacingStateException("Nessuna immagine", UserMessage(R.string.error_no_images))),
        )
        assertEquals(
            "Not enough space on your device: free up some space and try again.",
            message(InsufficientStorageException("Spazio insufficiente")),
        )
        // Il messaggio remoto è scritto in italiano: chi usa l'inglese ne legge uno generico.
        assertEquals("This source is under maintenance.", maintenanceLabel("Torna presto", resources))
    }

    @Test
    fun inItaliano_laManutenzioneMostraIlMessaggioRemoto() {
        assertEquals("Torna presto", maintenanceLabel("Torna presto", resources))
    }

    @Test
    fun unErroreSuiFileLocaliNonDiventaUnProblemaDiRete() {
        assertEquals("Errore eliminazione capitolo", localErrorMessage(resources, IOException("EACCES"), "Errore eliminazione capitolo"))
    }
}
