package com.rovian.soreno.account

import android.content.Context
import android.content.Intent
import android.net.Uri

/** The Rovian app's Rovian ID (Meditate) and Vale storage. One of each for the whole app. */
object Account {
    const val CLIENT_ID = "640dd5c9-f246-46cf-913c-51ef06011452"
    const val REDIRECT = "soreno://auth/callback"

    @Volatile private var one: RovianId? = null
    fun id(ctx: Context): RovianId = one ?: synchronized(this) { one ?: RovianId(ctx.applicationContext, CLIENT_ID, REDIRECT).also { one = it } }
    fun vale(ctx: Context) = Vale(id(ctx))

    /** Opens Rovian ID's sign-in page in the browser. Returns a message to show if it couldn't. */
    suspend fun signIn(ctx: Context): String? = try {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(id(ctx).begin())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); null
    } catch (e: RovianIdError) { e.userMessage } catch (e: Exception) { "Couldn't open the sign-in page." }
}
