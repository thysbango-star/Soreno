package com.rovian.soreno.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.security.MessageDigest

/** One thing Rovian Defender looked at, and how it went. */
data class Check(val title: String, val detail: String, val ok: Boolean, val blocks: Boolean = false)

/** Defender's verdict on one APK, before Android installs it. */
data class Verdict(val checks: List<Check>, val asks: List<Access>) {
    val blocked get() = checks.any { it.blocks && !it.ok }
    val attention get() = checks.any { !it.ok } || asks.any { it.sensitive }
}

/** Something an app can do on your phone, in plain words. */
data class Access(val label: String, val detail: String, val sensitive: Boolean)

/**
 * Rovian Defender's rules, run by Soreno on every APK before it reaches Android's installer. It judges what can be
 * known about a file without running it:
 *  1. the file is byte for byte the one GitHub built (SHA-256 against the catalogue, checked while downloading);
 *  2. it is the app the catalogue says it is (package name);
 *  3. an update is signed by the same developer as the version on this phone (Android refuses otherwise anyway);
 *  4. it isn't a debug build of something meant to be released (debuggable apps can be inspected by any computer);
 *  5. what it will be able to access (its permissions), with the sensitive ones called out.
 * When the file carries the Rovian release key, Defender says so: that key signs every official Rovian app.
 * It does not read the app's code the way an antivirus engine does.
 */
object Defender {

    /** SHA-256 of the Rovian release key's certificate (public: it is printed in every APK the key signs). */
    const val ROVIAN_RELEASE_KEY = "d133f4a5e36685e8b6b5dacb524e0fde331e01e27171888289e0f57d6b207470"

    fun check(ctx: Context, app: RovianApp, apk: File): Verdict {
        val pm = ctx.packageManager
        val flags = PackageManager.GET_PERMISSIONS or (if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES)
        val info = if (Build.VERSION.SDK_INT >= 33) pm.getPackageArchiveInfo(apk.path, PackageManager.PackageInfoFlags.of(flags.toLong()))
        else @Suppress("DEPRECATION") pm.getPackageArchiveInfo(apk.path, flags)
        val checks = mutableListOf<Check>()
        checks += Check("Matches what GitHub built", "The file's fingerprint is the one in the Rovian catalogue.", ok = true, blocks = true)
        if (info == null) {
            checks += Check("A readable Android app", "Android couldn't read this file as an app.", ok = false, blocks = true)
            return Verdict(checks, emptyList())
        }
        val expected = app.android?.packageName ?: app.info.pkg
        checks += Check("It's ${app.name}", if (expected == null || expected == info.packageName) "Package ${info.packageName}." else "It says it's ${info.packageName}, not $expected.",
            ok = expected == null || expected == info.packageName, blocks = true)
        val newCert = certOf(info)
        if (newCert == ROVIAN_RELEASE_KEY)
            checks += Check("Signed by Rovian", "Signed with the Rovian release key, the one every official Rovian app uses.", ok = true)
        val oldCert = runCatching { certOf(if (Build.VERSION.SDK_INT >= 33) pm.getPackageInfo(info.packageName, PackageManager.PackageInfoFlags.of(flags.toLong())) else @Suppress("DEPRECATION") pm.getPackageInfo(info.packageName, flags)) }.getOrNull()
        if (oldCert != null) {
            checks += Check("Same developer as your version", if (oldCert == newCert) "Signed with the same key as the ${app.name} on this phone."
                else "This build is signed with a different key than the ${app.name} on this phone, so Android won't install it over yours.",
                ok = oldCert == newCert, blocks = true)
        }
        val debuggable = (info.applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_DEBUGGABLE != 0
        checks += Check(if (debuggable) "A test build" else "A release build",
            if (debuggable) "Built for testing: a computer connected to your phone could look inside it." else "Not a debug build.", ok = !debuggable)
        val asks = access(info.requestedPermissions?.toList().orEmpty())
        val heavy = asks.filter { it.sensitive }
        checks += Check(if (heavy.isEmpty()) "Nothing sensitive" else "Asks for ${heavy.size} sensitive ${if (heavy.size == 1) "thing" else "things"}",
            if (heavy.isEmpty()) "No access to your messages, calls, location or the like." else heavy.joinToString(", ") { it.label } + ". Android asks you before it gets them.",
            ok = heavy.isEmpty())
        return Verdict(checks, asks)
    }

    private fun certOf(p: PackageInfo?): String? {
        p ?: return null
        val sig = if (Build.VERSION.SDK_INT >= 28) p.signingInfo?.let { if (it.hasMultipleSigners()) it.apkContentsSigners else it.signingCertificateHistory }?.firstOrNull()
        else @Suppress("DEPRECATION") p.signatures?.firstOrNull()
        return sig?.let { MessageDigest.getInstance("SHA-256").digest(it.toByteArray()).joinToString("") { b -> "%02x".format(b) } }
    }

    /** Permissions in plain words, most sensitive first. Unknown ones are left out rather than guessed at. */
    fun access(perms: List<String>): List<Access> {
        val p = perms.toSet()
        fun has(vararg names: String) = names.any { "android.permission.$it" in p }
        return buildList {
            if (has("READ_SMS", "RECEIVE_SMS", "SEND_SMS")) add(Access("Text messages", "Read or send SMS", true))
            if (has("READ_CALL_LOG", "CALL_PHONE", "READ_PHONE_STATE")) add(Access("Calls", "Your call log or phone state", true))
            if (has("ACCESS_BACKGROUND_LOCATION")) add(Access("Location, always", "Even when you're not using it", true))
            else if (has("ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION")) add(Access("Location", "While you use it", true))
            if (has("BIND_ACCESSIBILITY_SERVICE")) add(Access("Accessibility", "Can see and act on your screen once you allow it", true))
            if (has("REQUEST_INSTALL_PACKAGES")) add(Access("Install apps", "Can ask Android to install other apps", true))
            if (has("SYSTEM_ALERT_WINDOW")) add(Access("Draw over apps", "Can show things on top of other apps", true))
            if (has("READ_CONTACTS")) add(Access("Contacts", "Read your contacts", true))
            if (has("CAMERA")) add(Access("Camera", "Take photos and video", false))
            if (has("RECORD_AUDIO")) add(Access("Microphone", "Record audio", false))
            if (has("READ_MEDIA_IMAGES", "READ_MEDIA_VIDEO", "READ_EXTERNAL_STORAGE", "MANAGE_EXTERNAL_STORAGE", "ACCESS_MEDIA_LOCATION"))
                add(Access("Photos and files", "Your photos, videos or files", false))
            if (has("POST_NOTIFICATIONS")) add(Access("Notifications", "Send you notifications", false))
            if (has("BLUETOOTH_CONNECT", "BLUETOOTH_SCAN", "NEARBY_WIFI_DEVICES")) add(Access("Nearby devices", "Find and connect to nearby devices", false))
            if (has("INTERNET")) add(Access("Internet", "Connect to the internet", false))
        }.sortedByDescending { it.sensitive }
    }
}
