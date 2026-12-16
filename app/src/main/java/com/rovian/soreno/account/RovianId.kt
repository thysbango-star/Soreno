package com.rovian.soreno.account

import android.content.Context
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigInteger
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.AlgorithmParameters
import java.security.KeyFactory
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PublicKey
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPublicKeySpec
import java.security.spec.RSAPublicKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Who you are on Rovian ID (Meditate). */
data class RovianUser(val sub: String, val name: String, val email: String, val picture: String?)

class RovianIdError(val userMessage: String, val code: String) : Exception(code)

/**
 * Rovian ID: sign in once with Meditate (Rovian's official account) and the app stays signed in, so it can reach
 * your Vale storage from any device.
 *
 * OAuth 2.1 Authorization Code + PKCE (S256), public client, state and nonce checked, the code exchanged by the app
 * itself. The ID token must be RS256 or ES256 and verify against Meditate's JWKS; then iss, aud, exp, iat, nonce and
 * sub are checked, and userinfo must name the same sub. Same rules as Nude's MeditateAuth.
 *
 * The refresh token is kept encrypted with a key that never leaves Android's keystore. The access token lives in
 * memory and is refreshed when it runs out. Nothing here is logged.
 */
class RovianId(ctx: Context, private val clientId: String, private val redirectUri: String) {
    private val app = ctx.applicationContext
    private val pending = app.getSharedPreferences("rovian-id-pending", Context.MODE_PRIVATE)
    private val store = app.getSharedPreferences("rovian-id", Context.MODE_PRIVATE)
    private val lock = Mutex()
    private var access: String? = null
    private var accessUntil = 0L

    private val _user = MutableStateFlow(loadUser())
    /** The signed-in person, or null. */
    val user: StateFlow<RovianUser?> = _user.asStateFlow()

    private class Discovery(val authorize: String, val token: String, val jwks: String, val userinfo: String, val revoke: String?)
    private var cached: Discovery? = null

    private fun discovery(): Discovery = cached ?: run {
        val d = try { getJson("$ISSUER/.well-known/openid-configuration") } catch (e: Exception) {
            throw RovianIdError("Couldn't reach Rovian ID. Check your connection and try again.", "discovery_unreachable")
        }
        val https = { k: String -> d.optString(k).takeIf { it.startsWith("https://") } }
        val a = https("authorization_endpoint"); val t = https("token_endpoint"); val j = https("jwks_uri"); val u = https("userinfo_endpoint")
        if (d.optString("issuer") != ISSUER || a == null || t == null || j == null || u == null)
            throw RovianIdError("Rovian ID sent unexpected settings, so sign-in stopped for your safety.", "discovery_mismatch")
        Discovery(a, t, j, u, https("revocation_endpoint")).also { cached = it }
    }

    /** Step 1: the address to open in the browser. Background thread. */
    suspend fun begin(): String = withContext(Dispatchers.IO) {
        val d = discovery()
        sweep()
        val verifier = b64(random(32)); val state = b64(random(24)); val nonce = b64(random(24))
        pending.edit().putString(state, JSONObject().put("v", verifier).put("n", nonce).put("t", System.currentTimeMillis()).toString()).apply()
        val q = linkedMapOf("response_type" to "code", "client_id" to clientId, "redirect_uri" to redirectUri, "scope" to SCOPE,
            "state" to state, "nonce" to nonce, "code_challenge" to challenge(verifier), "code_challenge_method" to "S256")
        d.authorize + (if ('?' in d.authorize) "&" else "?") + q.entries.joinToString("&") { "${it.key}=${enc(it.value)}" }
    }

    fun isCallback(uri: Uri?): Boolean = uri != null && uri.toString().startsWith(redirectUri)

    /** Step 2: the browser came back. Exchanges the code, checks the identity, keeps the session. */
    suspend fun complete(callback: Uri): RovianUser = withContext(Dispatchers.IO) {
        val state = callback.getQueryParameter("state")
        val p = state?.let { pending.getString(it, null) }?.let { runCatching { JSONObject(it) }.getOrNull() }
        if (state != null) pending.edit().remove(state).apply()
        if (state == null || p == null || System.currentTimeMillis() - p.optLong("t") > PENDING_TTL)
            throw RovianIdError("This sign-in link has expired or didn't come from this phone. Please start again.", "state_mismatch")
        callback.getQueryParameter("error")?.let { e ->
            throw RovianIdError(if (e == "access_denied") "You chose not to sign in. Nothing was changed." else "Rovian ID couldn't finish signing you in.", "authorize_$e".take(48))
        }
        val code = callback.getQueryParameter("code") ?: throw RovianIdError("Rovian ID didn't send a sign-in code. Please try again.", "missing_code")
        val d = discovery()
        val tokens = tokenCall(d, "grant_type" to "authorization_code", "code" to code, "redirect_uri" to redirectUri, "client_id" to clientId, "code_verifier" to p.getString("v"))
        val idToken = tokens.optString("id_token").ifBlank { throw RovianIdError("Rovian ID didn't send an identity token.", "missing_id_token") }
        val claims = checkIdToken(idToken, p.getString("n"), d)
        val at = tokens.optString("access_token").ifBlank { throw RovianIdError("Rovian ID didn't send an access token.", "missing_access_token") }
        val info = runCatching { getJson(d.userinfo, at) }.getOrNull()
        if (info != null && info.optString("sub") != claims.optString("sub")) throw RovianIdError("Rovian ID gave two different identities, so sign-in stopped.", "sub_mismatch")
        val src = info ?: claims
        val meta = src.optJSONObject("user_metadata") ?: JSONObject()
        val email = src.optString("email").lowercase()
        val name = listOf(src.optString("name"), meta.optString("full_name"), meta.optString("name"), src.optString("preferred_username"), email.substringBefore('@'))
            .firstOrNull { it.isNotBlank() }?.take(80) ?: "Rovian member"
        val pic = listOf(src.optString("picture"), meta.optString("avatar_url")).firstOrNull { it.startsWith("https://") }
        val u = RovianUser(claims.optString("sub"), name, email, pic)
        lock.withLock { keep(tokens) }
        store.edit().putString("user", JSONObject().put("sub", u.sub).put("name", u.name).put("email", u.email).put("picture", u.picture ?: "").toString()).apply()
        _user.value = u
        u
    }

    /** A current access token for Vale, refreshing it if needed. Null when signed out (or the session has ended). */
    suspend fun token(): String? = withContext(Dispatchers.IO) {
        lock.withLock {
            if (access != null && System.currentTimeMillis() < accessUntil - 60_000) return@withLock access
            val refresh = readSecret() ?: return@withLock null
            val t = try { tokenCall(discovery(), "grant_type" to "refresh_token", "refresh_token" to refresh, "client_id" to clientId) }
            catch (e: RovianIdError) { if (e.code.startsWith("token_4")) clear(); return@withLock null }
            keep(t); access
        }
    }

    fun signOut() {
        val r = readSecret()
        clear()
        if (r != null) Thread {
            runCatching { discovery().revoke?.let { post(it, form("token" to r, "token_type_hint" to "refresh_token", "client_id" to clientId)) } }
        }.start()
    }

    // ------------------------------------------------------------------ tokens

    private fun keep(t: JSONObject) {
        access = t.getString("access_token")
        accessUntil = System.currentTimeMillis() + t.optLong("expires_in", 3600) * 1000
        t.optString("refresh_token").takeIf { it.isNotBlank() }?.let { writeSecret(it) }
    }

    private fun clear() {
        access = null; accessUntil = 0
        store.edit().clear().apply()
        _user.value = null
    }

    private fun tokenCall(d: Discovery, vararg pairs: Pair<String, String>): JSONObject {
        val (status, body) = try { post(d.token, form(*pairs)) } catch (e: Exception) {
            throw RovianIdError("Couldn't reach Rovian ID. Check your connection and try again.", "token_unreachable")
        }
        if (status !in 200..299) throw RovianIdError("Rovian ID didn't accept the sign-in. Please sign in again.", "token_$status")
        return body
    }

    private fun checkIdToken(token: String, nonce: String, d: Discovery): JSONObject {
        fun fail(code: String): Nothing = throw RovianIdError("Couldn't verify your Rovian ID sign-in, so it didn't go ahead. Please try again.", code)
        val parts = token.split('.')
        if (parts.size != 3) fail("id_token_format")
        val header = runCatching { JSONObject(String(unb64(parts[0]))) }.getOrNull() ?: fail("id_token_format")
        val claims = runCatching { JSONObject(String(unb64(parts[1]))) }.getOrNull() ?: fail("id_token_format")
        val alg = header.optString("alg")
        // Only public-key signatures checked against Meditate's JWKS. "none" and HMAC (HS256) are refused.
        if (alg != "RS256" && alg != "ES256") fail("id_token_alg")
        val key = signingKey(d, header.optString("kid").takeIf { it.isNotBlank() }, alg) ?: fail("id_token_key")
        val sig = runCatching { unb64(parts[2]) }.getOrNull() ?: fail("id_token_signature")
        val data = "${parts[0]}.${parts[1]}".toByteArray(Charsets.US_ASCII)
        val ok = runCatching {
            if (alg == "RS256") Signature.getInstance("SHA256withRSA").run { initVerify(key); update(data); verify(sig) }
            else sig.size == 64 && Signature.getInstance("SHA256withECDSA").run { initVerify(key); update(data); verify(rawToDer(sig)) }
        }.getOrDefault(false)
        if (!ok) fail("id_token_signature")
        val now = System.currentTimeMillis() / 1000
        if (claims.optString("iss") != ISSUER) fail("id_token_iss")
        val aud = claims.opt("aud")
        val auds = when (aud) { is String -> listOf(aud); is JSONArray -> (0 until aud.length()).map { aud.optString(it) }; else -> emptyList() }
        if (clientId !in auds) fail("id_token_aud")
        if (!claims.has("exp") || claims.optLong("exp") + SKEW < now) fail("id_token_expired")
        if (claims.has("iat") && claims.optLong("iat") - SKEW > now) fail("id_token_iat")
        if (nonce.isEmpty() || claims.optString("nonce") != nonce) fail("id_token_nonce")
        if (claims.optString("sub").isBlank()) fail("id_token_sub")
        return claims
    }

    private fun signingKey(d: Discovery, kid: String?, alg: String): PublicKey? {
        val keys = runCatching { getJson(d.jwks).optJSONArray("keys") }.getOrNull() ?: return null
        for (i in 0 until keys.length()) {
            val k = keys.optJSONObject(i) ?: continue
            if (kid != null && k.optString("kid") != kid) continue
            if (k.has("alg") && k.optString("alg") != alg) continue
            val key = runCatching {
                when {
                    alg == "RS256" && k.optString("kty") == "RSA" -> KeyFactory.getInstance("RSA").generatePublic(RSAPublicKeySpec(BigInteger(1, unb64(k.getString("n"))), BigInteger(1, unb64(k.getString("e")))))
                    alg == "ES256" && k.optString("kty") == "EC" && k.optString("crv") == "P-256" -> {
                        val params = AlgorithmParameters.getInstance("EC").apply { init(ECGenParameterSpec("secp256r1")) }.getParameterSpec(ECParameterSpec::class.java)
                        KeyFactory.getInstance("EC").generatePublic(ECPublicKeySpec(ECPoint(BigInteger(1, unb64(k.getString("x"))), BigInteger(1, unb64(k.getString("y")))), params))
                    }
                    else -> null
                }
            }.getOrNull()
            if (key != null) return key
        }
        return null
    }

    // ------------------------------------------------------------------ the refresh token, encrypted by the keystore

    private fun keystoreKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
        return g.generateKey()
    }

    private fun writeSecret(s: String) {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, keystoreKey()) }
        val ct = c.doFinal(s.toByteArray())
        store.edit().putString("rt", b64(c.iv) + "." + b64(ct)).apply()
    }

    private fun readSecret(): String? = runCatching {
        val (iv, ct) = store.getString("rt", null)!!.split('.')
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, keystoreKey(), GCMParameterSpec(128, unb64(iv))) }
        String(c.doFinal(unb64(ct)))
    }.getOrNull()

    private fun loadUser(): RovianUser? = runCatching {
        val j = JSONObject(store.getString("user", null)!!)
        RovianUser(j.getString("sub"), j.getString("name"), j.optString("email"), j.optString("picture").ifBlank { null })
    }.getOrNull()

    private fun sweep() {
        val e = pending.edit()
        pending.all.forEach { (k, v) -> if (runCatching { System.currentTimeMillis() - JSONObject(v as String).optLong("t") > PENDING_TTL }.getOrDefault(true)) e.remove(k) }
        e.apply()
    }

    companion object {
        /** Meditate, Rovian's official account. */
        const val ISSUER = "https://paphunkdmywsyxnqviec.supabase.co/auth/v1"
        const val SCOPE = "openid email profile"
        private const val PENDING_TTL = 10 * 60_000L
        private const val SKEW = 60L
        private const val KEY_ALIAS = "rovian-id-refresh"

        private val rng = SecureRandom()
        private fun random(n: Int) = ByteArray(n).also { rng.nextBytes(it) }
        fun b64(b: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(b)
        fun unb64(s: String): ByteArray = Base64.getUrlDecoder().decode(s)
        private fun challenge(v: String) = b64(MessageDigest.getInstance("SHA-256").digest(v.toByteArray(Charsets.US_ASCII)))
        private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
        private fun form(vararg p: Pair<String, String>) = p.joinToString("&") { "${it.first}=${enc(it.second)}" }

        internal fun getJson(url: String, bearer: String? = null): JSONObject {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 10_000; c.readTimeout = 15_000
            c.setRequestProperty("accept", "application/json")
            bearer?.let { c.setRequestProperty("authorization", "Bearer $it") }
            if (c.responseCode !in 200..299) error("HTTP ${c.responseCode}")
            return JSONObject(c.inputStream.bufferedReader().readText())
        }

        private fun post(url: String, body: String): Pair<Int, JSONObject> {
            val c = URL(url).openConnection() as HttpURLConnection
            c.requestMethod = "POST"; c.doOutput = true; c.connectTimeout = 10_000; c.readTimeout = 15_000
            c.setRequestProperty("content-type", "application/x-www-form-urlencoded"); c.setRequestProperty("accept", "application/json")
            c.outputStream.use { it.write(body.toByteArray()) }
            val code = c.responseCode
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.readText().orEmpty()
            return code to (runCatching { JSONObject(text) }.getOrDefault(JSONObject()))
        }

        /** JWS ES256 signatures are r‖s (64 bytes); Java wants DER. */
        fun rawToDer(raw: ByteArray): ByteArray {
            fun int(b: ByteArray): ByteArray {
                var x = b.dropWhile { it == 0.toByte() }.toByteArray()
                if (x.isEmpty()) x = byteArrayOf(0)
                if (x[0] < 0) x = byteArrayOf(0) + x
                return byteArrayOf(0x02, x.size.toByte()) + x
            }
            val body = int(raw.copyOfRange(0, 32)) + int(raw.copyOfRange(32, 64))
            return byteArrayOf(0x30, body.size.toByte()) + body
        }
    }
}
