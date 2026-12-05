package com.lorenzo.mangadownloader

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Test

/** Referer delle copertine, che non ne hanno uno proprio. */
class ImageFallbackRefererTest {

    @Test
    fun imageOnASourceSite_getsThatSiteAsReferer() {
        assertEquals(
            "https://reader.hastateam.com/",
            imageFallbackReferer("https://reader.hastateam.com/storage/comics/x/cover.jpg?v=1".toHttpUrl()),
        )
    }

    @Test
    fun imageOnAnExternalCdn_keepsMangapill() {
        assertEquals(
            "https://mangapill.com/",
            imageFallbackReferer("https://cdn.readdetectiveconan.com/file/mangapill/i/1.jpg".toHttpUrl()),
        )
        // Finire con lo stesso nome non basta: deve essere un sottodominio.
        assertEquals(
            "https://mangapill.com/",
            imageFallbackReferer("https://nothastateam.com/a.jpg".toHttpUrl()),
        )
    }
}
