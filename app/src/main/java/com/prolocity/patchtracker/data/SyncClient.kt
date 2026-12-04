package com.prolocity.patchtracker.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** What happened when a session was offered to the reporting endpoint. */
sealed interface SyncResult {
    /** Stored on the sheet. [unpriced] lists patch names the league has no price for yet. */
    data class Uploaded(val lineCount: Int, val unpriced: List<String>) : SyncResult

    /**
     * The endpoint answered and understood the request, but refused it — `{"ok": false}`.
     * [error] is the machine-readable code (`unknown_token`, `invalid_player_number`, …), which is
     * actionable, so it is worth showing rather than hiding behind "upload failed".
     */
    data class Rejected(val error: String, val detail: String?) : SyncResult

    /** The request never produced a usable answer: no URL, offline, timeout, HTML error page. */
    data class Unreachable(val message: String) : SyncResult
}

/** What happened when the phone asked the endpoint for that rep's rows (a restore). */
sealed interface PullResult {
    /** The endpoint returned the pull body; [json] is handed to [RestorePlan.of]. */
    data class Ok(val json: String) : PullResult

    /** The endpoint answered and understood the request, but refused it. */
    data class Rejected(val error: String, val detail: String?) : PullResult

    /**
     * The deployment predates the pull `action`, so it read the request as an upload and refused
     * it before writing anything (`missing_syncId`). The phone says the report needs updating
     * instead of showing a confusing upload error.
     */
    data object ReportTooOld : PullResult

    /** The request never produced a usable answer. */
    data class Unreachable(val message: String) : PullResult
}

/**
 * Reads the pull's answer with the same body `ok`/`error` check as an upload's.
 *
 * The one case that matters on a replacement phone is an old deployment: it ignores the unknown
 * `action`, treats the request as an upload and refuses it at the `syncId` check, so the body says
 * `missing_syncId`. That becomes [PullResult.ReportTooOld], never an upload error.
 */
object PullResponse {
    fun of(body: String): PullResult {
        val json = try {
            JSONObject(body)
        } catch (e: Exception) {
            return PullResult.Unreachable(
                "The endpoint did not return JSON — check the /exec URL and that the deployment " +
                    "grants access to anyone"
            )
        }

        if (!json.optBoolean("ok", false)) {
            val error = json.optString("error").ifEmpty { "unknown_error" }
            if (error == "missing_syncId") return PullResult.ReportTooOld
            return PullResult.Rejected(
                error = error,
                detail = json.optString("detail").takeIf { it.isNotEmpty() }
            )
        }

        return PullResult.Ok(body)
    }
}

/**
 * Posts a finished session to the league reporting endpoint.
 *
 * Three things here are not obvious, and all three are Apps Script's fault:
 *  1. the token goes in the JSON body, because `doPost(e)` cannot see request headers at all;
 *  2. success has to be read from the body's `ok` field, because the endpoint always answers
 *     HTTP 200 and cannot set a status code;
 *  3. a POST is answered with a 302 to a one-time `script.googleusercontent.com` URL that serves
 *     the body over GET, so redirects are followed explicitly below rather than left to
 *     [HttpURLConnection]'s POST-to-GET rewriting.
 */
class SyncClient(private val endpointUrl: String) {

    suspend fun upload(payload: String, token: String): SyncResult =
        withContext(Dispatchers.IO) { uploadBlocking(payload, token) }

    /** Blocking form, so this can be exercised from a plain JVM unit test with no coroutines. */
    fun uploadBlocking(payload: String, token: String): SyncResult {
        val url = endpointUrl.trim()
        if (url.isEmpty()) return SyncResult.Unreachable("No reporting URL is set")

        // The token is added here rather than in SyncPayload so the copy that waits on disk has no
        // secret in it. org.json throws JSONException on a corrupt pending file, which is a
        // RuntimeException, so it needs its own guard rather than the IOException one below.
        val body = try {
            JSONObject(payload).put("token", token).toString()
        } catch (e: Exception) {
            return SyncResult.Unreachable("Saved upload is not valid JSON")
        }

        return try {
            var response = post(url, body)
            var hops = 0
            while (response.code in 301..308 && hops < MAX_REDIRECTS) {
                val location = response.location
                    ?: return SyncResult.Unreachable("The endpoint redirected without a Location")
                response = get(location)
                hops++
            }

            when {
                response.code in 301..308 ->
                    SyncResult.Unreachable("The endpoint redirected more than $MAX_REDIRECTS times")
                response.code !in 200..299 ->
                    SyncResult.Unreachable("HTTP ${response.code} from the reporting endpoint")
                else -> parse(response.body)
            }
        } catch (e: IOException) {
            SyncResult.Unreachable(e.message ?: e.javaClass.simpleName)
        }
    }

    suspend fun pull(token: String): PullResult =
        withContext(Dispatchers.IO) { pullBlocking(token) }

    /** Blocking form, so the pull can be exercised from a plain JVM unit test. */
    fun pullBlocking(token: String): PullResult {
        val url = endpointUrl.trim()
        if (url.isEmpty()) return PullResult.Unreachable("No reporting URL is set")

        // The token travels in the body, exactly as an upload's does: a URL would put it in the
        // owner's Executions log and any access log, so it is never on the query string.
        val body = JSONObject()
            .put("schema", 1)
            .put("token", token)
            .put("action", "pull")
            .toString()

        return try {
            var response = post(url, body)
            var hops = 0
            while (response.code in 301..308 && hops < MAX_REDIRECTS) {
                val location = response.location
                    ?: return PullResult.Unreachable("The endpoint redirected without a Location")
                response = get(location)
                hops++
            }

            when {
                response.code in 301..308 ->
                    PullResult.Unreachable("The endpoint redirected more than $MAX_REDIRECTS times")
                response.code !in 200..299 ->
                    PullResult.Unreachable("HTTP ${response.code} from the reporting endpoint")
                else -> PullResponse.of(response.body)
            }
        } catch (e: IOException) {
            PullResult.Unreachable(e.message ?: e.javaClass.simpleName)
        }
    }

    private fun parse(body: String): SyncResult {
        val json = try {
            JSONObject(body)
        } catch (e: Exception) {
            return SyncResult.Unreachable(
                "The endpoint did not return JSON — check the /exec URL and that the deployment " +
                    "grants access to anyone"
            )
        }

        if (!json.optBoolean("ok", false)) {
            return SyncResult.Rejected(
                error = json.optString("error").ifEmpty { "unknown_error" },
                detail = json.optString("detail").takeIf { it.isNotEmpty() }
            )
        }

        val unpriced = json.optJSONArray("unpriced")?.let { array ->
            (0 until array.length()).mapNotNull { i ->
                array.optString(i).takeIf { it.isNotEmpty() }
            }
        } ?: emptyList()

        return SyncResult.Uploaded(lineCount = json.optInt("lines", 0), unpriced = unpriced)
    }

    private fun post(url: String, body: String): HttpResponse {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            // Followed by hand in uploadBlocking: the built-in behaviour rewrites POST to GET on a
            // 302, which is what we want for the second hop but leaves no way to report the first.
            instanceFollowRedirects = false
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
        }
        try {
            connection.setFixedLengthStreamingMode(bytes.size)
            connection.outputStream.use { it.write(bytes) }
            return read(connection)
        } finally {
            connection.disconnect()
        }
    }

    private fun get(url: String): HttpResponse {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = false
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("Accept", "application/json")
        }
        try {
            return read(connection)
        } finally {
            connection.disconnect()
        }
    }

    private fun read(connection: HttpURLConnection): HttpResponse {
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val body = try {
            stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        } catch (e: IOException) {
            ""
        }
        return HttpResponse(code, body, connection.getHeaderField("Location"))
    }

    private class HttpResponse(val code: Int, val body: String, val location: String?)

    private companion object {
        const val TIMEOUT_MS = 20_000
        const val MAX_REDIRECTS = 3
    }
}
