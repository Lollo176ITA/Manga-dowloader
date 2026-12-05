package com.lorenzo.mangadownloader.data.network

import com.lorenzo.mangadownloader.data.sources.RemoteSourceConfig
import com.lorenzo.mangadownloader.data.sources.SourceMaintenanceException
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.URI
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.jsoup.Jsoup
import org.jsoup.nodes.Document

/**
 * Il server ha risposto, ma con uno stato non-2xx. Resta una [IOException] (e il messaggio resta
 * "HTTP <codice> …") così chi già la gestiva continua a farlo; il [code] serve a distinguere
 * un guasto passeggero da una risposta che non cambierà riprovando.
 */
class HttpStatusException(val code: Int, message: String) : IOException(message)

/**
 * La risposta supera [MangaNetworkClient.MAX_RESPONSE_BYTES]: una pagina manga pesa pochi MB,
 * quindi è un server rotto o ostile. Riprovare non serve.
 */
class ResponseTooLargeException(message: String) : IOException(message)

/**
 * Ha senso riprovare più tardi? No per i 4xx (capitolo rimosso, accesso negato): ritentare un
 * 404 lascia solo il download "in corso" per minuti prima di dire che è fallito. Fanno eccezione
 * 408 (timeout) e 429 (troppe richieste), che passano da soli. Errori di rete e 5xx: sì.
 */
fun isWorthRetrying(error: IOException): Boolean {
    if (generateSequence<Throwable>(error) { it.cause }
            .any { it is SourceMaintenanceException || it is ResponseTooLargeException }
    ) {
        return false
    }
    val status = generateSequence<Throwable>(error) { it.cause }
        .filterIsInstance<HttpStatusException>()
        .firstOrNull()
        ?.code
        ?: return true
    return status !in 400..499 || status == 408 || status == 429
}

class MangaNetworkClient(
    private val httpClient: OkHttpClient,
) {
    fun fetchDocument(
        url: String,
        headers: Map<String, String> = emptyMap(),
    ): Document {
        return Jsoup.parse(fetchString(url, headers), url)
    }

    fun fetchString(
        url: String,
        headers: Map<String, String> = emptyMap(),
    ): String {
        val request = buildRequest(
            url = url,
            defaultHeaders = DEFAULT_DOCUMENT_HEADERS,
            headers = headers,
        )
        return executeSuccessful(request, "su $url") { response ->
            // Se la fonte ha traslocato, i link della pagina tornano al dominio salvato.
            RemoteSourceConfig.current.toSavedDomains(response.body.string())
        }
    }

    fun fetchBytes(
        url: String,
        referer: String? = null,
        headers: Map<String, String> = emptyMap(),
    ): ByteArray {
        val request = buildRequest(url, referer, headers = headers)
        return executeSuccessful(request, "scaricando $url") { response ->
            val buffer = ByteArrayOutputStream()
            copyLimited(response, buffer, url)
            buffer.toByteArray()
        }
    }

    /**
     * Scarica [url] scrivendo il corpo della risposta direttamente su [sink] a blocchi, senza
     * mai materializzare l'intera immagine in memoria (a differenza di [fetchBytes]). Usato
     * dalla cache dello streaming reader, dove tenere in RAM un capitolo intero causava picchi
     * di heap. Sincrono: chiamato da thread IO. Non chiude [sink] (lo gestisce il chiamante).
     */
    fun fetchToStream(
        url: String,
        sink: OutputStream,
        referer: String? = null,
        headers: Map<String, String> = emptyMap(),
    ) {
        val request = buildRequest(url, referer, headers = headers)
        executeSuccessful(request, "scaricando $url") { response ->
            copyLimited(response, sink, url)
        }
    }

    fun absolutize(baseUrl: String, value: String): String {
        return URI(baseUrl).resolve(value).toString()
    }

    private fun buildRequest(
        url: String,
        referer: String? = null,
        defaultHeaders: Map<String, String> = emptyMap(),
        headers: Map<String, String> = emptyMap(),
    ): Request = Request.Builder()
        .url(url)
        .header("User-Agent", BrowserUserAgent.value)
        .apply {
            referer?.trim()
                ?.takeIf(String::isNotBlank)
                ?.let { header("Referer", it) }
            defaultHeaders.forEach { (name, value) ->
                if (name !in headers) header(name, value)
            }
            headers.forEach { (name, value) -> header(name, value) }
        }
        .build()

    /** Copia il corpo su [sink] fermandosi oltre [MAX_RESPONSE_BYTES], dichiarati o reali. */
    private fun copyLimited(response: Response, sink: OutputStream, url: String) {
        val declared = response.body.contentLength()
        if (declared > MAX_RESPONSE_BYTES) throw tooLarge(url)
        response.body.byteStream().use { input -> copyAtMost(input, sink, url) }
    }

    private fun copyAtMost(input: InputStream, sink: OutputStream, url: String) {
        val chunk = ByteArray(DEFAULT_BUFFER_SIZE)
        var total = 0L
        while (true) {
            val read = input.read(chunk)
            if (read < 0) return
            total += read
            if (total > MAX_RESPONSE_BYTES) throw tooLarge(url)
            sink.write(chunk, 0, read)
        }
    }

    private fun tooLarge(url: String) =
        ResponseTooLargeException("File oltre ${MAX_RESPONSE_BYTES / (1024 * 1024)} MB: $url")

    private inline fun <T> executeSuccessful(
        request: Request,
        errorContext: String,
        readBody: (Response) -> T,
    ): T {
        RemoteSourceConfig.current.maintenanceMessageForHost(request.url.host)
            ?.let { throw SourceMaintenanceException(it) }
        return executeWithConnectionRetry(request).use { response ->
            if (!response.isSuccessful) {
                throw HttpStatusException(response.code, "HTTP ${response.code} $errorContext")
            }
            readBody(response)
        }
    }

    /**
     * Esegue la richiesta ritentando **solo** gli errori di trasporto (timeout,
     * connessione, reset): le risposte HTTP non-2xx non passano di qui, quindi un
     * 404 non viene ritentato. Sincrono: chiamato da thread IO/worker, mai dal main.
     */
    private fun executeWithConnectionRetry(request: Request): Response {
        var lastError: IOException? = null
        repeat(MAX_ATTEMPTS) { attempt ->
            try {
                return httpClient.newCall(request).execute()
            } catch (e: CloudflareChallengeException) {
                // La WebView ci ha già provato: un altro giro la riaprirebbe e basta.
                throw e
            } catch (e: IOException) {
                lastError = e
                if (attempt < MAX_ATTEMPTS - 1) {
                    try {
                        Thread.sleep(RETRY_BACKOFF_MS * (attempt + 1))
                    } catch (interrupted: InterruptedException) {
                        Thread.currentThread().interrupt()
                        throw e
                    }
                }
            }
        }
        throw lastError ?: IOException("Richiesta di rete fallita: ${request.url}")
    }

    companion object {
        /** Tetto per pagine e copertine: le più pesanti stanno sotto i 10 MB. */
        const val MAX_RESPONSE_BYTES = 50L * 1024 * 1024
        private const val MAX_ATTEMPTS = 3
        private const val RETRY_BACKOFF_MS = 400L

        private val DEFAULT_DOCUMENT_HEADERS = mapOf(
            "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,image/webp,*/*;q=0.8",
            "Accept-Language" to "it,en;q=0.8",
        )
    }
}
