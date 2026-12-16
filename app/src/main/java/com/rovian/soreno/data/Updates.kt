package com.rovian.soreno.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.rovian.soreno.MainActivity
import com.rovian.soreno.R
import com.rovian.soreno.ui.State
import com.rovian.soreno.ui.stateOf
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.util.concurrent.TimeUnit

/** One update Rovian put on this phone: which app, from and to which version, and when. */
data class Updated(val app: String, val name: String, val from: String, val to: String, val at: Instant)

/**
 * Rovian's memory of updates. It remembers the updates it started (so it can tell you when Android has finished
 * installing them), the ones that landed, and which updates it has already told you about.
 */
object Updates {
    private const val PREFS = "rovian-updates"
    private const val CHANNEL = "updates"

    /** Checks for updates every few hours while the phone has a connection, and tells you when one is ready. */
    fun schedule(ctx: Context) {
        val work = PeriodicWorkRequestBuilder<UpdateWorker>(4, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("rovian-updates", ExistingPeriodicWorkPolicy.KEEP, work)
    }

    /** Remembers that an update started, so its landing can be recognised. */
    fun started(ctx: Context, app: RovianApp, from: Installed?) {
        val p = app.android ?: return
        prefs(ctx).edit().putString("pending:${app.id}", JSONObject()
            .put("name", app.name).put("from", from?.label ?: "").put("to", p.label).put("code", p.versionCode ?: -1L)
            .put("t", System.currentTimeMillis()).toString()).apply()
    }

    /**
     * Looks at what's installed now: any update that started and has landed is moved into the history.
     * Returns the ones that landed since the last look, for a "Nebula is now 3.6" message.
     */
    fun settle(ctx: Context, apps: List<RovianApp>, installed: Map<String, Installed?>): List<Updated> {
        val sp = prefs(ctx)
        val landed = mutableListOf<Updated>()
        for (a in apps) {
            val raw = sp.getString("pending:${a.id}", null) ?: continue
            val j = runCatching { JSONObject(raw) }.getOrNull() ?: continue
            val have = installed[a.id] ?: continue
            val code = j.optLong("code", -1L)
            val done = if (code > 0) have.versionCode >= code else have.label == j.optString("to")
            if (done) {
                landed += Updated(a.id, j.optString("name"), j.optString("from"), have.label, Instant.now())
                sp.edit().remove("pending:${a.id}").apply()
            }
        }
        if (landed.isNotEmpty()) {
            val all = (landed + history(ctx)).take(30)
            sp.edit().putString("history", JSONArray(all.map {
                JSONObject().put("app", it.app).put("name", it.name).put("from", it.from).put("to", it.to).put("at", it.at.toString())
            }).toString()).apply()
        }
        return landed
    }

    /** Update apps Soreno installed by itself (on by default; Wi-Fi or mobile data, whenever the check runs). */
    fun auto(ctx: Context) = prefs(ctx).getBoolean("auto", true)
    fun setAuto(ctx: Context, on: Boolean) = prefs(ctx).edit().putBoolean("auto", on).apply()
    fun forget(ctx: Context, appId: String) = prefs(ctx).edit().remove("pending:$appId").apply()

    /**
     * Whether Soreno started an update for this app that Android hasn't finished yet. Forgotten after 15 minutes,
     * so a cancelled install doesn't say "Installing…" for ever.
     */
    fun pending(ctx: Context, appId: String): Boolean {
        val sp = prefs(ctx)
        val raw = sp.getString("pending:$appId", null) ?: return false
        val t = runCatching { JSONObject(raw).optLong("t") }.getOrDefault(0L)
        if (System.currentTimeMillis() - t > 15 * 60_000L) { sp.edit().remove("pending:$appId").apply(); return false }
        return true
    }

    fun history(ctx: Context): List<Updated> = runCatching {
        val arr = JSONArray(prefs(ctx).getString("history", "[]"))
        (0 until arr.length()).map { i -> arr.getJSONObject(i).let {
            Updated(it.getString("app"), it.getString("name"), it.optString("from"), it.getString("to"), Instant.parse(it.getString("at")))
        } }
    }.getOrDefault(emptyList())

    fun canNotify(ctx: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Tells you about updates you haven't been told about yet. One notification, however many apps. */
    fun announce(ctx: Context, apps: List<RovianApp>, installed: Map<String, Installed?>) {
        val sp = prefs(ctx)
        val told = sp.getStringSet("told", emptySet())!!
        val ready = apps.filter { stateOf(it, installed[it.id]) == State.UPDATE }
        val key = { a: RovianApp -> "${a.id}@${a.android?.versionCode ?: a.android?.version}" }
        val fresh = ready.filter { key(it) !in told }
        sp.edit().putStringSet("told", ready.map(key).toSet()).apply()
        if (fresh.isEmpty() || !canNotify(ctx)) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "App updates", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "When an app has an update ready in Soreno"
        })
        val title = if (ready.size == 1) "${ready[0].name} ${ready[0].android!!.label} is ready" else "${ready.size} updates are ready in Soreno"
        val text = if (ready.size == 1) "Tap to update in Soreno." else ready.joinToString(", ") { "${it.name} ${it.android!!.label}" }
        val open = PendingIntent.getActivity(ctx, 7, Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_UPDATES, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, CHANNEL).setSmallIcon(R.drawable.ic_stat_rovian).setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text)).setContentIntent(open).setAutoCancel(true).build()
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(ctx).notify(7, n)
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

/** The background check: reads the catalogue, notes landed updates, and announces new ones. */
class UpdateWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result = try {
        val ctx = applicationContext
        val apps = Catalog.fetch()
        var installed = apps.associate { it.id to Catalog.installed(ctx, it) }
        Updates.settle(ctx, apps, installed)
        // Automatic updates: apps Soreno installed, on Android 12 and later, after Defender has checked each one.
        if (Updates.auto(ctx) && android.os.Build.VERSION.SDK_INT >= 31) {
            for (a in apps.filter { stateOf(it, installed[it.id]) == State.UPDATE && Catalog.installedBySoreno(ctx, it) }) {
                runCatching {
                    Updates.started(ctx, a, installed[a.id])
                    val v = Catalog.install(ctx, a, {}, silent = true)
                    if (v.blocked) Updates.forget(ctx, a.id)
                }.onFailure { Updates.forget(ctx, a.id) }
            }
            installed = apps.associate { it.id to Catalog.installed(ctx, it) }
        }
        Updates.announce(ctx, apps, installed)
        Result.success()
    } catch (e: Exception) { Result.retry() }
}
