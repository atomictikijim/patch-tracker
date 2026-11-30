package com.prolocity.patchtracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicReference

/**
 * Exercises the three behaviours that are easy to get subtly wrong and impossible to see by reading:
 * a POST answered with a 302 (Apps Script always does this), success carried in the body rather than
 * the status code, and the token arriving in the body because request headers never reach `doPost`.
 *
 * Uses a real loopback HTTP server, so it also covers HttpURLConnection's own quirks. The server is
 * hand-rolled on ServerSocket rather than `com.sun.net.httpserver`: Android unit tests compile
 * against `android.jar`, which carries `java.*` but no JDK-only modules, so HttpServer does not
 * resolve here.
 */
class SyncClientTest {

    @Test
    fun followsTheRedirectAndReportsSuccess() {
        val posted = AtomicReference("")

        StubServer { request ->
            if (request.path == "/exec") {
                posted.set(request.body)
                Response(302, location = "/body")
            } else {
                Response(200, """{"ok":true,"lines":4,"unpriced":["Rackless"]}""")
            }
        }.use { server ->
            val result = SyncClient(server.url("/exec"))
                .uploadBlocking("""{"schema":1,"syncId":"s1"}""", "tok-123")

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
        StubServer { Response(200, """{"ok":false,"error":"unknown_token"}""") }.use { server ->
            val result = SyncClient(server.url("/exec")).uploadBlocking("""{"schema":1}""", "bad")

            assertTrue("expected a rejection, got $result", result is SyncResult.Rejected)
            assertEquals("unknown_token", (result as SyncResult.Rejected).error)
        }
    }

    @Test
    fun treatsANonJsonAnswerAsUnreachable() {
        StubServer { Response(200, "<!doctype html><html>Sign in</html>") }.use { server ->
            val result = SyncClient(server.url("/exec")).uploadBlocking("""{"schema":1}""", "t")
            assertTrue("expected unreachable, got $result", result is SyncResult.Unreachable)
        }
    }

    @Test
    fun reportsAnHttpErrorRatherThanCallingItSuccess() {
        StubServer { Response(500, "boom") }.use { server ->
            val result = SyncClient(server.url("/exec")).uploadBlocking("""{"schema":1}""", "t")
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
        StubServer { Response(302, location = "/exec") }.use { server ->
            val result = SyncClient(server.url("/exec")).uploadBlocking("""{"schema":1}""", "t")
            assertTrue("expected unreachable, got $result", result is SyncResult.Unreachable)
        }
    }

    private data class Request(val path: String, val body: String)

    private data class Response(val code: Int, val body: String = "", val location: String? = null)

    /** A one-request-at-a-time HTTP/1.1 server on loopback, enough for what SyncClient does. */
    private class StubServer(private val handler: (Request) -> Response) : Closeable {
        private val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        private val origin = "http://127.0.0.1:${socket.localPort}"

        private val thread = Thread {
            while (!socket.isClosed) {
                try {
                    socket.accept().use { serve(it) }
                } catch (e: IOException) {
                    return@Thread // the socket was closed by close()
                }
            }
        }.apply {
            isDaemon = true
            start()
        }

        fun url(path: String): String = origin + path

        private fun serve(client: Socket) {
            val input = client.getInputStream()
            val requestLine = readLine(input) ?: return
            var contentLength = 0
            while (true) {
                val line = readLine(input) ?: break
                if (line.isEmpty()) break
                val colon = line.indexOf(':')
                if (colon > 0 && line.substring(0, colon).trim().equals("Content-Length", ignoreCase = true)) {
                    contentLength = line.substring(colon + 1).trim().toIntOrNull() ?: 0
                }
            }
            val path = requestLine.split(' ').getOrNull(1) ?: "/"
            val response = handler(Request(path, readBody(input, contentLength)))
            write(client.getOutputStream(), response)
        }

        private fun readBody(input: InputStream, length: Int): String {
            val bytes = ByteArray(maxOf(length, 0))
            var read = 0
            while (read < bytes.size) {
                val n = input.read(bytes, read, bytes.size - read)
                if (n < 0) break
                read += n
            }
            return String(bytes, 0, read, Charsets.UTF_8)
        }

        /** Reads one CRLF-terminated line, or null at end of stream. */
        private fun readLine(input: InputStream): String? {
            val line = StringBuilder()
            while (true) {
                val c = input.read()
                if (c == -1) return if (line.isEmpty()) null else line.toString()
                if (c == '\n'.code) return line.toString().trimEnd('\r')
                line.append(c.toChar())
            }
        }

        private fun write(output: OutputStream, response: Response) {
            val bytes = response.body.toByteArray(Charsets.UTF_8)
            // Location is deliberately allowed to be relative, the way a real server may send it.
            val location = response.location?.let { if (it.startsWith("/")) origin + it else it }
            val head = buildString {
                append("HTTP/1.1 ${response.code} SyncClientTest\r\n")
                if (location != null) append("Location: $location\r\n")
                append("Content-Type: application/json\r\n")
                append("Content-Length: ${bytes.size}\r\n")
                append("Connection: close\r\n\r\n")
            }
            output.write(head.toByteArray(Charsets.UTF_8))
            output.write(bytes)
            output.flush()
        }

        override fun close() {
            socket.close()
            thread.join(2_000)
        }
    }
}
