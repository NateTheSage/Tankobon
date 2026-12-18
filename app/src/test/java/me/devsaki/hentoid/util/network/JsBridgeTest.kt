package me.devsaki.hentoid.util.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class JsBridgeTest {

    @Test
    fun `bridges are offered to the site's domains and their subdomains over https only`() {
        val rules = JsBridge.originRules(
            JsBridge.siteDomains("https://www.pixiv.net/", listOf(".pixiv.net", "NHentai.net"))
        )
        assertEquals(
            setOf(
                "https://pixiv.net", "https://*.pixiv.net",
                "https://nhentai.net", "https://*.nhentai.net"
            ),
            rules
        )
    }

    @Test
    fun `anything that isn't a plain domain is left out`() {
        val rules = JsBridge.originRules(
            listOf("", ".", "*", "localhost", "evil.com/path", "a b.com", "http://x.com", "*.y.com")
        )
        assertTrue(rules.isEmpty())
    }
}
