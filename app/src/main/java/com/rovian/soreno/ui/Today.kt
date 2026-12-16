package com.rovian.soreno.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rovian.soreno.data.CalendarEvent
import com.rovian.soreno.data.RovianApp
import com.rovian.soreno.design.Grow
import com.rovian.soreno.design.Rovian
import com.rovian.soreno.design.press
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** One story on Today. Every one comes from something real: a build, a release, an update, the calendar. */
data class Story(val app: RovianApp, val label: String, val title: String, val line: String)

/** Today's stories, most pressing first, one per app. No made-up editorial: nothing here is invented. */
fun stories(apps: List<RovianApp>, states: Map<String, State>, events: List<CalendarEvent>, now: Instant = Instant.now()): List<Story> {
    val out = LinkedHashMap<String, Story>()
    fun put(s: Story) { out.putIfAbsent(s.app.id, s) }
    fun firstNote(a: RovianApp) = a.notes?.let { notesBlocks(it) }?.firstOrNull { it.first != 'h' && it.second.length > 12 }?.second
    apps.filter { states[it.id] == State.UPDATE }.forEach { put(Story(it, "Update ready", "${it.name} ${it.android?.label ?: ""}".trim(), firstNote(it) ?: it.info.tagline)) }
    apps.filter { it.building != null }.forEach { put(Story(it, "On its way", "${it.name}'s next version is being built", "Soreno tells you the moment it's ready.")) }
    events.filter { !it.date.isBefore(LocalDate.now()) }.sortedBy { it.date }.forEach { e ->
        apps.firstOrNull { it.id == e.appId }?.let { put(Story(it, "${e.kindLabel} · ${e.date.dayOfMonth} ${e.date.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())}", e.title, e.notes ?: it.info.tagline)) }
    }
    apps.filter { a -> a.android?.published?.let { ChronoUnit.DAYS.between(it, now) <= 21 } == true }.sortedByDescending { it.android?.published }
        .forEach { put(Story(it, "New", "${it.name} ${it.android?.label ?: ""} is out".trim(), firstNote(it) ?: it.info.tagline)) }
    apps.filter { states[it.id] == State.AVAILABLE }.forEach { put(Story(it, "Meet", it.name, it.info.tagline)) }
    return out.values.take(8)
}

/** Today: the store's front page, after the App Store's, in the Rovian design. */
@Composable
fun TodayScreen(name: String, stories: List<Story>, list: LazyListState = rememberLazyListState(), onOpen: (RovianApp) -> Unit) {
    val today = LocalDate.now(ZoneId.systemDefault())
    LazyColumn(Modifier.fillMaxSize().background(Rovian.canvasBrush), state = list, verticalArrangement = Arrangement.spacedBy(18.dp)) {
        item {
            Column(Modifier.statusBarsPadding().padding(start = 22.dp, end = 22.dp, top = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("${today.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())}, ${today.dayOfMonth} ${today.month.getDisplayName(TextStyle.FULL, Locale.getDefault())}",
                            style = Rovian.small.copy(color = Rovian.Muted))
                        Text("Today", style = Rovian.hero.copy(color = Rovian.Ink, fontSize = 40.sp))
                    }
                    Grow()
                    Box(Modifier.size(48.dp).clip(CircleShape).background(Rovian.Blush), contentAlignment = Alignment.Center) {
                        Text(name.take(1).uppercase().ifBlank { "S" }, style = Rovian.heading.copy(color = Rovian.OrangeDeep))
                    }
                }
            }
        }
        if (stories.isEmpty()) item {
            Text("Nothing new today. New releases, updates and what's on its way show up here.", style = Rovian.body.copy(color = Rovian.Muted),
                modifier = Modifier.padding(horizontal = 22.dp))
        }
        itemsIndexed(stories, key = { _, s -> s.app.id }) { i, s ->
            val deal = remember { Animatable(if (i < 3) 0f else 1f) }
            LaunchedEffect(Unit) { delay(i * 80L); deal.animateTo(1f, spring(dampingRatio = 0.74f, stiffness = 260f)) }
            StoryCard(s, Modifier.padding(horizontal = 20.dp).graphicsLayer {
                translationY = (1f - deal.value) * 80.dp.toPx(); alpha = deal.value.coerceIn(0f, 1f)
                val k = 0.94f + 0.06f * deal.value; scaleX = k; scaleY = k
            }) { onOpen(s.app) }
        }
        item { Spacer(Modifier.height(110.dp)) }
    }
}

@Composable
private fun StoryCard(s: Story, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.fillMaxWidth().height(420.dp).press(onClick).clip(Rovian.CardShape)
        .background(Brush.linearGradient(listOf(s.app.info.from, s.app.info.to)))) {
        // The app's glass icon floats in its own light, the way the App Store's cards lead with artwork.
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0x55FFFFFF), Color.Transparent), radius = 700f)))
        GlassIcon(s.app, 150.dp, Modifier.align(Alignment.Center).padding(bottom = 90.dp))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color(0x99000000))))
        Column(Modifier.align(Alignment.BottomStart).padding(22.dp)) {
            Text(s.label, style = Rovian.small.copy(color = Color.White.copy(alpha = 0.8f)))
            Text(s.title, style = Rovian.title.copy(color = Color.White, fontSize = 28.sp, lineHeight = 32.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(s.line, style = Rovian.body.copy(color = Color.White.copy(alpha = 0.85f)), maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp))
        }
    }
}
