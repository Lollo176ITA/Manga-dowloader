package com.lorenzo.mangadownloader.ui.reader

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import coil3.ImageLoader
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.ImageResult
import coil3.request.SuccessResult
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Coil riduce in silenzio le immagini oltre 4096 px di lato: una striscia webtoon 720×13000
 * arrivava a schermo larga 226 px e veniva stirata. Qui si verifica che nel lettore verticale
 * queste pagine passino al recupero a blocchi, e che tutte le altre restino a Coil.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], qualifiers = "w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TallReaderPageDecoderTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun strisciaAlta_nelVerticaleNonVieneRimpicciolita() {
        val result = load(imageFile(width = 720, height = 13_000), splitTallPages = true)

        assertTrue("Atteso il recupero a blocchi, trovato $result", result is ErrorResult)
        assertTrue((result as ErrorResult).throwable is TallReaderPageException)
    }

    @Test
    fun strisciaAlta_senzaDivisioneRestaACoil() {
        val result = load(imageFile(width = 720, height = 13_000), splitTallPages = false)

        assertTrue(result is SuccessResult)
    }

    @Test
    fun paginaNormale_restaACoil() {
        val result = load(imageFile(width = 720, height = 1_080), splitTallPages = true)

        assertTrue("Trovato $result", result is SuccessResult)
        assertEquals(720, (result as SuccessResult).image.width)
    }

    @Test
    fun perdeDettaglioSoloChiFinisceSottoLaLarghezzaUtile() {
        assertTrue(tallReaderPageLosesDetail(width = 720, height = 13_000, displayWidth = 1_080))
        // Scansione grande: ridotta a 4096 px di altezza resta più larga dello schermo.
        assertFalse(tallReaderPageLosesDetail(width = 3_500, height = 5_000, displayWidth = 1_080))
        assertFalse(tallReaderPageLosesDetail(width = 720, height = 4_096, displayWidth = 1_080))
        assertFalse(tallReaderPageLosesDetail(width = 0, height = 0, displayWidth = 1_080))
    }

    private fun load(file: File, splitTallPages: Boolean): ImageResult = runBlocking {
        val request = ImageRequest.Builder(context)
            .data(file)
            .apply { if (splitTallPages) splitTallReaderPages() }
            .build()
        ImageLoader.Builder(context).build().execute(request)
    }

    private fun imageFile(width: Int, height: Int): File {
        val file = temporaryFolder.newFile("page-$width-$height.png")
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        return file
    }
}
