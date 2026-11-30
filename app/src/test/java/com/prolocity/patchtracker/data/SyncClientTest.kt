package com.prolocity.patchtracker.data

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicReference

/**
 * Exercises the three behaviours that are easy to get subtly wrong and impossible to see by reading:
 * a POST answered with a 302 (Apps Script always does this), success carried in the body rather than
 * the status code, and the token arriving in the body because request headers never reach `doPost`.
 *
 * Uses a real loopback HTTP server, so it also covers HttpURLConnection's own quirks.
 */
class SyncClientTest {

    private fun serve(handler: (HttpExchange) -> Unit, body: (String) -> Unit) {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/", handler)
        server.start()
        try {
            body("http://127.0.0.1:${server.address.port}/exec")
        } finally {
            server.stop(0)
        }
    }

    private fun respond(exchange: HttpExchange, code: Int, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        exchange.sendResponseHeaders(code.toLong(), bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    private fun redirect(exchange: HttpExchange, to: String) {
        exchange.responseHeaders.add("Location", to)
        exchange.sendResponseHeaders(302, -1)
        exchange.close()
    }

    @Test
    fun followsTheRedirectAndReportsSuccess() {
        val posted = AtomicReference<String>("")

        serve(
            handler = { exchange ->
                if (exchange.requestURI.path == "/exec") {
                    posted.set(exchange.requestBody.readBytes().toString(Charsets.UTF_8))
                    redirect(exchange, "http://127.0.0.1:${exchange.localAddress.port}/body")
                } else {
                    respond(exchange, 200, """{"ok":true,"lines":4,"unpriced":["Rackless"]}""")
                }
            }
        ) { url ->
            val result = SyncClient(url).uploadBlocking("""{"schema":1,"syncId":"s1"}""", "tok-123")

            assertTrue("expected success, got $result", result is SyncResult.Uploaded)
            result as SyncResult.Uploaded
            assertEquals(4, result.lineCount)
            assertEquals(listOf("Rackless"), result.unpriced)

            // The token must be in the body: Apps Script's doPost cannot read headers at all.
            val body = posted.get()
            assertTrue("token missing from body: $body", body.contains("\"token\":\"tok-123\""))
            assertTrue("payload field lost: $body", body.contains("\"syncId\":\"s1\""))
        }
    }

    @Test
    fun readsFailureFromTheBodyNotTheStatus() {
        serve({ exchange -> respond(exchange, 200, """{"ok":false,"error":"unknown_token"}""") }) { url ->
            val result = SyncClient(url).uploadBlocking("""{"schema":1}""", "bad")

            assertTrue("expected a rejection, got $result", result is SyncResult.Rejected)
            assertEquals("unknown_token", (result as SyncResult.Rejected).error)
        }
    }

    @Test
    fun treatsANonJsonAnswerAsUnreachable() {
        serve({ exchange -> respond(exchange, 200, "<!doctype html><html>Sign in</html>") }) { url ->
            val result = SyncClient(url).uploadBlocking("""{"schema":1}""", "t")
            assertTrue("expected unreachable, got $result", result is SyncResult.Unreachable)
        }
    }

    @Test
    fun reportsAnHttpErrorRatherThanCallingItSuccess() {
        serve({ exchange -> respond(exchange, 500, "boom") }) { url ->
            val result = SyncClient(url).uploadBlocking("""{"schema":1}""", "t")
            assertTrue("expected unreachable, got $result", result is SyncResult.Unreachable)
        }
    }

    @Test
    fun refusesToSendWithoutAUrl() {
        val result = SyncClient("  ").uploadBlocking("""{"schema":1}""", "t")
        assertTrue(result is SyncResult.Unreachable)
    }

    @Test
    fun givesUpOnARedirectLoop() {
        serve({ exchange -> redirect(exchange, "http://127.0.0.1:${exchange.localAddress.port}/exec") }) { url ->
            val result = SyncClient(url).uploadBlocking("""{"schema":1}""", "t")
            assertTrue("expected unreachable, got $result", result is SyncResult.Unreachable)
        }
    }
}
