package com.lorenzo.mangadownloader.data.network

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.net.Uri
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.lorenzo.mangadownloader.R
import com.lorenzo.mangadownloader.data.model.UserFacingIOException
import com.lorenzo.mangadownloader.data.model.UserMessage
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response

/**
 * Cloudflare ha chiesto la verifica anti-bot e la WebView non l'ha superata (o non c'è una
 * WebView funzionante). Non si ritenta subito, perché ogni tentativo riaprirebbe la WebView,
 * ma il download può riprovare più tardi: spesso a qualche minuto di distanza passa.
 */
class CloudflareChallengeException(message: String, host: String) :
    UserFacingIOException(message, UserMessage(R.string.error_challenge, host))

/** Dove stanno i cookie della verifica: quelli della WebView, che li tiene anche su disco. */
interface ClearanceCookieStore {
    /** Header `Cookie` da mandare a [url], o `null` se non ce ne sono. */
    fun get(url: String): String?

    /** Salva i `Set-Cookie` di una risposta, così il cookie resta valido come in un browser. */
    fun save(url: String, setCookieHeaders: List<String>)
}

/** Risolve il challenge per [url]: `true` se ora c'è un `cf_clearance` diverso da [previous]. */
fun interface ChallengeSolver {
    fun solve(url: String, userAgent: String, previous: String?): Boolean
}

/**
 * Supera il challenge JavaScript di Cloudflare ("Just a moment..."), lo schema di Mihon.
 *
 * Cloudflare dà il challenge a qualunque client che non esegue JavaScript, quindi a OkHttp.
 * Quando arriva, una WebView invisibile apre lo stesso URL con lo **stesso User-Agent**
 * (il cookie `cf_clearance` vale solo per quello), il JavaScript di Cloudflare gira e lascia
 * il cookie; la richiesta riparte con quel cookie.
 *
 * Tocca solo gli host che hanno già risposto col challenge: le altre fonti non mandano né
 * ricevono cookie, come prima, e non caricano la WebView.
 */
class CloudflareInterceptor(
    private val cookies: ClearanceCookieStore,
    private val solver: ChallengeSolver,
    /**
     * UA con cui parlare agli host protetti: quello vero della WebView. Uno UA desktop dentro
     * una WebView Android (che nei client hints e in `navigator` si dichiara Android) non
     * supera il challenge; e il cookie vale solo con lo UA con cui è stato ottenuto.
     */
    private val challengeUserAgent: () -> String?,
    private val isMainThread: () -> Boolean = { Looper.myLooper() == Looper.getMainLooper() },
) : Interceptor {

    private val protectedHosts: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** Una WebView alla volta: richieste parallele allo stesso sito aspettano la prima. */
    private val solveLock = Any()

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val host = original.url.host
        val url = original.url.toString()
        val request = if (host in protectedHosts) forProtectedHost(original) else original
        val response = chain.proceed(request)
        if (host in protectedHosts) saveCookies(url, response)

        // Dal main thread non si può aspettare la WebView, che gira proprio lì.
        if (!isCloudflareChallenge(response) || isMainThread()) return response
        response.close()
        protectedHosts += host

        val userAgent = userAgentFor(original)
        var sent = cookieValue(request.header("Cookie"), CF_CLEARANCE)
        var solverTried = false
        while (true) {
            val ready = synchronized(solveLock) {
                val stored = cookieValue(storedCookies(url), CF_CLEARANCE)
                when {
                    // Un'altra richiesta l'ha appena risolto, o c'è un cookie salvato in una
                    // sessione precedente che questa richiesta non ha ancora provato.
                    stored != null && stored != sent -> true
                    solverTried -> false
                    else -> {
                        solverTried = true
                        solver.solve(url, userAgent, stored)
                    }
                }
            }
            if (!ready) throw challengeFailed(host)

            val retry = forProtectedHost(original)
            val retried = chain.proceed(retry)
            saveCookies(url, retried)
            if (!isCloudflareChallenge(retried)) return retried
            retried.close()
            // Il cookie provato non basta più (scaduto): al giro dopo tocca alla WebView.
            sent = cookieValue(retry.header("Cookie"), CF_CLEARANCE)
        }
    }

    private fun userAgentFor(request: Request): String =
        runCatching(challengeUserAgent).getOrNull()
            ?: request.header("User-Agent")
            ?: BrowserUserAgent.value

    /** Lo UA della WebView e i cookie della verifica: le due cose che Cloudflare confronta. */
    private fun forProtectedHost(request: Request): Request {
        val builder = request.newBuilder().header("User-Agent", userAgentFor(request))
        mergeCookieHeaders(request.header("Cookie"), storedCookies(request.url.toString()))
            ?.let { builder.header("Cookie", it) }
        return builder.build()
    }

    // I cookie passano dalla WebView, che può mancare o essere in aggiornamento: senza, la
    // richiesta prosegue comunque (al massimo Cloudflare richiederà la verifica).
    private fun storedCookies(url: String): String? =
        runCatching { cookies.get(url) }
            .onFailure { Log.w(TAG, "Cookie non leggibili per $url", it) }
            .getOrNull()

    private fun saveCookies(url: String, response: Response) {
        val setCookies = response.headers("Set-Cookie")
        if (setCookies.isEmpty()) return
        runCatching { cookies.save(url, setCookies) }
            .onFailure { Log.w(TAG, "Cookie non salvati per $url", it) }
    }

    private fun challengeFailed(host: String) = CloudflareChallengeException(
        "$host chiede una verifica anti-bot che l'app non è riuscita a superare. Riprova tra poco.",
        host,
    )

    companion object {
        const val CF_CLEARANCE = "cf_clearance"
        private const val TAG = "CloudflareInterceptor"
    }
}

/**
 * È la pagina di verifica di Cloudflare? `Cf-Mitigated: challenge` è l'header che Cloudflare
 * mette apposta su queste risposte: un 403 qualunque di un sito dietro Cloudflare non lo ha.
 */
internal fun isCloudflareChallenge(response: Response): Boolean =
    isCloudflareChallenge(response.code, response.header("Server"), response.header("Cf-Mitigated"))

/** Pura. */
internal fun isCloudflareChallenge(code: Int, server: String?, mitigated: String?): Boolean =
    (code == 403 || code == 503) &&
        server?.startsWith("cloudflare", ignoreCase = true) == true &&
        mitigated.equals("challenge", ignoreCase = true)

/** Valore del cookie [name] in un header `Cookie` (`a=1; b=2`). Pura. */
internal fun cookieValue(cookieHeader: String?, name: String): String? =
    cookieHeader?.split(';')
        ?.map(String::trim)
        ?.firstOrNull { it.startsWith("$name=") }
        ?.substringAfter('=')
        ?.takeIf(String::isNotEmpty)

/** Unisce due header `Cookie`; a parità di nome vince [stored], che è il più recente. Pura. */
internal fun mergeCookieHeaders(existing: String?, stored: String?): String? {
    val pairs = linkedMapOf<String, String>()
    for (header in listOf(existing, stored)) {
        header?.split(';')
            ?.map(String::trim)
            ?.filter { '=' in it }
            ?.forEach { pairs[it.substringBefore('=')] = it }
    }
    return pairs.values.joinToString("; ").ifEmpty { null }
}

/**
 * Cookie della WebView di sistema. `CookieManager` carica la WebView: si apre al primo host
 * protetto, mai prima, e se la WebView manca o si sta aggiornando semplicemente non c'è.
 */
object WebViewCookieStore : ClearanceCookieStore {
    private val manager: CookieManager? by lazy { runCatching { CookieManager.getInstance() }.getOrNull() }

    override fun get(url: String): String? = manager?.getCookie(url)

    override fun save(url: String, setCookieHeaders: List<String>) {
        val manager = manager ?: return
        setCookieHeaders.forEach { manager.setCookie(url, it) }
    }
}

/**
 * Apre [url][solve] in una WebView mai mostrata e aspetta che compaia un `cf_clearance` nuovo.
 * Il challenge di Hasta Team si risolve da solo in pochi secondi; se ne servisse uno da
 * cliccare, qui scade il tempo e la richiesta fallisce con [CloudflareChallengeException].
 */
class WebViewChallengeSolver(context: Context) : ChallengeSolver {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    /** UA nativo della WebView, letto una volta (caricarla costa) e solo al primo host protetto. */
    val userAgent: String? by lazy { runCatching { WebSettings.getDefaultUserAgent(appContext) }.getOrNull() }

    @SuppressLint("SetJavaScriptEnabled")
    override fun solve(url: String, userAgent: String, previous: String?): Boolean {
        val manager = runCatching { CookieManager.getInstance() }.getOrNull() ?: return false
        fun cleared() = cookieValue(manager.getCookie(url), CloudflareInterceptor.CF_CLEARANCE)
            .let { it != null && it != previous }

        val startedAt = SystemClock.elapsedRealtime()
        val done = CountDownLatch(1)
        var webView: WebView? = null // letto e scritto solo sul main thread
        val poll = object : Runnable {
            override fun run() {
                if (cleared()) done.countDown() else mainHandler.postDelayed(this, POLL_MILLIS)
            }
        }
        mainHandler.post {
            try {
                val view = WebView(appContext)
                webView = view
                view.settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    // Di solito è già il suo: lo si impone solo se l'interceptor ne usa un altro.
                    if (userAgentString != userAgent) userAgentString = userAgent
                }
                manager.setAcceptCookie(true)
                manager.setAcceptThirdPartyCookies(view, true)
                view.webViewClient = WebViewClient()
                view.loadUrl(url)
                mainHandler.postDelayed(poll, POLL_MILLIS)
            } catch (_: Throwable) {
                // WebView assente o in aggiornamento: niente da fare.
                done.countDown()
            }
        }
        try {
            done.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
        mainHandler.post {
            mainHandler.removeCallbacks(poll)
            webView?.run {
                stopLoading()
                destroy()
            }
            webView = null
            manager.flush()
        }
        val solved = cleared()
        Log.i(TAG, "Verifica di ${Uri.parse(url).host}: ${if (solved) "superata" else "fallita"} in ${SystemClock.elapsedRealtime() - startedAt} ms")
        return solved
    }

    private companion object {
        const val TAG = "CloudflareSolver"
        const val POLL_MILLIS = 300L
        const val TIMEOUT_SECONDS = 25L
    }
}
