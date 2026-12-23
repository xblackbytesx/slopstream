package com.xblackbytesx.slopstream.data

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.xblackbytesx.slopstream.data.importer.LanImportServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetAddress
import java.net.Socket
import java.net.URI
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit

/** The page a phone sends things to a TV with, over real sockets. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class LanImportServerTest {
    private val got = CopyOnWriteArrayList<String>()
    private val scope = CoroutineScope(SupervisorJob())
    private val server = LanImportServer(ApplicationProvider.getApplicationContext(), page = "the page") { bytes ->
        got += bytes.decodeToString()
        "ok"
    }
    private val client = OkHttpClient.Builder().callTimeout(5, TimeUnit.SECONDS).build()
    private lateinit var address: String

    @Before
    fun setUp() {
        address = server.listen(scope, InetAddress.getByName("127.0.0.1"))
    }

    @After
    fun tearDown() {
        server.stop()
        scope.cancel()
    }

    private fun upload(text: String, vararg headers: Pair<String, String>): Pair<Int, String> {
        val b = Request.Builder().url("$address/upload").post(text.toRequestBody())
        headers.forEach { (k, v) -> b.header(k, v) }
        return client.newCall(b.build()).execute().use { it.code to it.body.string() }
    }

    @Test
    fun servesItsPageAndTakesAnUploadFromIt() {
        assertEquals("the page", client.newCall(Request.Builder().url(address).build()).execute().use { it.body.string() })
        assertEquals(200 to "ok", upload("UC1", "Origin" to address))
        assertEquals(listOf("UC1"), got)
    }

    @Test
    fun anotherWebsiteInTheSameBrowserCannotUpload() {
        assertEquals(403, upload("bad", "Origin" to "https://evil.example").first)
        // Its own name pointed at this address (DNS rebinding).
        assertEquals(403, upload("bad", "Host" to "evil.example:8765").first)
        assertTrue(got.isEmpty())
    }

    @Test
    fun aConnectionThatHangsOrBreaksDoesNotStopTheNext() {
        val uri = URI(address)
        Socket(uri.host, uri.port).use {
            // Says nothing: a browser's spare connection.
            Socket(uri.host, uri.port).apply {
                setSoLinger(true, 0)
                getOutputStream().write("POST /upload HTTP/1.1\r\nHost: ${uri.authority}\r\nContent-Length: 100\r\n\r\nhalf".toByteArray())
                close()
            }
            assertEquals(200 to "ok", upload("whole"))
        }
        assertEquals("half an upload is not imported", listOf("whole"), got)
    }
}
