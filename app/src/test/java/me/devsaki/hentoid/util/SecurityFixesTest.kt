package me.devsaki.hentoid.util

import me.devsaki.hentoid.activities.sources.isHostInDomains
import me.devsaki.hentoid.util.file.safeExtension
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityFixesTest {

    @Test
    fun `extensions from untrusted paths are plain`() {
        assertEquals("png", safeExtension("folder/page01.PNG"))
        assertEquals("jpeg", safeExtension("a.b/c.jpeg"))
        assertEquals("bin", safeExtension("x.png/../../../databases/evil"))
        assertEquals("bin", safeExtension("pic.png/.."))
        assertEquals("bin", safeExtension("noextension"))
        assertEquals("bin", safeExtension("evil.p\u0000ng"))
        assertEquals("bin", safeExtension("toolong.abcdefgh"))
        assertEquals("webp", safeExtension("dir\\\\sub\\\\pic.webp"))
    }

    @Test
    fun `restricted domains match the domain and its subdomains only`() {
        val domains = listOf("nhentai.net", ".exhentai.org")
        assertTrue(isHostInDomains("nhentai.net", domains))
        assertTrue(isHostInDomains("i3.nhentai.net", domains))
        assertTrue(isHostInDomains("NHENTAI.NET", domains))
        assertTrue(isHostInDomains("exhentai.org", domains))
        assertTrue(isHostInDomains("s.exhentai.org", domains))
        assertFalse(isHostInDomains("nhentai.net.evil.example", domains))
        assertFalse(isHostInDomains("evilnhentai.net", domains))
        assertFalse(isHostInDomains("example.com", domains))
        assertFalse(isHostInDomains("example.com", listOf("", ".")))
    }
}
