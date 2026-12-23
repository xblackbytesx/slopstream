package com.xblackbytesx.slopstream.data

import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.net.InetAddress

class HttpRulesTest {
    private val server = MockWebServer()

    /** Every name is this machine, so a "public" host can be asked for without the network. */
    private val client = OkHttpClient.Builder()
        .dns(object : Dns { override fun lookup(hostname: String) = listOf(InetAddress.getByName("127.0.0.1")) })
        .withHttpRules()
        .build()

    @Before
    fun setUp() = server.start(InetAddress.getByName("127.0.0.1"), 0)

    @After
    fun tearDown() = server.close()

    private fun get(url: String) = client.newCall(Request.Builder().url(url).header("Cookie", "sid=secret").build()).execute().use { it.code }

    @Test
    fun plainHttpWorksAtHomeOnly() {
        server.enqueue(MockResponse.Builder().code(200).build())
        assertEquals(200, get("http://nas.local:${server.port}/"))
        server.takeRequest()
        try {
            get("http://slopstream.example.com:${server.port}/")
            fail("expected a refusal")
        } catch (e: IOException) {
            assertTrue(e.message!!.contains("plain http"))
        }
        assertEquals("nothing went out", 1, server.requestCount)
    }

    @Test
    fun aRedirectToAPublicHostOverPlainHttpIsRefusedToo() {
        server.enqueue(MockResponse.Builder().code(302).addHeader("Location", "http://elsewhere.example.com:${server.port}/").build())
        try {
            get("http://nas.local:${server.port}/")
            fail("expected a refusal")
        } catch (e: IOException) {
            assertEquals(1, server.requestCount)
        }
    }

    @Test
    fun aCookieStaysWithTheHostItWasMeantFor() {
        server.enqueue(MockResponse.Builder().code(302).addHeader("Location", "/moved").build())
        server.enqueue(MockResponse.Builder().code(302).addHeader("Location", "http://other.local:${server.port}/").build())
        server.enqueue(MockResponse.Builder().code(200).build())
        assertEquals(200, get("http://nas.local:${server.port}/"))
        assertEquals("sid=secret", server.takeRequest().headers["Cookie"])
        assertEquals("a redirect on the same host keeps it", "sid=secret", server.takeRequest().headers["Cookie"])
        assertNull(server.takeRequest().headers["Cookie"])
    }
}
