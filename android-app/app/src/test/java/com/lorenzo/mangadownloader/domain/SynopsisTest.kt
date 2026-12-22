package com.lorenzo.mangadownloader.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SynopsisTest {

    @Test
    fun plainSynopsis_handlesNullAndEntities() {
        assertNull(plainSynopsis(null))
        assertNull(plainSynopsis("   "))
        assertEquals(
            "Tom & Jerry \"say\" hi",
            plainSynopsis("Tom &amp; Jerry &quot;say&quot; hi"),
        )
        // Una sola decodifica: un'entità scritta come testo resta testo, non diventa un tag.
        assertEquals("a &lt;b&gt; c", plainSynopsis("a &amp;lt;b&amp;gt; c"))
        assertEquals("L'eroe", plainSynopsis("L&#39;eroe"))
    }

    @Test
    fun plainSynopsis_cleansMangapillText() {
        // Testo reale di Mangapill: a capo HTML con righe vuote in mezzo ed entità.
        assertEquals(
            "Eizo's skills are overpowered.\n\n(Source: J-Novel Club)",
            plainSynopsis("Eizo&#39;s skills are overpowered.<br/>\n<br/>\n(Source: J-Novel Club)"),
        )
    }
}
