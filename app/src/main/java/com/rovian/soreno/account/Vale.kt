package com.rovian.soreno.account

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest

/** Your Vale storage, as Vale reports it. */
data class ValeMe(val rovianId: String, val email: String, val name: String?, val usedBytes: Long, val quotaBytes: Long)

/** A file a Rovian app keeps in Vale. [path] is the app's own path inside its space. */
data class ValeFile(val id: String, val space: String, val path: String, val name: String, val size: Long, val mime: String, val sha256: String, val updatedAt: String)

/** A small synced settings document, versioned so two devices never overwrite each other silently. */
data class ValeDoc(val data: Any?, val version: Int, val updatedAt: String?)

class ValeError(val userMessage: String, val status: Int) : Exception("vale_$status")

/**
 * Vale, Rovian's official cloud storage. Every call carries your Rovian ID (Meditate) access token, and Vale checks it
 * with Meditate each time, so the same files and settings follow you to any device you sign in on.
 *
 * Spaces: capture, forma, nebula, nude, wave, handoff, files. Each shows in the Vale website as a folder of its own.
 */
class Vale(private val id: RovianId, private val base: String = BASE) {

    suspend fun me(): ValeMe = call("GET", "me").let {
        ValeMe(it.optString("rovian_id"), it.optString("email"), it.optString("name").ifBlank { null }, it.optLong("used_bytes"), it.optLong("quota_bytes"))
    }

    /** One page of a space's files, newest first. Pass the returned cursor for the next page (null when there are no more). */
    suspend fun files(space: String, prefix: String? = null, cursor: String? = null): Pair<List<ValeFile>, String?> {
        val q = buildList {
            add("space=" + enc(space))
            prefix?.let { add("prefix=" + enc(it)) }
            cursor?.let { add("cursor=" + enc(it)) }
        }.joinToString("&")
        val j = call("GET", "files?$q")
        val arr = j.optJSONArray("files")
        val list = (0 until (arr?.length() ?: 0)).map { i -> file(arr!!.getJSONObject(i)) }
        return list to j.optString("next_cursor").takeIf { it.isNotBlank() && it != "null" }
    }

    /** Every file in a space (follows the pages). */
    suspend fun allFiles(space: String, prefix: String? = null): List<ValeFile> {
        val out = ArrayList<ValeFile>()
        var cursor: String? = null
        do {
            val (page, next) = files(space, prefix, cursor)
            out += page; cursor = next
        } while (cursor != null)
        return out
    }

    /**
     * Uploads one file: reserves the path, streams the bytes straight into your private storage, then Vale checks the
     * size before it lists the file. [open] is called twice (once to hash, once to send). 409 means a file is already
     * at that path.
     */
    suspend fun upload(space: String, path: String, mime: String, size: Long, open: () -> InputStream, onProgress: (Float) -> Unit = {}): ValeFile =
        withContext(Dispatchers.IO) {
            val sha = open().use { sha256(it) }
            val start = call("POST", "files/upload", JSONObject().put("space", space).put("path", path).put("size", size).put("mime", mime).put("sha256", sha))
            val fileId = start.getString("file_id")
            val uploadUrl = start.getString("upload_url")
            if (!uploadUrl.startsWith("https://")) throw ValeError("Vale sent an unexpected upload address.", 502)
            val c = URL(uploadUrl).openConnection() as HttpURLConnection
            c.requestMethod = "PUT"; c.doOutput = true
            c.connectTimeout = 15_000; c.readTimeout = 120_000
            c.setFixedLengthStreamingMode(size)
            c.setRequestProperty("content-type", mime)
            c.setRequestProperty("x-upsert", "false")
            open().use { input ->
                c.outputStream.use { out ->
                    val buf = ByteArray(256 * 1024); var sent = 0L
                    while (true) {
                        val n = input.read(buf); if (n < 0) break
                        out.write(buf, 0, n); sent += n
                        if (size > 0) onProgress((sent.toFloat() / size).coerceIn(0f, 1f))
                    }
                }
            }
            if (c.responseCode !in 200..299) throw ValeError("The upload didn't go through. Please try again.", c.responseCode)
            file(call("POST", "files/complete", JSONObject().put("file_id", fileId)))
        }

    /** A short-lived (about a minute) address to download the file from. */
    suspend fun downloadUrl(fileId: String): String = call("GET", "files/${enc(fileId)}/download").getString("url")

    suspend fun delete(fileId: String) { call("DELETE", "files/${enc(fileId)}") }

    suspend fun doc(space: String): ValeDoc = call("GET", "docs/${enc(space)}").let { ValeDoc(it.opt("data")?.takeIf { d -> d != JSONObject.NULL }, it.optInt("version"), it.optString("updated_at").ifBlank { null }) }

    /** Saves the document if nobody changed it since [ifVersion]; otherwise returns the newer copy with [conflict] = true. */
    suspend fun saveDoc(space: String, data: Any, ifVersion: Int): Pair<ValeDoc, Boolean> {
        return try {
            val j = call("PUT", "docs/${enc(space)}", JSONObject().put("data", data).put("if_version", ifVersion))
            ValeDoc(j.opt("data"), j.optInt("version"), j.optString("updated_at")) to false
        } catch (e: Conflict) {
            ValeDoc(e.body.opt("data")?.takeIf { it != JSONObject.NULL }, e.body.optInt("version"), e.body.optString("updated_at")) to true
        }
    }

    private class Conflict(val body: JSONObject) : Exception("conflict")

    private suspend fun call(method: String, route: String, body: JSONObject? = null): JSONObject {
        val token = id.token() ?: throw ValeError("Sign in with your Rovian ID to use Vale.", 401)
        return withContext(Dispatchers.IO) {
            val c = try { URL("$base/$route").openConnection() as HttpURLConnection } catch (e: Exception) {
                throw ValeError("Couldn't reach Vale. Check your connection and try again.", 0)
            }
            try {
                c.requestMethod = method
                c.connectTimeout = 15_000; c.readTimeout = 30_000
                c.setRequestProperty("authorization", "Bearer $token")
                c.setRequestProperty("accept", "application/json")
                if (body != null) {
                    c.doOutput = true
                    c.setRequestProperty("content-type", "application/json")
                    c.outputStream.use { it.write(body.toString().toByteArray()) }
                }
                val code = c.responseCode
                val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.readText().orEmpty()
                val j = runCatching { JSONObject(text) }.getOrDefault(JSONObject())
                when {
                    code in 200..299 -> j
                    code == 409 && route.startsWith("docs/") -> throw Conflict(j)
                    code == 401 -> throw ValeError("Your Rovian ID session has ended. Please sign in again.", 401)
                    code == 413 -> throw ValeError(j.optString("error").ifBlank { "That's more than your Vale storage allows." }, 413)
                    else -> throw ValeError(j.optString("error").ifBlank { "Vale couldn't do that just now. Please try again." }, code)
                }
            } catch (e: java.io.IOException) {
                throw ValeError("Couldn't reach Vale. Check your connection and try again.", 0)
            } finally { c.disconnect() }
        }
    }

    companion object {
        const val BASE = "https://lxbhdgvraetlohxqlbrx.supabase.co/functions/v1/vale-api"
        /** The Vale website, for "open in Vale". */
        const val WEB = "https://valecloud.lovable.app"

        private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
        private fun file(j: JSONObject) = ValeFile(j.optString("id"), j.optString("space"), j.optString("path"), j.optString("name"), j.optLong("size"), j.optString("mime"), j.optString("sha256"), j.optString("updated_at"))

        fun sha256(input: InputStream): String {
            val md = MessageDigest.getInstance("SHA-256")
            val buf = ByteArray(256 * 1024)
            while (true) { val n = input.read(buf); if (n < 0) break; md.update(buf, 0, n) }
            return md.digest().joinToString("") { "%02x".format(it) }
        }

        fun human(bytes: Long): String = when {
            bytes >= 1L shl 40 -> "%.1f TB".format(bytes / (1L shl 40).toDouble())
            bytes >= 1L shl 30 -> "%.1f GB".format(bytes / (1L shl 30).toDouble())
            bytes >= 1L shl 20 -> "%.0f MB".format(bytes / (1L shl 20).toDouble())
            bytes >= 1L shl 10 -> "%.0f KB".format(bytes / (1L shl 10).toDouble())
            else -> "$bytes B"
        }
    }
}
