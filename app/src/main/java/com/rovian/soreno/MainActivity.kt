package com.rovian.soreno

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.rovian.soreno.account.Account
import com.rovian.soreno.account.RovianIdError
import com.rovian.soreno.data.Catalog
import com.rovian.soreno.data.Installed
import com.rovian.soreno.data.Release
import com.rovian.soreno.data.RovianApp
import com.rovian.soreno.data.Updated
import com.rovian.soreno.data.Updates
import com.rovian.soreno.ui.RovianApp
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
    private var apps by mutableStateOf<List<RovianApp>?>(null)
    private var releases by mutableStateOf<List<Release>>(emptyList())
    private var installed by mutableStateOf<Map<String, Installed?>>(emptyMap())
    /** Updates that finished since you last looked, for a "Nebula is now 3.6" message. */
    private var landed by mutableStateOf<List<Updated>>(emptyList())
    private var openUpdates by mutableStateOf(0)
    private var loadedAt = 0L
    private var error by mutableStateOf<String?>(null)
    private var authMessage by mutableStateOf<String?>(null)
    private var openYou by mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            RovianApp(apps, releases, installed, error, onRetry = { load() }, onChanged = { scan() }, authMessage = authMessage, openYou = openYou,
                landed = landed, onLandedShown = { landed = emptyList() }, openUpdates = openUpdates)
        }
        load()
        Updates.schedule(this)
        handle(intent)
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handle(intent) }

    /** Rovian ID sends you back to rovian://auth/callback after you sign in. */
    private fun handle(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_UPDATES, false) == true) { openUpdates++; intent.removeExtra(EXTRA_UPDATES) }
        val data = intent?.data ?: return
        val id = Account.id(this)
        if (!id.isCallback(data)) return
        setIntent(Intent(intent).setData(null))
        openYou++
        lifecycleScope.launch { authMessage = try { id.complete(data); null } catch (e: RovianIdError) { e.userMessage } }
    }

    /** Back in the app: look at what's installed now, and read the catalogue again if it's been a while. */
    override fun onResume() {
        super.onResume(); scan()
        if (apps != null && System.currentTimeMillis() - loadedAt > 10 * 60_000L) load(quiet = true)
    }

    private fun load(quiet: Boolean = false) {
        if (!quiet) error = null
        lifecycleScope.launch {
            try {
                val list = Catalog.fetch()
                apps = list; loadedAt = System.currentTimeMillis(); scan()
                releases = Catalog.releases(list)
            } catch (e: Exception) { if (!quiet) error = "Couldn't reach the Rovian catalogue. Check your connection." }
        }
    }

    private fun scan() {
        apps?.let { list ->
            installed = list.associate { it.id to Catalog.installed(this, it) }
            val now = Updates.settle(this, list, installed)
            if (now.isNotEmpty()) landed = landed + now
        }
    }

    companion object { const val EXTRA_UPDATES = "com.rovian.soreno.UPDATES" }
}

/** Android's installer reports back here; when it needs you to confirm, we show its screen. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -999) == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            val confirm = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
            else @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_INTENT)
            confirm?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }
}
