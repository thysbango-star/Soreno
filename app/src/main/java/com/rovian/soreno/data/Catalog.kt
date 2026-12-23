package com.rovian.soreno.data

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.time.Instant

/**
 * One downloadable build of an app, as the Rovian catalogue lists it (from the app's real GitHub release).
 * Android builds also carry the APK's own package name and version number, read from the APK by the catalogue.
 */
data class Package(
    val version: String, val published: Instant?, val file: String, val url: String, val size: Long, val sha256: String,
    val versionCode: Long? = null, val versionName: String? = null, val packageName: String? = null,
    /** The permissions the APK asks for, read by the catalogue, so Soreno can show them before you download. */
    val permissions: List<String> = emptyList(),
) {
    /** What to call this version: the APK's own name ("3.6.0"), else the release tag without its "v". */
    val label: String get() = (versionName?.takeIf { it.isNotBlank() } ?: version).removePrefix("v").removePrefix("V")
}

/** A build running on the app's main branch right now: its next version is on its way. */
data class Building(val since: Instant?, val title: String)

/** What's on this phone: the installed app's version name and number. */
data class Installed(val versionName: String?, val versionCode: Long) {
    val label: String get() = versionName?.removePrefix("v")?.takeIf { it.isNotBlank() } ?: "build $versionCode"
}

/** An app in the Rovian family. */
data class RovianApp(
    val id: String,
    val name: String,
    val required: Boolean,
    val android: Package?,
    val windows: Package?,
    /** "coming_soon", "web" or null, per platform. */
    val status: Map<String, String>,
    /** The latest release's notes, as written on GitHub. */
    val notes: String? = null,
    val building: Building? = null,
) {
    val info get() = AppInfo.of(id)
    val comingSoon get() = android == null && windows == null && status.values.any { it == "coming_soon" }
    val pcOnly get() = android == null && (windows != null || status.containsKey("windows"))
}

/** What the catalogue doesn't carry: package name, a line about the app, its colours. */
data class AppInfo(val pkg: String?, val tagline: String, val kind: String, val from: Color, val to: Color, val repo: String?) {
    companion object {
        fun of(id: String) = when (id) {
            "forma" -> AppInfo("com.rovian.forma", "Your home screen, made of glass and depth", "Launcher", Color(0xFF8FA8FF), Color(0xFF4B5BD6), "thysbango-star/FORMA")
            "nebula" -> AppInfo("com.nebula.assistant", "The assistant in your notch", "Assistant", Color(0xFFF2A31B), Color(0xFF9B7BFF), "thysbango-star/Nebula")
            "nude" -> AppInfo("os.nude.browser", "A browser that keeps out of your way", "Browser", Color(0xFFE9C9B4), Color(0xFFB98A6E), "thysbango-star/Nude")
            "passgate" -> AppInfo("os.rovian.passgate", "Passwords and passkeys, kept on your phone", "Passwords", Color(0xFF7FD3B5), Color(0xFF2E8C6D), "thysbango-star/Nude")
            "defender" -> AppInfo("os.rovian.defender", "Checks links and apps before they bite", "Security", Color(0xFFFF8F7A), Color(0xFFC7301F), "thysbango-star/Nude")
            "wave" -> AppInfo("app.wave.android", "Music, all in one place", "Music", Color(0xFF7FC8FF), Color(0xFF2F6FE0), "thysbango-star/Wave")
            "capture" -> AppInfo("com.rovian.capture", "Your photos, and your year, Frozen in Time", "Photos", Color(0xFFF3C9B1), Color(0xFFE5873D), "thysbango-star/Capture")
            "r3cket" -> AppInfo(null, "Game mode for your PC", "PC games", Color(0xFFB8FF3D), Color(0xFF3A8A1F), "thysbango-star/R3cket")
            "rovianapp" -> AppInfo("com.rovian.app", "Your Rovian account: profile, sign-ins, security", "Account", Color(0xFFEFA25F), Color(0xFFD06F28), "thysbango-star/Rovian-Intelligence-App")
            "soreno" -> AppInfo("com.rovian.soreno", "Rovian's app store, every download checked by Defender", "App store", Color(0xFFFF7A90), Color(0xFFE0244A), "thysbango-star/Soreno")
            "mood" -> AppInfo(null, "Cast to your TV", "Casting", Color(0xFFD9B8FF), Color(0xFF7B5CFF), "thysbango-star/Mood")
            else -> AppInfo(null, "On the web", "Web", Color(0xFFE6E0DA), Color(0xFFB5ABA3), null)
        }
    }
}

/** A published release of an app, from GitHub. */
data class Release(val app: String, val tag: String, val name: String, val published: Instant)

object Catalog {
    const val URL = "https://raw.githubusercontent.com/thysbango-star/FORMA/catalog/rovian-catalog.json"

    fun parse(json: String): List<RovianApp> {
        val apps = JSONObject(json).getJSONArray("apps")
        return (0 until apps.length()).map { i ->
            val a = apps.getJSONObject(i)
            val pk = a.optJSONObject("packages")
            fun pkg(k: String) = pk?.optJSONObject(k)?.let {
                Package(it.optString("version"), it.optString("published").takeIf { s -> s.isNotBlank() && s != "null" }?.let { s -> runCatching { Instant.parse(s) }.getOrNull() },
                    it.optString("file"), it.optString("url"), it.optLong("size"), it.optString("sha256"),
                    versionCode = if (it.has("versionCode")) it.optLong("versionCode") else null,
                    versionName = it.optString("versionName").takeIf { v -> v.isNotBlank() && v != "null" },
                    packageName = it.optString("package").takeIf { v -> v.isNotBlank() && v != "null" },
                    permissions = it.optJSONArray("permissions")?.let { a -> (0 until a.length()).map { i -> a.getString(i) } } ?: emptyList())
            }
            val st = a.optJSONObject("status")
            val b = a.optJSONObject("building")?.let { Building(runCatching { Instant.parse(it.optString("since")) }.getOrNull(), it.optString("title")) }
            RovianApp(a.getString("id"), a.getString("name"), a.optBoolean("required"), pkg("android"), pkg("windows"),
                st?.keys()?.asSequence()?.associateWith { st.getString(it) } ?: emptyMap(),
                notes = a.optString("notes").takeIf { it.isNotBlank() && it != "null" }, building = b)
        }
    }

    suspend fun fetch(): List<RovianApp> = withContext(Dispatchers.IO) { parse(get(URL)) }

    /** The latest few releases of each app, from GitHub's public API (no account needed). */
    suspend fun releases(apps: List<RovianApp>): List<Release> = withContext(Dispatchers.IO) {
        apps.mapNotNull { it.info.repo?.let { r -> it.id to r } }.distinctBy { it.second }.flatMap { (id, repo) ->
            runCatching {
                val arr = JSONArray(get("https://api.github.com/repos/$repo/releases?per_page=10"))
                (0 until arr.length()).mapNotNull { i ->
                    val r = arr.getJSONObject(i)
                    val at = r.optString("published_at").takeIf { it.isNotBlank() && it != "null" } ?: return@mapNotNull null
                    Release(id, r.optString("tag_name"), r.optString("name").ifBlank { r.optString("tag_name") }, Instant.parse(at))
                }
            }.getOrDefault(emptyList())
        }.sortedByDescending { it.published }
    }

    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000; c.readTimeout = 15_000
        c.setRequestProperty("Accept", "application/json")
        return c.inputStream.bufferedReader().use { it.readText() }.also { c.disconnect() }
    }

    // ------------------------------------------------------------------ on this phone

    /** The installed version of an app, or null if it isn't on this phone. */
    fun installed(context: Context, app: RovianApp): Installed? {
        val pkg = app.android?.packageName ?: app.info.pkg ?: return null
        return runCatching {
            val pi = if (Build.VERSION.SDK_INT >= 33) context.packageManager.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
            else @Suppress("DEPRECATION") context.packageManager.getPackageInfo(pkg, 0)
            Installed(pi.versionName, androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(pi))
        }.getOrNull()
    }

    /**
     * Whether the catalogue's build is newer than the one installed. By version number when the catalogue has one
     * (always, for Android builds it has read); otherwise by comparing the version names part by part ("2.0.96" < "3.6").
     */
    fun newer(p: Package, have: Installed): Boolean {
        p.versionCode?.let { return it > have.versionCode }
        fun parts(s: String?) = s?.removePrefix("v")?.split(Regex("[^0-9]+"))?.filter { it.isNotEmpty() }?.map { it.toLongOrNull() ?: 0L }
        val a = parts(p.versionName ?: p.version) ?: return false
        val b = parts(have.versionName) ?: return false
        if (a.isEmpty() || b.isEmpty()) return false
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    fun open(context: Context, app: RovianApp): Boolean {
        val i = (app.android?.packageName ?: app.info.pkg)?.let { context.packageManager.getLaunchIntentForPackage(it) } ?: return false
        context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return true
    }

    /**
     * Downloads the APK, checks it byte for byte against the catalogue's SHA-256, then hands it to Android's
     * installer, which asks you to confirm. [progress] gets 0..1. Throws with a plain message if anything is off.
     */
    /** Download, Defender check and install in one go (used by automatic updates). Returns Defender's verdict. */
    suspend fun install(context: Context, app: RovianApp, progress: (Float) -> Unit, silent: Boolean = false): Verdict {
        val f = download(context, app, progress)
        val v = Defender.check(context, app, f)
        if (v.blocked) { f.delete(); return v }
        commit(context, app, f, silent)
        return v
    }

    /** Fetches the APK and checks it is byte for byte the one the catalogue lists. */
    suspend fun download(context: Context, app: RovianApp, progress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val p = app.android ?: error("${app.name} has no Android build yet.")
        val dir = File(context.getExternalFilesDir(null), "downloads").apply { mkdirs() }
        val f = File(dir, p.file)
        val md = MessageDigest.getInstance("SHA-256")
        val c = URL(p.url).openConnection() as HttpURLConnection
        c.instanceFollowRedirects = true; c.connectTimeout = 15_000; c.readTimeout = 30_000
        var got = 0L
        c.inputStream.use { input ->
            f.outputStream().use { out ->
                val buf = ByteArray(1 shl 16)
                while (true) {
                    val n = input.read(buf); if (n < 0) break
                    out.write(buf, 0, n); md.update(buf, 0, n); got += n
                    if (p.size > 0) progress((got.toFloat() / p.size).coerceIn(0f, 1f))
                }
            }
        }
        val sum = md.digest().joinToString("") { "%02x".format(it) }
        if (!sum.equals(p.sha256, ignoreCase = true)) { f.delete(); error("The download didn't match the catalogue, so it wasn't installed.") }
        f
    }

    /**
     * Hands a checked APK to Android. [silent]: for an update to an app Soreno installed, on Android 12 and later,
     * Android can install it without asking again (you approved Soreno to keep its apps up to date).
     */
    suspend fun commit(context: Context, app: RovianApp, f: File, silent: Boolean = false) = withContext(Dispatchers.IO) {
        val p = app.android ?: error("${app.name} has no Android build yet.")
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        (p.packageName ?: app.info.pkg)?.let { params.setAppPackageName(it) }
        if (silent && Build.VERSION.SDK_INT >= 31) params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        val id = installer.createSession(params)
        installer.openSession(id).use { s ->
            s.openWrite(p.file, 0, f.length()).use { out -> f.inputStream().use { it.copyTo(out) }; s.fsync(out) }
            val intent = PendingIntent.getBroadcast(context, id, Intent("com.rovian.soreno.INSTALLED").setPackage(context.packageName)
                .putExtra("app", app.name), PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            s.commit(intent.intentSender)
        }
        f.delete()
    }

    /** Whether Soreno installed this app (so Android lets it update the app without asking each time). */
    fun installedBySoreno(context: Context, app: RovianApp): Boolean {
        val pkg = app.android?.packageName ?: app.info.pkg ?: return false
        return runCatching {
            val src = if (Build.VERSION.SDK_INT >= 30) context.packageManager.getInstallSourceInfo(pkg).installingPackageName
            else @Suppress("DEPRECATION") context.packageManager.getInstallerPackageName(pkg)
            src == context.packageName
        }.getOrDefault(false)
    }
}
