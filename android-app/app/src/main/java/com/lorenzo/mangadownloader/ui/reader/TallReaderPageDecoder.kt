package com.lorenzo.mangadownloader.ui.reader

import android.graphics.BitmapFactory
import coil3.ImageLoader
import coil3.decode.DecodeResult
import coil3.decode.Decoder
import coil3.fetch.SourceFetchResult
import coil3.request.ImageRequest
import coil3.request.Options
import java.io.IOException

/** La pagina è una striscia che Coil rimpicciolirebbe: va mostrata a blocchi. */
internal class TallReaderPageException(width: Int, height: Int) :
    IOException("Pagina ${width}x$height da decodificare a blocchi")

/**
 * Fa fallire apposta le strisce che Coil mostrerebbe sfocate, così la pagina passa al recupero
 * a blocchi ([decodeTallReaderPageChunks]). Coil 3 non dà errore sulle immagini oltre
 * [CoilMaxBitmapSidePx]: le riduce, e una striscia 720×13000 finisce a schermo larga 226 px.
 *
 * Solo per il lettore verticale: in quello a pagine la striscia si vede intera nello schermo,
 * e ridotta va bene. La chiave in memoria è diversa, altrimenti una copia ridotta caricata da
 * un'altra parte verrebbe riusata qui.
 */
internal fun ImageRequest.Builder.splitTallReaderPages(): ImageRequest.Builder =
    decoderFactory(TallReaderPageDecoderFactory)
        .memoryCacheKeyExtra("tall-pages", "split")

private object TallReaderPageDecoderFactory : Decoder.Factory {
    override fun create(
        result: SourceFetchResult,
        options: Options,
        imageLoader: ImageLoader,
    ): Decoder? {
        // Senza un file (disk cache non disponibile) i blocchi non saprebbero da dove leggere:
        // meglio la pagina ridotta di Coil.
        val file = result.source.fileOrNull() ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.toString(), bounds)
        val width = bounds.outWidth
        val height = bounds.outHeight
        val displayWidth = options.context.resources.displayMetrics.widthPixels
        if (!tallReaderPageLosesDetail(width, height, displayWidth)) return null
        return TallReaderPageDecoder(width, height)
    }
}

private class TallReaderPageDecoder(private val width: Int, private val height: Int) : Decoder {
    override suspend fun decode(): DecodeResult = throw TallReaderPageException(width, height)
}

/**
 * Vero se, ridotta al limite di Coil, la pagina diventa più stretta di quanto serve a riempire
 * lo schermo. Le scansioni grandi ma di proporzioni normali restano fuori: a blocchi
 * occuperebbero più memoria senza vedersi meglio.
 */
internal fun tallReaderPageLosesDetail(width: Int, height: Int, displayWidth: Int): Boolean {
    if (width <= 0 || height <= CoilMaxBitmapSidePx) return false
    val reducedWidth = width.toLong() * CoilMaxBitmapSidePx / height
    return reducedWidth < minOf(width, displayWidth)
}

/** Il `maxBitmapSize` predefinito di Coil 3. */
private const val CoilMaxBitmapSidePx = 4096
