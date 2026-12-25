package io.github.m3rcury02.liftlog.sync

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress

/** What is sent to Google Drive's REST API, and how its answers are read, against a local server. */
class GoogleDriveFolderTest {
    private lateinit var server: HttpServer
    private lateinit var folder: GoogleDriveFolder
    private val requests = mutableListOf<String>()
    private var body = ByteArray(0)
    private var answer: Pair<Int, ByteArray> = 200 to ByteArray(0)

    @Before
    fun setUp() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { x: HttpExchange ->
            requests += "${x.requestMethod} ${x.requestURI}"
            assertEquals("Bearer secret", x.requestHeaders.getFirst("Authorization"))
            body = x.requestBody.readBytes()
            val (code, bytes) = answer
            x.sendResponseHeaders(code, if (bytes.isEmpty()) -1 else bytes.size.toLong())
            if (bytes.isNotEmpty()) x.responseBody.write(bytes)
            x.close()
        }
        server.start()
        folder = GoogleDriveFolder("http://127.0.0.1:${server.address.port}")
    }

    @After
    fun tearDown() = server.stop(0)

    private fun says(code: Int, text: String) {
        answer = code to text.toByteArray()
    }

    private fun problem(call: suspend () -> Unit): Any? =
        runBlocking {
            try {
                call()
                null
            } catch (e: SyncException) {
                e.problem
            } catch (_: TokenExpired) {
                "expired"
            }
        }

    @Test
    fun onlyTheAppFolderIsUsed() =
        runBlocking {
            says(200, """{"user":{"emailAddress":"lifter@example.com"}}""")
            assertEquals("lifter@example.com", folder.account("secret"))
            says(200, """{"files":[{"id":"x1"},{"id":"x2"}]}""")
            assertEquals(listOf("x1", "x2"), folder.list("secret"))
            says(200, """{"files":[]}""")
            assertEquals(emptyList<String>(), folder.list("secret"))
            assertEquals("GET /drive/v3/about?fields=user(emailAddress)", requests[0])
            assertTrue(requests[1], requests[1].startsWith("GET /drive/v3/files?spaces=appDataFolder&"))
        }

    @Test
    fun aFileGoesUpAndComesBackByteForByte() =
        runBlocking {
            val content = ByteArray(3000) { (it * 7).toByte() }
            says(200, """{"id":"new"}""")
            folder.add("secret", content)
            assertEquals("POST /upload/drive/v3/files?uploadType=multipart&fields=id", requests.single())
            val text = body.toString(Charsets.ISO_8859_1)
            assertTrue(""""parents":["appDataFolder"]""" in text)
            val start = text.indexOf("application/gzip\r\n\r\n") + "application/gzip\r\n\r\n".length
            assertArrayEquals(content, body.copyOfRange(start, start + content.size))
            assertTrue(text.substring(start + content.size).startsWith("\r\n--"))
            answer = 200 to content
            assertArrayEquals(content, folder.read("secret", "new"))
            answer = 204 to ByteArray(0)
            folder.delete("secret", "new")
            assertEquals("DELETE /drive/v3/files/new", requests.last())
        }

    @Test
    fun goneIsNotAnError() =
        runBlocking {
            says(404, """{"error":{"code":404}}""")
            assertNull(folder.read("secret", "x"))
            folder.delete("secret", "x")
        }

    @Test
    fun failuresAreToldApart() {
        fun refused(reason: String) = """{"error":{"code":403,"errors":[{"reason":"$reason"}]}}"""
        says(401, "{}")
        assertEquals("expired", problem { folder.list("secret") })
        says(403, refused("storageQuotaExceeded"))
        assertEquals(SyncProblem.DRIVE_FULL, problem { folder.add("secret", ByteArray(1)) })
        says(403, refused("accessNotConfigured"))
        assertEquals(SyncProblem.NOT_SET_UP, problem { folder.list("secret") })
        says(403, refused("insufficientPermissions"))
        assertEquals(SyncProblem.SIGN_IN, problem { folder.list("secret") })
        says(403, refused("userRateLimitExceeded"))
        assertEquals(SyncProblem.OTHER, problem { folder.list("secret") })
        says(503, "busy")
        assertEquals(SyncProblem.OTHER, problem { folder.list("secret") })
        says(200, "<html>A hotel's Wi-Fi page</html>")
        assertEquals(SyncProblem.OTHER, problem { folder.list("secret") })
        server.stop(0)
        assertEquals(SyncProblem.OFFLINE, problem { folder.list("secret") })
    }
}
