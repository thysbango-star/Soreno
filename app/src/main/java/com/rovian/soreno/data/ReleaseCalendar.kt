package com.rovian.soreno.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

/** Something on the Rovian release calendar: a release, a beta, a planned date or an event. */
data class CalendarEvent(
    val id: String?, val appId: String, val title: String, val version: String?, val date: LocalDate, val kind: String, val notes: String?,
) {
    val kindLabel get() = when (kind) { "release" -> "Release"; "beta" -> "Beta"; "planned" -> "Planned"; else -> "Event" }
}

class CalendarError(val userMessage: String, val status: Int) : Exception("calendar_$status")

/**
 * The Rovian release calendar, kept by Meditate. Anyone can read it. Only an admin's Rovian ID can add, change or
 * remove entries; Meditate checks that on its server for every change, whatever this app shows.
 */
object ReleaseCalendar {
    const val BASE = "https://rovian-identity-garden.lovable.app/api/public/release-calendar"
    val KINDS = listOf("release", "beta", "planned", "event")
    val APPS = listOf("forma", "nebula", "nude", "passgate", "defender", "wave", "capture", "rovianapp", "mood", "r3cket", "portal", "vale", "roundabout")

    suspend fun events(from: LocalDate? = null, to: LocalDate? = null): List<CalendarEvent> = withContext(Dispatchers.IO) {
        val q = listOfNotNull(from?.let { "from=$it" }, to?.let { "to=$it" }).joinToString("&")
        val j = call("GET", if (q.isEmpty()) "" else "?$q", null, null)
        val arr = j.optJSONArray("events") ?: return@withContext emptyList()
        (0 until arr.length()).mapNotNull { i -> parse(arr.getJSONObject(i)) }.sortedBy { it.date }
    }

    /** Whether this Rovian ID may edit the calendar. False when signed out or not an admin. */
    suspend fun isAdmin(token: String?): Boolean = withContext(Dispatchers.IO) {
        if (token == null) return@withContext false
        runCatching { call("GET", "/me", null, token).optBoolean("admin") }.getOrDefault(false)
    }

    suspend fun save(e: CalendarEvent, token: String): CalendarEvent = withContext(Dispatchers.IO) {
        val body = JSONObject().put("app_id", e.appId).put("title", e.title.trim()).put("date", e.date.toString()).put("kind", e.kind)
            .put("version", e.version?.trim()?.takeIf { it.isNotEmpty() } ?: JSONObject.NULL)
            .put("notes", e.notes?.trim()?.takeIf { it.isNotEmpty() } ?: JSONObject.NULL)
        val j = if (e.id == null) call("POST", "", body, token) else call("PATCH", "/${e.id}", body, token)
        parse(j.optJSONObject("event") ?: j) ?: throw CalendarError("The calendar didn't confirm the change.", 0)
    }

    suspend fun delete(id: String, token: String) = withContext(Dispatchers.IO) { call("DELETE", "/$id", null, token); Unit }

    private fun parse(j: JSONObject): CalendarEvent? = runCatching {
        CalendarEvent(
            j.optString("id").takeIf { it.isNotBlank() }, j.getString("app_id"), j.getString("title"),
            j.optString("version").takeIf { it.isNotBlank() && it != "null" }, LocalDate.parse(j.getString("date").take(10)),
            j.optString("kind", "event"), j.optString("notes").takeIf { it.isNotBlank() && it != "null" },
        )
    }.getOrNull()

    private fun call(method: String, path: String, body: JSONObject?, token: String?): JSONObject {
        val c = URL(BASE + path).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 10_000; c.readTimeout = 15_000
            c.setRequestProperty("accept", "application/json")
            token?.let { c.setRequestProperty("authorization", "Bearer $it") }
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("content-type", "application/json")
                c.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            val code = c.responseCode
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.readText().orEmpty()
            val j = runCatching { JSONObject(text) }.getOrDefault(JSONObject())
            if (code in 200..299) return j
            throw CalendarError(when (code) {
                401 -> "Sign in with your Rovian ID to change the calendar."
                403 -> "Only Rovian's admin can change the calendar."
                else -> j.optString("error").ifBlank { "The calendar couldn't do that just now." }
            }, code)
        } catch (e: java.io.IOException) {
            throw CalendarError("Couldn't reach the calendar. Check your connection.", 0)
        } finally { c.disconnect() }
    }
}
