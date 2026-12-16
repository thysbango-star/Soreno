package com.rovian.soreno.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rovian.soreno.R
import com.rovian.soreno.data.Release
import com.rovian.soreno.data.Catalog
import com.rovian.soreno.data.Installed
import com.rovian.soreno.data.RovianApp
import com.rovian.soreno.design.BlackPill
import com.rovian.soreno.design.Chip
import com.rovian.soreno.design.CircleButton
import com.rovian.soreno.design.FlowerShape
import com.rovian.soreno.design.Grow
import com.rovian.soreno.design.Rovian
import com.rovian.soreno.design.Tag
import com.rovian.soreno.design.TwoTone
import com.rovian.soreno.design.press
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.absoluteValue

/** Where an app stands on this phone. */
enum class State { INSTALLED, UPDATE, AVAILABLE, PC_ONLY, SOON, WEB }

fun stateOf(app: RovianApp, installed: Installed?): State = when {
    app.status["all"] == "web" -> State.WEB
    installed != null && app.android != null && Catalog.newer(app.android, installed) -> State.UPDATE
    installed != null -> State.INSTALLED
    app.android != null -> State.AVAILABLE
    app.windows != null || app.status.containsKey("windows") -> State.PC_ONLY
    else -> State.SOON
}

fun mb(bytes: Long) = if (bytes >= 1_000_000) "%.1f MB".format(bytes / 1_000_000f) else "${bytes / 1000} KB"

/** How an app's logo sits on its artwork: the logo, the ground it sits on, and how much of the width it takes. */
internal data class Brand(val logo: Int?, val ground: Brush, val scale: Float, val fill: Boolean = false)

internal fun brandOf(id: String, from: Color, to: Color): Brand = when (id) {
    "nebula" -> Brand(R.drawable.logo_nebula, Brush.linearGradient(listOf(Color(0xFF6200FE), Color(0xFF6200FE))), 1f, fill = true)
    "rovianapp" -> Brand(R.drawable.logo_rovian, Brush.verticalGradient(listOf(Color(0xFFFFFCFA), Color(0xFFF0DCCF))), 0.58f)
    "defender" -> Brand(R.drawable.logo_defender, Brush.verticalGradient(listOf(Color(0xFF0E2340), Color(0xFF0B3A57))), 0.5f)
    "mood" -> Brand(R.drawable.logo_mood, Brush.verticalGradient(listOf(Color(0xFFEEEDE9), Color(0xFFE4E1DA))), 0.72f)
    "wave" -> Brand(R.drawable.logo_wave, Brush.verticalGradient(listOf(Color.White, Color(0xFFEDEDED))), 0.62f)
    "nude" -> Brand(R.drawable.logo_nude, Brush.verticalGradient(listOf(Color(0xFFF6F4F1), Color(0xFFEDE7DF))), 0.36f)
    "capture" -> Brand(R.drawable.capture_wordmark, Brush.verticalGradient(listOf(Color(0xFFFFFCFA), Color(0xFFF3C9B1))), 0.7f)
    "r3cket" -> Brand(R.drawable.logo_r3cket, Brush.verticalGradient(listOf(Color.White, Color(0xFFF4ECEA))), 0.6f)
    // PassGate is being reworked (no logo yet); Forma and the portal have none yet: their colours and initial.
    else -> Brand(null, Brush.linearGradient(listOf(from, to)), 1f)
}

/** The app's own artwork: its logo on its own colours (or its initial, for the apps whose logos haven't arrived). */
@Composable
fun Artwork(app: RovianApp, modifier: Modifier, big: Boolean = false) {
    val i = app.info
    val b = brandOf(app.id, i.from, i.to)
    Box(modifier.background(b.ground), contentAlignment = if (big && !b.fill) Alignment.TopCenter else Alignment.Center) {
        when {
            b.logo != null && b.fill -> Image(painterResource(b.logo), app.name, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize())
            b.logo != null -> Image(painterResource(b.logo), app.name, contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                modifier = Modifier.fillMaxWidth(if (big) b.scale * 0.85f else b.scale).then(if (big) Modifier.padding(top = 90.dp) else Modifier))
            // No brand logo on file: the app's Liquid Glass icon, never a bare letter.
            glassIcon(app.id) != null -> GlassIcon(app, if (big) 150.dp else 64.dp, if (big) Modifier.padding(top = 110.dp) else Modifier)
            else -> Text(app.name.take(1), style = Rovian.hero.copy(color = Color.White.copy(alpha = 0.92f), fontSize = if (big) 120.sp else 40.sp, lineHeight = if (big) 120.sp else 40.sp, fontWeight = FontWeight.Light))
        }
    }
}

// ------------------------------------------------------------------------------------------------ Apps

/** Every app in a flower frame (the design's people), with its size on top and where it stands underneath. Pick several to install. */
@Composable
fun AppsScreen(
    apps: List<RovianApp>, states: Map<String, State>, selected: Set<String>,
    onToggle: (RovianApp) -> Unit, onSelectAll: () -> Unit, onClear: () -> Unit, onInstall: () -> Unit, onBack: () -> Unit,
) {
    val list = apps.filter { states[it.id] != State.WEB && it.id != "rovianapp" }
    val total = list.filter { it.id in selected }.sumOf { it.android?.size ?: 0L }
    Column(Modifier.fillMaxSize().background(Rovian.canvasBrush).statusBarsPadding()) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            CircleButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onClick = onBack)
            Grow()
            CircleButton(Icons.Rounded.Tune, "Filters", badge = selected.size.takeIf { it > 0 }) {}
        }
        Box(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp)) {
                for (col in 0..2) {
                    Column(Modifier.weight(1f).padding(top = if (col == 1) 0.dp else 90.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(26.dp)) {
                        list.filterIndexed { i, _ -> i % 3 == col }.forEach { a -> FlowerApp(a, states[a.id] ?: State.SOON, a.id in selected) { onToggle(a) } }
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("To download", style = Rovian.small.copy(color = Rovian.Ink))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 20.dp)) {
                CircleButton(Icons.Rounded.Remove, "Clear", dark = true, size = 54.dp, onClick = onClear)
                Grow()
                Text(if (total == 0L) "0" else mb(total).substringBefore(" "), style = Rovian.number.copy(color = Rovian.Ink))
                Text(if (total >= 1_000_000 || total == 0L) "MB" else "KB", style = Rovian.label.copy(color = Rovian.Ink), modifier = Modifier.padding(start = 4.dp, top = 14.dp))
                Grow()
                CircleButton(Icons.Rounded.Add, "Select everything available", dark = true, size = 54.dp, onClick = onSelectAll)
            }
        }
        Row(Modifier.fillMaxWidth().clip(Rovian.SheetShape).background(Rovian.Ink).navigationBarsPadding().padding(horizontal = 22.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("Apps", style = Rovian.small.copy(color = Color.White.copy(alpha = 0.7f)))
                Text("${list.count { (states[it.id] ?: State.SOON) in setOf(State.INSTALLED, State.UPDATE) }} on this phone", style = Rovian.label.copy(color = Rovian.Badge))
            }
            Spacer(Modifier.width(22.dp))
            Column {
                Text("Selected", style = Rovian.small.copy(color = Color.White.copy(alpha = 0.7f)))
                Text("${selected.size}", style = Rovian.label.copy(color = Color.White))
            }
            Grow()
            BlackPill("Install", white = true, onClick = onInstall)
        }
    }
}

@Composable
private fun FlowerApp(a: RovianApp, state: State, selected: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.press(onClick)) {
        Tag(a.android?.let { mb(it.size) } ?: if (state == State.PC_ONLY) "PC" else "Soon")
        Spacer(Modifier.height(6.dp))
        Box(contentAlignment = Alignment.Center) {
            Box(Modifier.size(108.dp).offset(x = 6.dp, y = 6.dp).clip(FlowerShape(6, 0.12f)).background(Color(0xFF2A2523)))
            Artwork(a, Modifier.size(104.dp).clip(FlowerShape(6, 0.12f)).border(if (selected) 3.dp else 0.dp, Rovian.Ink, FlowerShape(6, 0.12f)))
            if (selected) Box(Modifier.align(Alignment.TopEnd).size(26.dp).clip(CircleShape).background(Rovian.Ink), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
            }
        }
        Text(when (state) { State.INSTALLED -> "Installed"; State.UPDATE -> "Update ready"; State.AVAILABLE -> "Available"; State.PC_ONLY -> "For PC"; State.SOON -> "Coming soon"; State.WEB -> "Web" },
            style = Rovian.tiny.copy(color = Rovian.Ink), modifier = Modifier.offset(y = (-10).dp).clip(CircleShape).background(Color.White).padding(horizontal = 9.dp, vertical = 3.dp))
        Text(a.name, style = Rovian.label.copy(color = Rovian.Ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(a.info.kind, style = Rovian.small.copy(color = Rovian.Muted))
    }
}
