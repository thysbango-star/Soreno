package com.rovian.soreno.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rovian.soreno.data.CalendarEvent
import com.rovian.soreno.data.Release
import com.rovian.soreno.data.ReleaseCalendar
import com.rovian.soreno.data.RovianApp
import com.rovian.soreno.design.BlackPill
import com.rovian.soreno.design.Chip
import com.rovian.soreno.design.CircleButton
import com.rovian.soreno.design.Grow
import com.rovian.soreno.design.Rovian
import com.rovian.soreno.design.quietClick
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

private fun kindColour(kind: String) = when (kind) {
    "release" -> Rovian.Ink
    "beta" -> Rovian.Blue
    "planned" -> Rovian.Orange
    else -> Rovian.Muted
}

private fun nameOf(id: String, apps: List<RovianApp>) = apps.firstOrNull { it.id == id }?.name ?: when (id) {
    "vale" -> "Vale"; "roundabout" -> "Roundabout"; "portal" -> "Rovian Portal"; else -> id.replaceFirstChar { it.uppercase() }
}

/**
 * "Booking Calendar", for Rovian: each app's real releases from GitHub, plus what Rovian's admin puts on the calendar
 * (betas, planned dates, events). Everyone sees the same calendar; only the admin sees the pen.
 */
@Composable
fun ReleasesScreen(
    apps: List<RovianApp>, releases: List<Release>, name: String, onOpen: (RovianApp) -> Unit,
    events: List<CalendarEvent> = emptyList(), admin: Boolean = false,
    onSave: suspend (CalendarEvent) -> String? = { null }, onDelete: suspend (CalendarEvent) -> String? = { null },
    startMonth: YearMonth? = null, startDay: LocalDate? = null,
) {
    val zone = ZoneId.systemDefault()
    var appId by remember { mutableStateOf<String?>(null) }   // null: every app
    val shownReleases = releases.filter { appId == null || it.app == appId }
    val shownEvents = events.filter { appId == null || it.appId == appId }
    val releasesByDay = shownReleases.groupBy { it.published.atZone(zone).toLocalDate() }
    val eventsByDay = shownEvents.groupBy { it.date }
    var month by remember { mutableStateOf(startMonth ?: YearMonth.now()) }
    var day by remember { mutableStateOf(startDay ?: LocalDate.now()) }
    var editing by remember { mutableStateOf<CalendarEvent?>(null) }
    var forward by remember { mutableStateOf(true) }
    fun go(m: YearMonth) { forward = m > month; month = m; if (YearMonth.from(day) != m) day = m.atDay(1) }
    val withSomething = apps.filter { a -> releases.any { it.app == a.id } || events.any { it.appId == a.id } }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFFFFCFA), Color(0xFFF6E9E4)))).statusBarsPadding()) {
            Column(Modifier.weight(1f).padding(horizontal = 20.dp).verticalScroll(rememberScrollState())) {
                Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(52.dp).clip(CircleShape).background(Rovian.Blush), contentAlignment = Alignment.Center) {
                        Text(name.take(1).uppercase().ifBlank { "R" }, style = Rovian.heading.copy(color = Rovian.OrangeDeep))
                    }
                    Grow()
                    if (admin) CircleButton(Icons.Rounded.Add, "Add to the calendar", dark = true) {
                        editing = CalendarEvent(null, appId ?: "nebula", "", null, day, "planned", null)
                    }
                }
                Spacer(Modifier.height(18.dp))
                Row {
                    Text(appId?.let { nameOf(it, apps) } ?: "Every app", style = Rovian.label.copy(color = Rovian.Ink, fontSize = 20.sp))
                    Text(if (admin) "  ·  you can edit" else "  ·  ${shownReleases.size} releases", style = Rovian.label.copy(color = Rovian.Muted, fontSize = 20.sp))
                }
                Text("Release Calendar", style = Rovian.hero.copy(color = Rovian.Ink, fontSize = 40.sp), modifier = Modifier.padding(top = 4.dp))
                Spacer(Modifier.height(16.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { Chip("All apps", selected = appId == null) { appId = null } }
                    items(withSomething) { a -> Chip(a.name, selected = a.id == appId) { appId = if (appId == a.id) null else a.id } }
                }
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AnimatedContent(month, transitionSpec = {
                        val d = if (forward) 1 else -1
                        (slideInHorizontally(spring(dampingRatio = 0.85f, stiffness = 420f)) { it / 3 * d } + fadeIn(tween(180))) togetherWith
                            (slideOutHorizontally(tween(160)) { -it / 3 * d } + fadeOut(tween(120)))
                    }, label = "monthName") { m ->
                        Text("${m.month.getDisplayName(TextStyle.FULL, Locale.getDefault())} ${m.year}", style = Rovian.heading.copy(color = Rovian.Ink))
                    }
                    Grow()
                    CircleButton(Icons.AutoMirrored.Rounded.ArrowBack, "Previous month", size = 42.dp) { go(month.minusMonths(1)) }
                    Spacer(Modifier.width(8.dp))
                    CircleButton(Icons.AutoMirrored.Rounded.ArrowForward, "Next month", size = 42.dp) { go(month.plusMonths(1)) }
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth()) {
                    listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").forEach { Text(it, style = Rovian.small.copy(color = Rovian.Muted), textAlign = TextAlign.Center, modifier = Modifier.weight(1f)) }
                }
                // The month slides in the way you're going; swipe sideways to change it.
                AnimatedContent(month, transitionSpec = {
                    val d = if (forward) 1 else -1
                    (slideInHorizontally(spring(dampingRatio = 0.86f, stiffness = 380f)) { it * d } + fadeIn(tween(200))) togetherWith
                        (slideOutHorizontally(spring(dampingRatio = 1f, stiffness = 500f)) { -it * d } + fadeOut(tween(150)))
                }, label = "month", modifier = Modifier.pointerInput(month) {
                    var total = 0f
                    detectHorizontalDragGestures(onDragStart = { total = 0f }, onDragEnd = {
                        if (total < -80f) go(month.plusMonths(1)) else if (total > 80f) go(month.minusMonths(1))
                    }) { _, dx -> total += dx }
                }) { m ->
                    Column {
                        val lead = m.atDay(1).dayOfWeek.value - 1
                        val cells = lead + m.lengthOfMonth()
                        for (w in 0 until (cells + 6) / 7) {
                            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                                for (d in 0..6) {
                                    val n = w * 7 + d - lead + 1
                                    Box(Modifier.weight(1f).height(54.dp), contentAlignment = Alignment.Center) {
                                        if (n in 1..m.lengthOfMonth()) {
                                            val date = m.atDay(n)
                                            val released = releasesByDay.containsKey(date)
                                            val evs = eventsByDay[date].orEmpty()
                                            val on = date == day
                                            val today = date == LocalDate.now()
                                            Box(Modifier.size(46.dp).clip(CircleShape)
                                                .background(if (on) Rovian.Ink else if (released) Color.White else Color.Transparent)
                                                .quietClick { day = date }, contentAlignment = Alignment.Center) {
                                                Text("$n", style = Rovian.label.copy(fontSize = 17.sp,
                                                    color = when { on -> Color.White; released || evs.isNotEmpty() -> Rovian.Ink; today -> Rovian.OrangeDeep; else -> Rovian.Faint }))
                                                if (evs.isNotEmpty()) Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                                    evs.take(3).forEach { e -> Box(Modifier.size(5.dp).clip(CircleShape).background(if (on) Color.White else kindColour(e.kind))) }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                val dayReleases = releasesByDay[day].orEmpty()
                val dayEvents = eventsByDay[day].orEmpty()
                Text("${day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())}, ${day.dayOfMonth} ${day.month.getDisplayName(TextStyle.FULL, Locale.getDefault())}",
                    style = Rovian.label.copy(color = Rovian.Ink, fontSize = 18.sp))
                Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (dayReleases.isEmpty() && dayEvents.isEmpty()) Text(if (admin) "Nothing on this day. Tap + to add something." else "Nothing on this day.",
                        style = Rovian.body.copy(color = Rovian.Muted))
                    dayEvents.forEach { e ->
                        Row(Modifier.fillMaxWidth().clip(Rovian.TileShape).background(Color.White).then(if (admin) Modifier.quietClick { editing = e } else Modifier)
                            .padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(kindColour(e.kind)))
                            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                Text(e.title, style = Rovian.label.copy(color = Rovian.Ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(listOfNotNull(e.kindLabel, nameOf(e.appId, apps), e.version).joinToString(" · "), style = Rovian.small.copy(color = Rovian.Muted))
                                e.notes?.let { Text(it, style = Rovian.small.copy(color = Rovian.Ink), maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp)) }
                            }
                            if (admin) Text("Edit", style = Rovian.label.copy(color = Rovian.OrangeDeep, fontSize = 14.sp))
                        }
                    }
                    dayReleases.forEach { r ->
                        Row(Modifier.fillMaxWidth().clip(Rovian.TileShape).background(Color.White).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(Rovian.Ink))
                            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                Text("${nameOf(r.app, apps)} ${r.tag}", style = Rovian.label.copy(color = Rovian.Ink))
                                Text("Released · ${r.name}", style = Rovian.small.copy(color = Rovian.Muted), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
            // The black sheet: what's next on the calendar.
            val next = shownEvents.filter { !it.date.isBefore(LocalDate.now()) }.minByOrNull { it.date }
            val nextApp = next?.let { n -> apps.firstOrNull { it.id == n.appId } } ?: appId?.let { id -> apps.firstOrNull { it.id == id } }
            Row(Modifier.fillMaxWidth().clip(Rovian.SheetShape).background(Rovian.Ink).navigationBarsPadding().padding(horizontal = 22.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(next?.let { "${it.date.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())} ${it.date.dayOfMonth}" } ?: "Nothing planned yet",
                        style = Rovian.heading.copy(color = Color.White))
                    Text(next?.let { "Next: ${nameOf(it.appId, apps)} ${it.version ?: ""} · ${it.kindLabel}".trim() } ?: "Releases appear here as they're planned.",
                        style = Rovian.small.copy(color = Color.White.copy(alpha = 0.7f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (nextApp != null) BlackPill("Get ${nextApp.name}", white = true) { onOpen(nextApp) }
            }
        }
        editing?.let { e -> EventEditor(e, apps, onSave = onSave, onDelete = onDelete, onClose = { editing = null }) }
    }
}

/** The admin's editor for one calendar entry. Meditate checks the admin role again on every save. */
@Composable
private fun EventEditor(start: CalendarEvent, apps: List<RovianApp>, onSave: suspend (CalendarEvent) -> String?, onDelete: suspend (CalendarEvent) -> String?, onClose: () -> Unit) {
    var e by remember { mutableStateOf(start) }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val rise = remember { Animatable(1f) }
    LaunchedEffect(Unit) { rise.animateTo(0f, spring(dampingRatio = 0.84f, stiffness = 340f)) }
    BackHandler { onClose() }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f * (1f - rise.value))).quietClick(onClose)) {
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().heightIn(max = 760.dp).graphicsLayer { translationY = rise.value * size.height }
            .clip(Rovian.SheetShape).background(Rovian.Canvas).quietClick {}.imePadding().navigationBarsPadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 20.dp)) {
            Box(Modifier.align(Alignment.CenterHorizontally).size(width = 40.dp, height = 5.dp).clip(CircleShape).background(Rovian.Faint))
            Text(if (start.id == null) "Add to the calendar" else "Change this entry", style = Rovian.title.copy(color = Rovian.Ink, fontSize = 26.sp), modifier = Modifier.padding(top = 16.dp))
            Label("App")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ReleaseCalendar.APPS) { id -> Chip(nameOf(id, apps), selected = e.appId == id) { e = e.copy(appId = id) } }
            }
            Label("What's happening")
            Field(e.title, "e.g. Nebula 3.6 arrives", 120) { e = e.copy(title = it) }
            Label("Version (optional)")
            Field(e.version.orEmpty(), "3.6", 40) { e = e.copy(version = it) }
            Label("Kind")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReleaseCalendar.KINDS.forEach { k -> Chip(CalendarEvent(null, "", "", null, e.date, k, null).kindLabel, selected = e.kind == k) { e = e.copy(kind = k) } }
            }
            Label("Day")
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircleButton(Icons.AutoMirrored.Rounded.ArrowBack, "Day before", size = 42.dp) { e = e.copy(date = e.date.minusDays(1)) }
                Text("${e.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())}, ${e.date.dayOfMonth} ${e.date.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())} ${e.date.year}",
                    style = Rovian.label.copy(color = Rovian.Ink), textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                CircleButton(Icons.AutoMirrored.Rounded.ArrowForward, "Day after", size = 42.dp) { e = e.copy(date = e.date.plusDays(1)) }
            }
            Label("Notes (optional)")
            Field(e.notes.orEmpty(), "What people should know", 2000, single = false) { e = e.copy(notes = it) }
            problem?.let { Text(it, style = Rovian.small.copy(color = Rovian.OrangeDeep), modifier = Modifier.padding(top = 12.dp)) }
            Spacer(Modifier.height(18.dp))
            BlackPill(if (busy) "Saving…" else "Save", Modifier.fillMaxWidth()) {
                if (busy) return@BlackPill
                if (e.title.isBlank()) { problem = "Give it a short title first."; return@BlackPill }
                busy = true
                scope.launch { problem = onSave(e); busy = false; if (problem == null) onClose() }
            }
            if (start.id != null) {
                Text(if (confirmDelete) "Tap again to delete “${start.title}”" else "Delete this entry",
                    style = Rovian.label.copy(color = Rovian.OrangeDeep), textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 14.dp).clip(CircleShape).quietClick {
                        if (!confirmDelete) { confirmDelete = true; return@quietClick }
                        busy = true
                        scope.launch { problem = onDelete(start); busy = false; if (problem == null) onClose() }
                    }.padding(10.dp))
            }
        }
    }
}

@Composable
private fun Label(text: String) = Text(text, style = Rovian.small.copy(color = Rovian.Muted), modifier = Modifier.padding(top = 16.dp, bottom = 8.dp, start = 4.dp))

@Composable
private fun Field(value: String, hint: String, max: Int, single: Boolean = true, onChange: (String) -> Unit) {
    Box(Modifier.fillMaxWidth().heightIn(min = 54.dp).clip(if (single) CircleShape else RoundedCornerShape(22.dp)).background(Color.White)
        .padding(horizontal = 20.dp, vertical = 16.dp), contentAlignment = Alignment.CenterStart) {
        if (value.isEmpty()) Text(hint, style = Rovian.label.copy(color = Rovian.Faint))
        BasicTextField(value, { onChange(it.take(max)) }, singleLine = single, minLines = if (single) 1 else 3,
            textStyle = Rovian.label.copy(color = Rovian.Ink), cursorBrush = SolidColor(Rovian.Orange), modifier = Modifier.fillMaxWidth())
    }
}

