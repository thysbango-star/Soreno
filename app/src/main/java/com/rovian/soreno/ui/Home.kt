package com.rovian.soreno.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rovian.soreno.data.Installed
import com.rovian.soreno.data.RovianApp
import com.rovian.soreno.data.Updated
import com.rovian.soreno.design.BlackPill
import com.rovian.soreno.design.CircleButton
import com.rovian.soreno.design.Grow
import com.rovian.soreno.design.Rovian
import com.rovian.soreno.design.TwoTone
import com.rovian.soreno.design.press
import com.rovian.soreno.design.quietClick
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.absoluteValue
import kotlin.math.roundToInt
import kotlin.math.sign

enum class Shelf(val label: String) { ALL("All"), INSTALLED("Installed"), UPDATES("Updates"), SOON("Coming soon") }

/** The apps a shelf holds. Updates also holds installed apps whose next version is being built. */
fun shelfOf(shelf: Shelf, apps: List<RovianApp>, states: Map<String, State>, pinned: Set<String>): List<RovianApp> = apps.filter { a ->
    val s = states[a.id] ?: State.SOON
    when (shelf) {
        Shelf.ALL -> s != State.WEB
        Shelf.INSTALLED -> s == State.INSTALLED || s == State.UPDATE
        Shelf.UPDATES -> s == State.UPDATE || (s == State.INSTALLED && a.building != null)
        Shelf.SOON -> s == State.SOON || s == State.PC_ONLY
    }
}.sortedWith(compareByDescending<RovianApp> { states[it.id] == State.UPDATE }.thenByDescending { it.id in pinned })

/** What the Home screen needs to know beyond the apps themselves. */
data class HomeExtras(
    val installed: Map<String, Installed?> = emptyMap(),
    /** Apps whose update Rovian started and Android is still installing. */
    val installing: Set<String> = emptySet(),
    val history: List<Updated> = emptyList(),
    /** Show the "tell me when updates are ready" card. */
    val askAlerts: Boolean = false,
)

/** "Hey, Catherine", for Rovian: your name, your shelves, the apps as big cards. */
@Composable
fun HomeScreen(
    name: String, apps: List<RovianApp>, states: Map<String, State>, pinned: Set<String>, shelf: Shelf,
    onShelf: (Shelf) -> Unit, onPin: (RovianApp) -> Unit, onAction: (RovianApp) -> Unit, onSearch: () -> Unit, onUpdates: () -> Unit,
    progress: Map<String, Float>, pager: PagerState? = null,
    extras: HomeExtras = HomeExtras(), onNotes: (RovianApp) -> Unit = {}, onAlerts: (Boolean) -> Unit = {},
    onOpen: (RovianApp) -> Unit = {},
) {
    val counts = Shelf.entries.associateWith { shelfOf(it, apps, states, pinned).size }
    val updates = states.values.count { it == State.UPDATE }
    Column(Modifier.fillMaxSize().background(Rovian.warmBrush).statusBarsPadding()) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(52.dp).clip(CircleShape).background(Rovian.Blush), contentAlignment = Alignment.Center) {
                Text(name.take(1).uppercase().ifBlank { "R" }, style = Rovian.heading.copy(color = Rovian.OrangeDeep))
            }
            Grow()
            CircleButton(Icons.Rounded.Search, "Search", onColour = true, onClick = onSearch)
            Spacer(Modifier.width(10.dp))
            CircleButton(Icons.Rounded.Notifications, "Updates", onColour = true, badge = updates, onClick = onUpdates)
        }
        TwoTone("Hey,", name.ifBlank { "there" }, mutedColor = Color.White.copy(alpha = 0.6f), strongColor = Color.White, modifier = Modifier.padding(start = 22.dp, top = 14.dp))
        ShelfBar(shelf, counts, updates, Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp), onShelf)
        // A line that says what this shelf holds; it rolls to the new words when the shelf changes.
        AnimatedContent(summary(shelf, counts, updates, apps, states), transitionSpec = {
            (slideInVertically(spring(dampingRatio = 0.8f, stiffness = 420f)) { it } + fadeIn(tween(180))) togetherWith
                (slideOutVertically(tween(160)) { -it } + fadeOut(tween(120)))
        }, label = "summary", modifier = Modifier.padding(start = 24.dp, top = 12.dp, bottom = 8.dp)) { line ->
            Text(line, style = Rovian.small.copy(color = Color.White.copy(alpha = 0.85f)))
        }
        AnimatedContent(shelf, transitionSpec = {
            val dir = (targetState.ordinal - initialState.ordinal).sign.toFloat().takeIf { it != 0f } ?: 1f
            (slideInHorizontally(spring(dampingRatio = 0.86f, stiffness = 380f)) { (it * 0.35f * dir).roundToInt() } + fadeIn(tween(220))) togetherWith
                (slideOutHorizontally(spring(dampingRatio = 1f, stiffness = 520f)) { (-it * 0.25f * dir).roundToInt() } + fadeOut(tween(150)))
        }, label = "shelf", modifier = Modifier.weight(1f)) { s ->
            val shown = shelfOf(s, apps, states, pinned)
            Column(Modifier.fillMaxSize()) {
                if (s == Shelf.UPDATES && extras.askAlerts) AlertsCard(onAlerts)
                if (shown.isEmpty()) EmptyShelf(s, extras.history)
                else {
                    val ps = if (s == Shelf.ALL && pager != null) pager else rememberPagerState { shown.size }
                    HorizontalPager(ps, Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(horizontal = 20.dp), pageSpacing = 12.dp,
                        key = { shown.getOrNull(it)?.id ?: it }) { page ->
                        val app = shown.getOrNull(page) ?: return@HorizontalPager
                        val off = (ps.currentPage - page + ps.currentPageOffsetFraction).absoluteValue.coerceAtMost(1f)
                        val deal = remember { Animatable(if (page < 3) 0f else 1f) }
                        LaunchedEffect(Unit) { kotlinx.coroutines.delay(page * 70L); deal.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 260f)) }
                        AppCard(app, states[app.id] ?: State.SOON, app.id in pinned, progress[app.id], app.id in extras.installing, extras.installed[app.id],
                            onPin = { onPin(app) }, onAction = { onAction(app) }, onNotes = { onNotes(app) }, onOpen = { onOpen(app) },
                            modifier = Modifier.graphicsLayer {
                                // Cards are dealt in when a shelf opens, then breathe with the swipe.
                                val d = deal.value
                                val k = (1f - 0.06f * off) * (0.92f + 0.08f * d)
                                scaleX = k; scaleY = k
                                alpha = (1f - 0.3f * off) * d.coerceIn(0f, 1f)
                                translationY = (1f - d) * 90.dp.toPx()
                                rotationZ = (1f - d) * -4f
                            })
                    }
                }
            }
        }
    }
}

private fun summary(shelf: Shelf, counts: Map<Shelf, Int>, updates: Int, apps: List<RovianApp>, states: Map<String, State>): String {
    val here = states.values.count { it == State.INSTALLED || it == State.UPDATE }
    val coming = apps.count { it.building != null && states[it.id] == State.INSTALLED }
    return when (shelf) {
        Shelf.ALL -> "${counts[Shelf.ALL]} apps · $here on this phone"
        Shelf.INSTALLED -> if (here == 0) "Nothing installed yet" else "$here on this phone"
        Shelf.UPDATES -> when {
            updates > 0 && coming > 0 -> "$updates ready · $coming on its way"
            updates > 0 -> if (updates == 1) "1 update ready" else "$updates updates ready"
            coming > 0 -> "$coming on its way"
            else -> "Everything's up to date"
        }
        Shelf.SOON -> "${counts[Shelf.SOON]} on their way"
    }
}

/** The shelves, with a white pill that slides to the one you pick. */
@Composable
private fun ShelfBar(shelf: Shelf, counts: Map<Shelf, Int>, updates: Int, modifier: Modifier, onShelf: (Shelf) -> Unit) {
    val density = LocalDensity.current
    val spots = remember { mutableStateMapOf<Shelf, Pair<Float, Float>>() }
    val target = spots[shelf]
    val x by animateFloatAsState(target?.first ?: 0f, spring(dampingRatio = 0.78f, stiffness = 380f), label = "x")
    val w by animateFloatAsState(target?.second ?: 0f, spring(dampingRatio = 0.78f, stiffness = 380f), label = "w")
    Box(modifier.fillMaxWidth().height(48.dp).clip(CircleShape).background(Rovian.MilkOnColour).padding(4.dp)) {
        if (target != null) Box(Modifier.offset { IntOffset(x.roundToInt(), 0) }.width(with(density) { w.toDp() }).fillMaxHeight().clip(CircleShape).background(Color.White))
        Row(Modifier.fillMaxSize()) {
            Shelf.entries.forEach { s ->
                val on = s == shelf
                Row(Modifier.weight(if (s == Shelf.SOON) 1.35f else 1f).fillMaxHeight().clip(CircleShape).quietClick { onShelf(s) }
                    .onGloballyPositioned { spots[s] = it.parentLayoutCoordinates!!.let { _ -> it.boundsInParentX() } },
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Text(s.label, style = Rovian.label.copy(color = if (on) Rovian.Ink else Color.White, fontSize = 14.sp), maxLines = 1)
                    val n = if (s == Shelf.UPDATES) updates else 0
                    if (n > 0) Box(Modifier.padding(start = 6.dp).size(18.dp).clip(CircleShape).background(if (on) Rovian.Orange else Color.White), contentAlignment = Alignment.Center) {
                        Text("$n", style = Rovian.tiny.copy(color = if (on) Color.White else Rovian.OrangeDeep, fontSize = 10.sp))
                    }
                }
            }
        }
    }
}

private fun androidx.compose.ui.layout.LayoutCoordinates.boundsInParentX(): Pair<Float, Float> {
    val p = parentLayoutCoordinates
    val pos = p?.localPositionOf(this, androidx.compose.ui.geometry.Offset.Zero) ?: androidx.compose.ui.geometry.Offset.Zero
    return pos.x to size.width.toFloat()
}

@Composable
private fun AlertsCard(onAlerts: (Boolean) -> Unit) {
    Row(Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth().clip(Rovian.TileShape).background(Color.White).padding(start = 18.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Hear about updates", style = Rovian.label.copy(color = Rovian.Ink))
            Text("Soreno tells you when one is ready.", style = Rovian.small.copy(color = Rovian.Muted))
        }
        Text("Not now", style = Rovian.label.copy(color = Rovian.Muted, fontSize = 14.sp), modifier = Modifier.quietClick { onAlerts(false) }.padding(10.dp))
        BlackPill("Turn on") { onAlerts(true) }
    }
}

/** A shelf with nothing on it still says something useful; Updates shows what was updated lately. */
@Composable
private fun EmptyShelf(s: Shelf, history: List<Updated>) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 10.dp)) {
        Column(Modifier.fillMaxWidth().clip(Rovian.CardShape).background(Rovian.MilkOnColour).padding(24.dp)) {
            Text(when (s) {
                Shelf.UPDATES -> "You're on the latest of everything."
                Shelf.INSTALLED -> "No Rovian apps on this phone yet."
                Shelf.SOON -> "Nothing announced right now."
                Shelf.ALL -> "The catalogue is empty."
            }, style = Rovian.title.copy(color = Color.White, fontSize = 26.sp, lineHeight = 30.sp))
            Text(when (s) {
                Shelf.UPDATES -> "Soreno checks every few hours, and shows an update here the moment it's ready."
                Shelf.INSTALLED -> "Pick one from All to get started."
                else -> ""
            }, style = Rovian.body.copy(color = Color.White.copy(alpha = 0.85f)), modifier = Modifier.padding(top = 8.dp))
        }
        if (s == Shelf.UPDATES && history.isNotEmpty()) {
            Text("Updated lately", style = Rovian.label.copy(color = Color.White), modifier = Modifier.padding(top = 22.dp, bottom = 10.dp, start = 4.dp))
            Column(Modifier.fillMaxWidth().clip(Rovian.TileShape).background(Color.White)) {
                history.take(8).forEachIndexed { i, u ->
                    if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(1.dp).background(Rovian.Line))
                    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(u.name, style = Rovian.label.copy(color = Rovian.Ink))
                            Text(if (u.from.isBlank()) "Now ${u.to}" else "${u.from} → ${u.to}", style = Rovian.small.copy(color = Rovian.Muted))
                        }
                        Text(whenText(u.at), style = Rovian.small.copy(color = Rovian.Muted))
                    }
                }
            }
        }
    }
}

private fun whenText(at: java.time.Instant): String {
    val d = at.atZone(ZoneId.systemDefault()).toLocalDate()
    val today = LocalDate.now()
    return when (d) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> "${d.dayOfMonth} ${d.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())}"
    }
}

@Composable
private fun AppCard(
    app: RovianApp, state: State, pinned: Boolean, progress: Float?, installing: Boolean, have: Installed?,
    onPin: () -> Unit, onAction: () -> Unit, onNotes: () -> Unit, modifier: Modifier, onOpen: () -> Unit = {},
) {
    Box(modifier.fillMaxSize().padding(bottom = 16.dp)) {
        // The card behind it, as in the design: a lighter sheet peeking over the top.
        Box(Modifier.align(Alignment.TopCenter).fillMaxWidth(0.88f).height(60.dp).offset(y = (-14).dp).clip(Rovian.CardShape).background(Color(0x40FFFFFF)))
        Box(Modifier.fillMaxSize().clip(Rovian.CardShape)) {
            // Tapping the artwork opens the app's page.
            Artwork(app, Modifier.fillMaxSize().quietClick(onOpen), big = true)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color(0xB3000000))))
            if (app.building != null && (state == State.INSTALLED || state == State.UPDATE)) OnItsWay(Modifier.align(Alignment.TopStart).padding(16.dp))
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(app.name, style = Rovian.title.copy(color = Color.White, fontSize = 30.sp))
                Text(versionLine(app, state, have), style = Rovian.small.copy(color = Color.White.copy(alpha = 0.7f)))
                Text(app.info.tagline, style = Rovian.small.copy(color = Color.White.copy(alpha = 0.85f)), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
                if (state == State.UPDATE && app.notes != null) {
                    Text("What's new in ${app.android?.label ?: "this version"}  ›", style = Rovian.label.copy(color = Color.White, fontSize = 14.sp),
                        modifier = Modifier.padding(top = 6.dp).clip(CircleShape).quietClick(onNotes).padding(horizontal = 12.dp, vertical = 6.dp))
                } else Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val label = when {
                        progress != null -> "Downloading ${(progress * 100).toInt()}%"
                        installing -> "Installing…"
                        state == State.INSTALLED && app.building != null -> "Update on its way"
                        state == State.INSTALLED -> "Open"
                        state == State.UPDATE -> "Update"
                        state == State.AVAILABLE -> "Install"
                        state == State.PC_ONLY -> "On your PC"
                        state == State.WEB -> "Open on the web"
                        else -> "Coming soon"
                    }
                    ProgressPill(label, progress, onAction)
                    Grow()
                    Column(Modifier.size(54.dp).clip(CircleShape).background(Color.White), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        val size = app.android?.let { mb(it.size) }
                        Text(size?.substringBefore(" ") ?: if (state == State.PC_ONLY) "PC" else "—", style = Rovian.label.copy(color = Rovian.Ink, fontSize = 13.sp, lineHeight = 14.sp))
                        if (size != null) Text(size.substringAfter(" "), style = Rovian.tiny.copy(color = Rovian.Muted, fontSize = 9.sp, lineHeight = 10.sp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.size(54.dp).press(onPin).clip(CircleShape).background(Rovian.Ink), contentAlignment = Alignment.Center) {
                        Icon(if (pinned) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, if (pinned) "Unpin" else "Pin", tint = Color.White, modifier = Modifier.size(22.dp))
                    }
                }
            }
        }
    }
}

private fun versionLine(app: RovianApp, state: State, have: Installed?): String {
    val latest = app.android?.label
    return when (state) {
        State.UPDATE -> "${app.info.kind} · ${have?.label ?: "installed"} → $latest"
        State.INSTALLED -> "${app.info.kind} · ${have?.label?.let { "version $it" } ?: "installed"}"
        State.AVAILABLE -> "${app.info.kind}${latest?.let { " · version $it" } ?: ""}"
        else -> app.info.kind
    }
}

/** "On its way": the app's next version is being built right now. The dot breathes. */
@Composable
private fun OnItsWay(modifier: Modifier) {
    val t = rememberInfiniteTransition(label = "way")
    val a by t.animateFloat(0.35f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "dot")
    Row(modifier.clip(CircleShape).background(Color(0x66000000)).padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).graphicsLayer { alpha = a; scaleX = 0.8f + 0.4f * a; scaleY = 0.8f + 0.4f * a }.clip(CircleShape).background(Rovian.Badge))
        Text("Update on its way", style = Rovian.tiny.copy(color = Color.White, fontSize = 12.sp), modifier = Modifier.padding(start = 8.dp))
    }
}

/** The card's main button. While downloading, it fills from the left as the bytes arrive. */
@Composable
private fun ProgressPill(label: String, progress: Float?, onClick: () -> Unit) {
    val k by animateFloatAsState(progress ?: 0f, spring(dampingRatio = 1f, stiffness = Spring.StiffnessLow), label = "fill")
    Box(Modifier.height(54.dp).press(onClick).clip(CircleShape).background(Rovian.Ink), contentAlignment = Alignment.CenterStart) {
        if (progress != null) Box(Modifier.fillMaxHeight().fillMaxWidth(k.coerceIn(0.04f, 1f)).background(Rovian.Orange))
        Text(label, style = Rovian.label.copy(color = Color.White), maxLines = 1, overflow = TextOverflow.Clip,
            modifier = Modifier.padding(horizontal = 24.dp))
    }
}

/** What's new in an app's latest version: the release notes from GitHub, shown simply. */
@Composable
fun NotesSheet(app: RovianApp, state: State, onUpdate: () -> Unit, onClose: () -> Unit) {
    val rise = remember { Animatable(1f) }
    LaunchedEffect(app.id) { rise.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 320f)) }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f * (1f - rise.value))).quietClick(onClose)) {
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.78f)
            .graphicsLayer { translationY = rise.value * size.height }
            .clip(Rovian.SheetShape).background(Rovian.Canvas).quietClick {}.padding(horizontal = 24.dp, vertical = 22.dp)) {
            Box(Modifier.align(Alignment.CenterHorizontally).size(width = 40.dp, height = 5.dp).clip(CircleShape).background(Rovian.Faint))
            Spacer(Modifier.height(18.dp))
            TwoTone("What's new in", "${app.name} ${app.android?.label ?: ""}".trim(), style = Rovian.title.copy(fontSize = 28.sp, lineHeight = 32.sp))
            app.android?.published?.let { Text("Released ${whenText(it)}", style = Rovian.small.copy(color = Rovian.Muted), modifier = Modifier.padding(top = 6.dp)) }
            Column(Modifier.weight(1f).padding(top = 16.dp).verticalScroll(rememberScrollState())) {
                notesBlocks(app.notes.orEmpty()).forEach { (kind, text) ->
                    when (kind) {
                        'h' -> Text(text, style = Rovian.heading.copy(color = Rovian.Ink, fontSize = 18.sp), modifier = Modifier.padding(top = 14.dp, bottom = 4.dp))
                        'b' -> Row(Modifier.padding(vertical = 3.dp)) {
                            Box(Modifier.padding(top = 8.dp, end = 10.dp).size(5.dp).clip(CircleShape).background(Rovian.Orange))
                            Text(text, style = Rovian.body.copy(color = Rovian.Ink))
                        }
                        else -> Text(text, style = Rovian.body.copy(color = Rovian.Ink), modifier = Modifier.padding(vertical = 4.dp))
                    }
                }
            }
            if (state == State.UPDATE) BlackPill("Update now", Modifier.fillMaxWidth().padding(top = 12.dp), onClick = onUpdate)
        }
    }
}

/** Release notes in three kinds of line: headings, bullets and paragraphs. Markdown marks are dropped. */
internal fun notesBlocks(md: String): List<Pair<Char, String>> = md.lines().map { it.trim() }.filter { it.isNotEmpty() }
    // Lines meant for the build system or GitHub, not for people: commit hashes, CI markers, download steps.
    .filterNot { l ->
        Regex("(?i)^(built from|co-authored-by|claude-session|install on your phone|signed-off-by)").containsMatchIn(l.trimStart('-', '*', ' ')) ||
            Regex("^[0-9a-f]{12,}\\.?$").matches(l)
    }
    .map { l ->
    fun clean(s: String) = s.replace(Regex("\\[skip ci]|\\[ci skip]", RegexOption.IGNORE_CASE), "")
        .replace(Regex("\\*\\*|__|`"), "").replace(Regex("\\[([^]]+)]\\([^)]+\\)"), "$1").trim()
    when {
        l.startsWith("#") -> 'h' to clean(l.trimStart('#'))
        l.startsWith("- ") || l.startsWith("* ") || l.startsWith("• ") -> 'b' to clean(l.drop(2))
        else -> 'p' to clean(l)
    }
}.filter { it.second.isNotBlank() && !Regex("(?i)^what'?s new:?$").matches(it.second) }.take(80)
