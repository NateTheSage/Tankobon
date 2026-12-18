package me.devsaki.hentoid.util.network

import androidx.test.core.app.ApplicationProvider
import me.devsaki.hentoid.util.Settings
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CleartextPolicyTest {

    private val requested = ArrayList<String>()

    // Answers every request locally, records the URL it was asked for
    private val fakeServer = Interceptor { chain ->
        requested.add(chain.request().url.toString())
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
            .code(200).message("OK").body("".toResponseBody()).build()
    }

    private val client = OkHttpClient.Builder()
        .addInterceptor(CleartextPolicy.upgradeInterceptor)
        .addInterceptor(fakeServer)
        .build()

    @Before
    fun setUp() {
        Settings.init(ApplicationProvider.getApplicationContext())
        Settings.lrrEndpoint = ""
        requested.clear()
    }

    private fun get(url: String) =
        client.newCall(Request.Builder().url(url).build()).execute().close()

    @Test
    fun `internet requests are upgraded to HTTPS`() {
        get("http://i.example.com/galleries/1/1.avif")
        get("https://i.example.com/galleries/1/2.avif")
        assertEquals(
            listOf(
                "https://i.example.com/galleries/1/1.avif",
                "https://i.example.com/galleries/1/2.avif"
            ), requested
        )
    }

    @Test
    fun `local network and the LRR server keep HTTP`() {
        Settings.lrrEndpoint = "lrr.example.net:3000"
        get("http://192.168.1.20:3000/api/info")
        get("http://lrr.example.net:3000/api/info")
        get("http://nas.local/x")
        assertTrue(requested.all { it.startsWith("http://") })
    }

    @Test
    fun `local hosts`() {
        listOf("localhost", "127.0.0.1", "10.0.0.2", "172.16.5.4", "192.168.0.1",
            "169.254.1.1", "nas.local", "box.lan", "[fd12::1]", "[fe80::1]", "[::1]")
            .forEach { assertTrue(it, CleartextPolicy.isLocalHost(it)) }
        listOf("example.com", "8.8.8.8", "172.32.0.1", "[2001:db8::1]", "local.example.com")
            .forEach { assertFalse(it, CleartextPolicy.isLocalHost(it)) }
    }

    @Test
    fun `remaining cleartext requests are blocked`() {
        assertFalse(CleartextPolicy.isCleartextAllowed("http://example.com/".toHttpUrl()))
        val blocking = OkHttpClient.Builder()
            .addInterceptor(CleartextPolicy.blockInterceptor)
            .addInterceptor(fakeServer)
            .build()
        var blocked = false
        try {
            blocking.newCall(Request.Builder().url("http://example.com/").build()).execute()
        } catch (_: java.io.IOException) {
            blocked = true
        }
        assertTrue(blocked)
        assertTrue(requested.isEmpty())
    }
}
