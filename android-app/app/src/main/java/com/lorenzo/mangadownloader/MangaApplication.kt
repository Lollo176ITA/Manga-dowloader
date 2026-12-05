package com.lorenzo.mangadownloader

import android.app.Application
import android.content.Context
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.transitionFactory
import com.lorenzo.mangadownloader.data.library.LibraryRepository
import com.lorenzo.mangadownloader.data.network.BrowserUserAgent
import com.lorenzo.mangadownloader.data.network.SharedHttpClient
import com.lorenzo.mangadownloader.data.report.CrashReporter
import com.lorenzo.mangadownloader.data.sources.MangaSourceRegistry
import com.lorenzo.mangadownloader.data.sources.RemoteSourceConfig
import com.lorenzo.mangadownloader.data.sources.MangaSourceCatalog
import com.lorenzo.mangadownloader.ui.theme.AppMotion
import okhttp3.HttpUrl
import okhttp3.Interceptor

class MangaApplication : Application(), SingletonImageLoader.Factory {

    /**
     * Istanze applicative uniche: condivise tra ViewModel e DownloadWorker così che
     * la TTL-cache di [LibraryRepository] sia coerente e non si ricreino registry/repo
     * a ogni uso. Lazy: costruite al primo accesso, non all'avvio del processo.
     */
    val libraryRepository: LibraryRepository by lazy { LibraryRepository(this) }
    val sourceRegistry: MangaSourceRegistry by lazy { MangaSourceRegistry(this, libraryRepository) }

    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this)
        BrowserUserAgent.install(this)
        RemoteSourceConfig.install(this)
    }

    override fun newImageLoader(context: Context): ImageLoader {
        // newBuilder() preserves the parent connection pool and HTTP cache,
        // so image requests reuse the same pool as the rest of the app.
        val okHttpClient = SharedHttpClient.get(this).newBuilder()
            .apply { interceptors().add(0, imageHeadersInterceptor()) }
            .build()

        return ImageLoader.Builder(context)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { okHttpClient }))
            }
            .transitionFactory(AppMotion.imageTransitionFactory)
            .build()
    }

    /**
     * Header delle immagini. Va **prima** degli interceptor del client condiviso: il cookie
     * della verifica Cloudflare vale solo con lo User-Agent con cui è stato ottenuto, quindi
     * quell'interceptor deve già vedere lo UA vero.
     */
    private fun imageHeadersInterceptor() = Interceptor { chain ->
        val original = chain.request()
        val builder = original.newBuilder()
            // Stesso UA di pagine e download: un sito che vede due browser diversi
            // dallo stesso IP ha un segnale in più per bloccare.
            .header("User-Agent", BrowserUserAgent.value)
            .header("Accept", "image/avif,image/webp,image/png,image/jpeg,*/*;q=0.8")
        // Non sovrascrivere un Referer già impostato per-immagine (es. le pagine
        // del reader in streaming, che usano l'URL della loro fonte).
        if (original.header("Referer") == null) {
            builder.header("Referer", imageFallbackReferer(original.url))
        }
        chain.proceed(builder.build())
    }
}

/**
 * Referer di un'immagine che non ne ha uno suo (copertine). Un'immagine sul dominio di una
 * fonte prende quel sito: Hasta Team rifiuta con 403 un Referer di un altro sito. Le altre
 * (i CDN esterni) prendono mangapill, dove serve per l'hotlink protection. Pura.
 */
internal fun imageFallbackReferer(
    url: HttpUrl,
    sourceDomains: List<String> = MangaSourceCatalog.specs.map { it.networkDomain },
): String {
    val host = url.host.lowercase()
    val onSourceSite = sourceDomains.any { host == it || host.endsWith(".$it") }
    return if (onSourceSite) "${url.scheme}://${url.host}/" else "https://mangapill.com/"
}

private fun Context.mangaApp(): MangaApplication? = applicationContext as? MangaApplication

/**
 * Registry condiviso dell'app, con fallback a un'istanza nuova se il [Context] non
 * appartiene a [MangaApplication] (es. test che usano un Application generico).
 */
fun sharedSourceRegistry(context: Context): MangaSourceRegistry =
    context.mangaApp()?.sourceRegistry ?: MangaSourceRegistry(context)

/** Repository di libreria condiviso dell'app, con lo stesso fallback. */
fun sharedLibraryRepository(context: Context): LibraryRepository =
    context.mangaApp()?.libraryRepository ?: LibraryRepository(context)
