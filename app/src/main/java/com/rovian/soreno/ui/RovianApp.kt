package com.rovian.soreno.ui

import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.rounded.AutoAwesome
import com.rovian.soreno.data.Defender
import com.rovian.soreno.data.Verdict
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.rovian.soreno.data.CalendarError
import com.rovian.soreno.data.CalendarEvent
import com.rovian.soreno.data.Installed
import com.rovian.soreno.data.ReleaseCalendar
import com.rovian.soreno.data.Updated
import com.rovian.soreno.data.Updates
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.collectAsState
import com.rovian.soreno.account.Account
import com.rovian.soreno.account.ValeError
import com.rovian.soreno.account.ValeMe
import com.rovian.soreno.data.Catalog
import com.rovian.soreno.data.Release
import com.rovian.soreno.data.RovianApp
import com.rovian.soreno.design.BlackPill
import com.rovian.soreno.design.Rovian
import com.rovian.soreno.design.TabBar
import com.rovian.soreno.design.Tag
import com.rovian.soreno.design.TwoTone
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Everything the Rovian app shows. [apps] null = still loading; [error] = the catalogue couldn't be read. */
@Composable
fun RovianApp(apps: List<RovianApp>?, releases: List<Release>, installed: Map<String, Installed?>, error: String?, onRetry: () -> Unit, onChanged: () -> Unit,
              authMessage: String? = null, openYou: Int = 0,
              landed: List<Updated> = emptyList(), onLandedShown: () -> Unit = {}, openUpdates: Int = 0) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("rovian", Context.MODE_PRIVATE) }
    var localName by remember { mutableStateOf(prefs.getString("name", null)) }
    val id = remember { Account.id(ctx) }
    val user by id.user.collectAsState()
    var me by remember { mutableStateOf<ValeMe?>(null) }
    var accountMessage by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(user?.sub) {
        me = null
        if (user != null) me = try { Account.vale(ctx).me() } catch (e: ValeError) { accountMessage = e.userMessage; null }
    }
    // Signed in, Rovian calls you by your Rovian ID's first name; otherwise by the name you gave it on this phone.
    val name = user?.name?.substringBefore(' ')?.takeIf { it.isNotBlank() } ?: localName
    var tab by remember { mutableStateOf(0) }
    var shelf by remember { mutableStateOf(Shelf.ALL) }
    var pinned by remember { mutableStateOf(prefs.getStringSet("pinned", emptySet())!!.toSet()) }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    val progress = remember { mutableStateMapOf<String, Float>() }
    var toast by remember { mutableStateOf<String?>(null) }
    var askName by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(toast) { if (toast != null) { delay(3200); toast = null } }
    LaunchedEffect(openYou) { if (openYou > 0) { tab = 4; askName = false } }
    // From an "update ready" notification: straight to the Updates shelf.
    LaunchedEffect(openUpdates) { if (openUpdates > 0) { tab = 1; shelf = Shelf.UPDATES } }
    // "Nebula is now 3.6": said once, when Android has finished an update Rovian started.
    LaunchedEffect(landed) { if (landed.isNotEmpty()) { toast = landed.joinToString(" · ") { "${it.name} is now ${it.to}" }; onLandedShown() } }
    var notesFor by remember { mutableStateOf<RovianApp?>(null) }
    var events by remember { mutableStateOf<List<CalendarEvent>>(emptyList()) }
    var admin by remember { mutableStateOf(false) }
    LaunchedEffect(tab, user?.sub) {
        if (tab == 0 || tab == 2) events = runCatching { ReleaseCalendar.events() }.getOrDefault(events)
        if (tab == 2) admin = ReleaseCalendar.isAdmin(if (user != null) id.token() else null)
    }
    // The app page open on top, the Get sheet, and each install's stage and Defender's verdict.
    var page by remember { mutableStateOf<RovianApp?>(null) }
    var getFor by remember { mutableStateOf<List<RovianApp>>(emptyList()) }
    val working = remember { mutableStateMapOf<String, Working>() }
    val verdicts = remember { mutableStateMapOf<String, Verdict>() }
    var autoUpdates by remember { mutableStateOf(Updates.auto(ctx)) }
    var alertsDismissed by remember { mutableStateOf(prefs.getBoolean("alertsDismissed", false)) }
    var canNotify by remember { mutableStateOf(Updates.canNotify(ctx)) }
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        canNotify = granted
        if (!granted) { alertsDismissed = true; prefs.edit().putBoolean("alertsDismissed", true).apply() }
        toast = if (granted) "Soreno will tell you when an update is ready" else "Update alerts are off. You can turn them on in Android's settings."
    }
    val signIn: () -> Unit = { scope.launch { accountMessage = Account.signIn(ctx) } }

    if ((name == null && openYou == 0) || askName) {
        NamePrompt(localName.orEmpty(), onSignIn = signIn, message = authMessage ?: accountMessage) { n ->
            prefs.edit().putString("name", n.trim()).apply(); localName = n.trim(); askName = false
        }
        return
    }
    if (apps == null) {
        Box(Modifier.fillMaxSize().background(Rovian.warmBrush), contentAlignment = Alignment.Center) {
            if (error != null) Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(30.dp)) {
                Text(error, style = Rovian.body.copy(color = Color.White))
                Spacer(Modifier.height(16.dp)); BlackPill("Try again", onClick = onRetry)
            } else Text("Getting the catalogue…", style = Rovian.body.copy(color = Color.White))
        }
        return
    }
    val states = apps.associate { it.id to stateOf(it, installed[it.id]) }
    val installing = remember(installed, progress.size, working.size) { apps.filter { Updates.pending(ctx, it.id) && it.id !in progress && it.id !in working }.map { it.id }.toSet() }
    val history = remember(installed, landed) { Updates.history(ctx) }
    val extras = HomeExtras(installed, installing, history, askAlerts = !canNotify && !alertsDismissed && Build.VERSION.SDK_INT >= 33)
    val onAlerts: (Boolean) -> Unit = { yes ->
        if (yes && Build.VERSION.SDK_INT >= 33) askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        else { alertsDismissed = true; prefs.edit().putBoolean("alertsDismissed", true).apply() }
    }

    fun act(a: RovianApp) {
        when (states[a.id]) {
            State.INSTALLED -> when {
                a.building != null && a.id !in installing -> toast = "${a.name}'s next version is being built. Soreno will tell you when it's ready."
                !Catalog.open(ctx, a) -> toast = "Couldn't open ${a.name}"
            }
            State.UPDATE, State.AVAILABLE -> if (a.id !in progress && a.id !in installing && a.id !in working) getFor = listOf(a)
            State.PC_ONLY -> toast = "${a.name} is for Windows. Get it from the Rovian installer on your PC."
            State.WEB -> runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/thysbango-star")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            else -> toast = "${a.name} is coming soon"
        }
    }

    /** After you confirm: download each app, let Rovian Defender check it, then hand it to Android. */
    fun get(list: List<RovianApp>) = list.forEach { a ->
        scope.launch {
            val update = states[a.id] == State.UPDATE
            working[a.id] = Working(progress = 0f); progress[a.id] = 0f
            try {
                val f = Catalog.download(ctx, a) { p -> working[a.id] = Working(progress = p); progress[a.id] = p }
                progress.remove(a.id)
                working[a.id] = Working(checking = true)
                val v = withContext(Dispatchers.IO) { Defender.check(ctx, a, f) }
                delay(900)   // long enough to see what Defender looked at
                verdicts[a.id] = v
                if (v.blocked) {
                    f.delete(); working.remove(a.id)
                    toast = "Rovian Defender stopped ${a.name}: " + (v.checks.firstOrNull { it.blocks && !it.ok }?.title?.lowercase() ?: "it didn't pass")
                    return@launch
                }
                working[a.id] = Working(installing = true)
                Updates.started(ctx, a, installed[a.id])
                Catalog.commit(ctx, a, f, silent = update && Catalog.installedBySoreno(ctx, a))
                toast = if (update && Catalog.installedBySoreno(ctx, a) && Build.VERSION.SDK_INT >= 31) "Updating ${a.name}…" else "Android will ask you to confirm ${a.name}"
            } catch (e: Exception) { toast = e.message ?: "Couldn't get ${a.name}"; Updates.forget(ctx, a.id) }
            progress.remove(a.id); working.remove(a.id); onChanged()
        }
    }

    Box(Modifier.fillMaxSize()) {
        AnimatedContent(tab, transitionSpec = { (fadeIn(spring(stiffness = 500f)) + scaleIn(spring(dampingRatio = 0.86f, stiffness = 420f), initialScale = 0.96f)) togetherWith fadeOut(spring(stiffness = 700f)) }, label = "tabs") { t ->
            Box(Modifier.fillMaxSize().padding(bottom = if (t == 2 || t == 3) 0.dp else 86.dp)) {
                when (t) {
                    0 -> TodayScreen(name.orEmpty(), stories(apps, states, events)) { page = it }
                    1 -> HomeScreen(name.orEmpty(), apps, states, pinned, shelf, onShelf = { shelf = it },
                        onPin = { a -> pinned = if (a.id in pinned) pinned - a.id else pinned + a.id; prefs.edit().putStringSet("pinned", pinned).apply() },
                        onAction = { act(it) }, onSearch = { tab = 3 }, onUpdates = { shelf = Shelf.UPDATES }, progress = progress,
                        extras = extras, onNotes = { notesFor = it }, onAlerts = onAlerts, onOpen = { page = it })
                    2 -> ReleasesScreen(apps, releases, name.orEmpty(), onOpen = { page = it }, events = events, admin = admin,
                        onSave = { e ->
                            val t = id.token()
                            if (t == null) "Sign in with your Rovian ID first."
                            else try { val saved = ReleaseCalendar.save(e, t); events = events.filter { it.id != saved.id } + saved; null }
                            catch (x: CalendarError) { x.userMessage }
                        },
                        onDelete = { e ->
                            val t = id.token()
                            if (t == null || e.id == null) "Sign in with your Rovian ID first."
                            else try { ReleaseCalendar.delete(e.id, t); events = events.filter { it.id != e.id }; null }
                            catch (x: CalendarError) { x.userMessage }
                        })
                    3 -> AppsScreen(apps, states, selected,
                        onToggle = { a -> if (states[a.id] == State.AVAILABLE || states[a.id] == State.UPDATE) selected = if (a.id in selected) selected - a.id else selected + a.id else page = a },
                        onSelectAll = { selected = apps.filter { states[it.id] == State.AVAILABLE || states[it.id] == State.UPDATE }.map { it.id }.toSet() },
                        onClear = { selected = emptySet() },
                        onInstall = { val go = apps.filter { it.id in selected }; selected = emptySet(); if (go.isNotEmpty()) getFor = go },
                        onBack = { tab = 0 })
                    else -> YouScreen(localName.orEmpty(), onName = { askName = true }, apps = apps.size, checkedAt = null,
                        user = user, me = me, message = authMessage ?: accountMessage, onSignIn = signIn,
                        onSignOut = { id.signOut(); me = null; accountMessage = null },
                        autoUpdates = autoUpdates, onAutoUpdates = { autoUpdates = it; Updates.setAuto(ctx, it) })
                }
            }
        }
        if (tab != 2 && tab != 3) TabBar(
            listOf(Icons.Rounded.AutoAwesome to "Today", Icons.Rounded.Home to "Apps", Icons.Rounded.CalendarMonth to "Calendar", Icons.Rounded.GridView to "All apps", Icons.Rounded.Person to "You"),
            selected = tab, modifier = Modifier.align(Alignment.BottomCenter),
        ) { tab = it }
        // An app's page slides in over everything; the Get sheet rises over that.
        AnimatedContent(page, transitionSpec = {
            (slideInHorizontally(spring(dampingRatio = 0.9f, stiffness = 380f)) { it } + fadeIn(tween(160))) togetherWith
                (slideOutHorizontally(spring(dampingRatio = 1f, stiffness = 500f)) { it } + fadeOut(tween(140)))
        }, label = "page") { a ->
            if (a != null) AppPage(a, states[a.id] ?: State.SOON, installed[a.id], working[a.id] ?: if (a.id in installing) Working(installing = true) else null,
                verdicts[a.id], onGet = { act(a) }, onBack = { page = null }, onNotes = { notesFor = a })
        }
        if (getFor.isNotEmpty()) {
            val list = getFor
            val activity = ctx as? androidx.fragment.app.FragmentActivity
            GetSheet(list, user?.name ?: name?.takeIf { it.isNotBlank() } ?: "This phone", update = list.all { states[it.id] == State.UPDATE },
                authenticate = {
                    if (activity == null) null
                    else confirmIdentity(activity, if (list.size == 1) "${if (states[list[0].id] == State.UPDATE) "Update" else "Get"} ${list[0].name}" else "Get ${list.size} apps",
                        "Confirm it's you")
                },
                onConfirmed = { getFor = emptyList(); get(list) }, onCancel = { getFor = emptyList() })
        }
        notesFor?.let { a ->
            NotesSheet(a, states[a.id] ?: State.SOON, onUpdate = { notesFor = null; act(a) }, onClose = { notesFor = null })
            androidx.activity.compose.BackHandler { notesFor = null }
        }
        toast?.let { Box(Modifier.fillMaxSize().navigationBarsPadding().padding(bottom = 110.dp, start = 20.dp, end = 20.dp), contentAlignment = Alignment.BottomCenter) { Tag(it) } }
    }
    // Releases has no tab bar of its own in the design; back returns home.
    androidx.activity.compose.BackHandler(page != null && notesFor == null && getFor.isEmpty()) { page = null }
    androidx.activity.compose.BackHandler(tab != 0 && page == null && notesFor == null && getFor.isEmpty()) { tab = 0 }
}

/** First run: sign in with your Rovian ID, or just tell Soreno what to call you (that stays on this phone). */
@Composable
fun NamePrompt(start: String, onSignIn: () -> Unit = {}, message: String? = null, onDone: (String) -> Unit) {
    var n by remember { mutableStateOf(start) }
    Column(Modifier.fillMaxSize().background(Rovian.warmBrush).padding(horizontal = 24.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center) {
        TwoTone("Hey,", "who's this?", mutedColor = Color.White.copy(alpha = 0.6f), strongColor = Color.White)
        Spacer(Modifier.height(10.dp))
        Text("Tell Soreno what to call you. It stays on this phone.", style = Rovian.body.copy(color = Color.White.copy(alpha = 0.85f)))
        Spacer(Modifier.height(24.dp))
        Box(Modifier.fillMaxWidth().height(56.dp).clip(CircleShape).background(Color(0x40FFFFFF)).padding(horizontal = 22.dp), contentAlignment = Alignment.CenterStart) {
            if (n.isEmpty()) Text("Your first name", style = Rovian.label.copy(color = Color.White.copy(alpha = 0.6f)))
            BasicTextField(n, { n = it.take(30) }, singleLine = true, textStyle = Rovian.label.copy(color = Color.White), cursorBrush = SolidColor(Color.White), modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(14.dp))
        BlackPill(if (n.isBlank()) "Skip" else "Continue", Modifier.fillMaxWidth()) { onDone(n) }
        Spacer(Modifier.height(10.dp))
        BlackPill("Sign in with Rovian ID", Modifier.fillMaxWidth(), white = true, onClick = onSignIn)
        message?.let { Text(it, style = Rovian.small.copy(color = Color.White), modifier = Modifier.padding(top = 12.dp)) }
    }
}
