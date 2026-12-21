package com.lorenzo.mangadownloader.data.network

import android.os.SystemClock
import android.util.Log
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Fa in anticipo la verifica anti-bot di Cloudflare delle fonti che la chiedono.
 *
 * La verifica passa da una WebView invisibile e dura oltre dieci secondi (12,4 s misurati per
 * Hasta Team, contro i 12 s di budget di una fonte nella ricerca). Se tocca alla ricerca
 * dell'utente farla, la rotella gira per tutto il budget e i risultati della fonte arrivano
 * comunque tardi. Qui invece la si fa in background: all'apertura dell'app e poi a intervalli
 * regolari finché resta in primo piano.
 *
 * Il ripetere è il modo di **rifarla quando scade**: il cookie `cf_clearance` dichiara un anno
 * di vita, ma per quanto Cloudflare lo accetti lo decide il sito, lato server, e dal client non
 * si vede. Una chiamata col cookie ancora buono costa una richiesta minuscola; con il cookie
 * scaduto Cloudflare risponde col challenge e [CloudflareInterceptor] rifà la verifica da solo.
 *
 * Una sola passata alla volta: se l'app torna in primo piano mentre la precedente sta ancora
 * aspettando la WebView, la seconda non parte.
 */
class CloudflareWarmup(
    /** Esegue la richiesta e restituisce lo status HTTP. */
    private val fetch: (url: String) -> Int,
) {
    constructor(client: OkHttpClient) : this({ url -> fetchStatus(client, url) })

    private val running = AtomicBoolean(false)

    /** `false` se un'altra passata era già in corso e questa è stata saltata. */
    suspend fun run(urls: List<String>): Boolean {
        if (urls.isEmpty() || !running.compareAndSet(false, true)) return false
        try {
            withContext(Dispatchers.IO) {
                urls.forEach { url ->
                    val startedAt = SystemClock.elapsedRealtime()
                    // Un fallimento qui non conta: la ricerca riproverà comunque per conto suo.
                    val outcome = runCatching { fetch(url) }
                    val elapsed = SystemClock.elapsedRealtime() - startedAt
                    outcome
                        .onSuccess { Log.i(TAG, "$url: HTTP $it in $elapsed ms") }
                        .onFailure { Log.w(TAG, "$url: fallito in $elapsed ms (${it.message})") }
                }
            }
        } finally {
            running.set(false)
        }
        return true
    }

    companion object {
        private const val TAG = "CloudflareWarmup"

        /**
         * Ogni quanto ripetere la passata con l'app in primo piano. Il "Challenge Passage" di
         * Cloudflare vale 30 minuti di default: a ogni scadenza la ricerca rischia di trovare
         * la verifica da fare al massimo per questo intervallo.
         */
        const val INTERVAL_MILLIS = 10 * 60_000L

        // Mai dalla cache: serve proprio la risposta del sito, challenge compreso.
        private fun fetchStatus(client: OkHttpClient, url: String): Int {
            val request = Request.Builder().url(url).cacheControl(CacheControl.FORCE_NETWORK).build()
            return client.newCall(request).execute().use { it.code }
        }
    }
}
