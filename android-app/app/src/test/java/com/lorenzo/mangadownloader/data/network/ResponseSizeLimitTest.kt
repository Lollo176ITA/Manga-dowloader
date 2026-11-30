package com.lorenzo.mangadownloader.data.network

import java.io.ByteArrayOutputStream
import java.io.OutputStream
import okhttp3.MediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.BufferedSource
import okio.Source
import okio.Timeout
import okio.buffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

/** Tetto di [MangaNetworkClient.MAX_RESPONSE_BYTES] su pagine e copertine. */
class ResponseSizeLimitTest {

    @Test
    fun smallResponse_isReadWhole() {
        val bytes = ByteArray(1024) { it.toByte() }
        val client = clientReturning { bytes.toResponseBody() }

        assertArrayEquals(bytes, client.fetchBytes(URL))
    }

    @Test
    fun declaredLengthOverTheLimit_failsBeforeReading() {
        val client = clientReturning { endlessBody(declaredLength = MangaNetworkClient.MAX_RESPONSE_BYTES + 1) }

        assertThrows(ResponseTooLargeException::class.java) { client.fetchBytes(URL) }
    }

    @Test
    fun undeclaredLength_stopsOnceTheLimitIsPassed() {
        val client = clientReturning { endlessBody(declaredLength = -1) }
        val written = CountingStream()

        assertThrows(ResponseTooLargeException::class.java) {
            client.fetchToStream(URL, sink = written)
        }
        assertFalse(written.count > MangaNetworkClient.MAX_RESPONSE_BYTES)
    }

    @Test
    fun tooLarge_isNotWorthRetrying() {
        assertFalse(isWorthRetrying(ResponseTooLargeException("troppo grande")))
    }

    private fun clientReturning(body: () -> ResponseBody): MangaNetworkClient {
        val http = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(body())
                    .build()
            }
            .build()
        return MangaNetworkClient(http)
    }

    /** Corpo di zeri senza fine: il test non tiene 50 MB in memoria. */
    private fun endlessBody(declaredLength: Long): ResponseBody = object : ResponseBody() {
        override fun contentType(): MediaType? = null
        override fun contentLength(): Long = declaredLength
        override fun source(): BufferedSource = object : Source {
            override fun read(sink: Buffer, byteCount: Long): Long {
                sink.write(ByteArray(byteCount.coerceAtMost(8192L).toInt()))
                return byteCount.coerceAtMost(8192L)
            }
            override fun timeout(): Timeout = Timeout.NONE
            override fun close() = Unit
        }.buffer()
    }

    private class CountingStream : OutputStream() {
        var count = 0L
        override fun write(b: Int) { count += 1 }
        override fun write(b: ByteArray, off: Int, len: Int) { count += len }
    }

    private companion object {
        const val URL = "https://example.test/page.jpg"
    }
}
