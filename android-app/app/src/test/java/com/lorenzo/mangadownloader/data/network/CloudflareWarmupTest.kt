package com.lorenzo.mangadownloader.data.network

import com.lorenzo.mangadownloader.data.sources.MangaSourceCatalog
import com.lorenzo.mangadownloader.data.sources.MangaSourceIds
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Robolectric solo per `Log` e `SystemClock`. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class CloudflareWarmupTest {

    @Test
    fun run_chiamaTuttiGliUrlEUnFallimentoNonFermaGliAltri() = runBlocking {
        val called = mutableListOf<String>()
        val warmup = CloudflareWarmup { url ->
            called += url
            if (url == "a") throw IOException("giù")
            200
        }
        assertTrue(warmup.run(listOf("a", "b")))
        assertEquals(listOf("a", "b"), called)
    }

    @Test
    fun run_unaPassataInCorsoFaSaltareLaSeconda() = runBlocking {
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        var calls = 0
        val warmup = CloudflareWarmup {
            calls++
            started.countDown()
            // Come la WebView della verifica: la prima passata resta appesa.
            release.await(5, TimeUnit.SECONDS)
            200
        }
        val first = async(Dispatchers.IO) { warmup.run(listOf("a")) }
        assertTrue(started.await(5, TimeUnit.SECONDS))
        assertFalse(warmup.run(listOf("a")))
        release.countDown()
        assertTrue(first.await())
        assertEquals(1, calls)
        // Finita la prima, si può ripartire.
        assertTrue(warmup.run(listOf("a")))
    }

    @Test
    fun run_listaVuotaNonFaNulla() = runBlocking {
        assertFalse(CloudflareWarmup { error("non deve chiamare") }.run(emptyList()))
    }

    @Test
    fun soloHastaTeamHaUnUrlDiRiscaldamento() {
        val withWarmup = MangaSourceCatalog.specs
            .filter { it.cloudflareWarmupUrl != null }
            .map { it.descriptor.id }
        assertEquals(listOf(MangaSourceIds.HASTA_TEAM), withWarmup)
    }
}
