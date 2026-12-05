package com.lorenzo.mangadownloader.data.network

import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Challenge di Cloudflare: la WebView è finta, qui conta cosa fa l'interceptor intorno. */
class CloudflareInterceptorTest {

    private class FakeCookies : ClearanceCookieStore {
        val jar = mutableMapOf<String, String>()
        override fun get(url: String): String? =
            jar.entries.joinToString("; ") { "${it.key}=${it.value}" }.ifEmpty { null }

        override fun save(url: String, setCookieHeaders: List<String>) {
            setCookieHeaders.forEach {
                val pair = it.substringBefore(';')
                jar[pair.substringBefore('=')] = pair.substringAfter('=')
            }
        }
    }

    /** Il "sito": passa solo con un `cf_clearance` che sta in [valid]. */
    private class FakeSite(var valid: Set<String?>) {
        val requests = mutableListOf<Request>()
        fun respond(request: Request): Response {
            requests += request
            val clearance = cookieValue(request.header("Cookie"), "cf_clearance")
            val builder = Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .header("Server", "cloudflare")
            return if (clearance in valid) {
                builder.code(200).message("OK").body("""{"comics":[]}""".toResponseBody()).build()
            } else {
                builder.code(403).message("Forbidden")
                    .header("Cf-Mitigated", "challenge")
                    .body("Just a moment...".toResponseBody())
                    .build()
            }
        }
    }

    private fun client(
        site: FakeSite,
        cookies: ClearanceCookieStore,
        solver: ChallengeSolver,
        mainThread: Boolean = false,
        webViewUserAgent: String? = null,
    ) = OkHttpClient.Builder()
        .addInterceptor(
            CloudflareInterceptor(cookies, solver, { webViewUserAgent }, isMainThread = { mainThread }),
        )
        .addInterceptor { chain -> site.respond(chain.request()) }
        .build()

    private fun get(client: OkHttpClient, url: String = URL) = client.newCall(
        Request.Builder().url(url).header("User-Agent", UA).build(),
    ).execute()

    @Test
    fun challenge_isSolvedInTheWebView_andTheRequestRepeatedWithTheCookie() {
        val site = FakeSite(valid = setOf("ok"))
        val cookies = FakeCookies()
        val solverCalls = mutableListOf<String>()
        val solver = ChallengeSolver { url, userAgent, _ ->
            solverCalls += "$url $userAgent"
            cookies.jar["cf_clearance"] = "ok"
            true
        }

        get(client(site, cookies, solver)).use { assertEquals(200, it.code) }

        // Stesso UA della richiesta: il cookie vale solo per quello.
        assertEquals(listOf("$URL $UA"), solverCalls)
        assertEquals("cf_clearance=ok", site.requests.last().header("Cookie"))
    }

    @Test
    fun protectedHosts_getTheWebViewUserAgent_inTheWebViewAndInTheRequests() {
        val site = FakeSite(valid = setOf("ok"))
        val cookies = FakeCookies()
        val solverAgents = mutableListOf<String>()
        val solver = ChallengeSolver { _, userAgent, _ ->
            solverAgents += userAgent
            cookies.jar["cf_clearance"] = "ok"
            true
        }

        get(client(site, cookies, solver, webViewUserAgent = "WebView UA")).close()

        assertEquals(listOf("WebView UA"), solverAgents)
        assertEquals(listOf(UA, "WebView UA"), site.requests.map { it.header("User-Agent") })
    }

    @Test
    fun afterTheFirstChallenge_theCookieIsSentRightAway() {
        val site = FakeSite(valid = setOf("ok"))
        val cookies = FakeCookies()
        val solver = ChallengeSolver { _, _, _ -> cookies.jar["cf_clearance"] = "ok"; true }
        val client = client(site, cookies, solver)

        get(client).close()
        site.requests.clear()
        get(client, "https://reader.example.com/api/comics/x").use { assertEquals(200, it.code) }

        assertEquals(1, site.requests.size)
    }

    @Test
    fun aCookieSavedEarlier_isTriedBeforeOpeningTheWebView() {
        val site = FakeSite(valid = setOf("saved"))
        val cookies = FakeCookies().apply { jar["cf_clearance"] = "saved" }
        var solverCalls = 0
        val solver = ChallengeSolver { _, _, _ -> solverCalls++; false }

        get(client(site, cookies, solver)).use { assertEquals(200, it.code) }

        assertEquals(0, solverCalls)
    }

    @Test
    fun anExpiredSavedCookie_fallsBackToTheWebView() {
        val site = FakeSite(valid = setOf("fresh"))
        val cookies = FakeCookies().apply { jar["cf_clearance"] = "expired" }
        val previous = mutableListOf<String?>()
        val solver = ChallengeSolver { _, _, old ->
            previous += old
            cookies.jar["cf_clearance"] = "fresh"
            true
        }

        get(client(site, cookies, solver)).use { assertEquals(200, it.code) }

        assertEquals(listOf<String?>("expired"), previous)
    }

    @Test
    fun aChallengeTheWebViewCannotPass_failsWithoutLooping() {
        val site = FakeSite(valid = emptySet())
        val cookies = FakeCookies()
        var solverCalls = 0
        val solver = ChallengeSolver { _, _, _ ->
            solverCalls++
            cookies.jar["cf_clearance"] = "rejected"
            true
        }

        assertThrows(CloudflareChallengeException::class.java) { get(client(site, cookies, solver)) }
        assertEquals(1, solverCalls)
        assertEquals(2, site.requests.size)
    }

    @Test
    fun onTheMainThread_theChallengeIsReturnedAsIs() {
        val site = FakeSite(valid = emptySet())
        var solverCalls = 0
        val solver = ChallengeSolver { _, _, _ -> solverCalls++; true }

        get(client(site, FakeCookies(), solver, mainThread = true)).use { assertEquals(403, it.code) }
        assertEquals(0, solverCalls)
    }

    @Test
    fun hostsWithoutAChallenge_getNoCookies() {
        val site = FakeSite(valid = setOf(null))
        val cookies = FakeCookies().apply { jar["cf_clearance"] = "other-site" }

        get(client(site, cookies, ChallengeSolver { _, _, _ -> true })).use { assertEquals(200, it.code) }

        assertNull(site.requests.single().header("Cookie"))
    }

    @Test
    fun onlyCloudflaresChallengeHeader_counts() {
        assertTrue(isCloudflareChallenge(403, "cloudflare", "challenge"))
        assertTrue(isCloudflareChallenge(503, "cloudflare", "Challenge"))
        // Un 403 qualunque, anche da Cloudflare, è un accesso negato e basta.
        assertFalse(isCloudflareChallenge(403, "cloudflare", null))
        assertFalse(isCloudflareChallenge(403, "nginx", "challenge"))
        assertFalse(isCloudflareChallenge(200, "cloudflare", "challenge"))
    }

    @Test
    fun cookieHeaders_areMergedWithTheStoredOnesWinning() {
        assertEquals("a=1; cf_clearance=new", mergeCookieHeaders("a=1; cf_clearance=old", "cf_clearance=new"))
        assertNull(mergeCookieHeaders(null, null))
        assertEquals("new", cookieValue("a=1; cf_clearance=new", "cf_clearance"))
        assertNull(cookieValue("a=1", "cf_clearance"))
    }

    private companion object {
        const val URL = "https://reader.example.com/api/comics"
        const val UA = "Mozilla/5.0 Test"
    }
}
