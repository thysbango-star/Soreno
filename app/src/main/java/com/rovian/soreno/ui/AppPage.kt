package com.rovian.soreno.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rovian.soreno.data.Defender
import com.rovian.soreno.data.Installed
import com.rovian.soreno.data.RovianApp
import com.rovian.soreno.data.Verdict
import com.rovian.soreno.design.CircleButton
import com.rovian.soreno.design.Grow
import com.rovian.soreno.design.Rovian
import com.rovian.soreno.design.quietClick
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/** Where an install is: downloading (with progress), being checked by Defender, or with Android. */
data class Working(val progress: Float? = null, val checking: Boolean = false, val installing: Boolean = false)

/** One app's page: its glass icon, the Get button, the facts, what's new, and what it can access. */
@Composable
fun AppPage(
    app: RovianApp, state: State, have: Installed?, working: Working?, verdict: Verdict?,
    onGet: () -> Unit, onBack: () -> Unit, onNotes: () -> Unit,
) {
    val p = app.android
    Column(Modifier.fillMaxSize().background(Rovian.canvasBrush).verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 20.dp)) {
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            CircleButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", size = 48.dp, onClick = onBack)
        }
        Row(Modifier.padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassIcon(app, 112.dp)
            Column(Modifier.weight(1f).padding(start = 18.dp)) {
                Text(app.name, style = Rovian.title.copy(color = Rovian.Ink, fontSize = 28.sp, lineHeight = 30.sp))
                Text(app.info.tagline, style = Rovian.small.copy(color = Rovian.Muted), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GetButton(when {
                        working?.installing == true -> "Installing"
                        state == State.UPDATE -> "Update"
                        state == State.INSTALLED -> "Open"
                        state == State.AVAILABLE -> "Get"
                        state == State.PC_ONLY -> "On PC"
                        state == State.WEB -> "Open"
                        else -> "Soon"
                    }, working?.progress, working?.checking == true || working?.installing == true, onGet)
                    Spacer(Modifier.width(12.dp))
                    Text(when {
                        working?.progress != null -> "Downloading ${(working.progress * 100).toInt()}%"
                        working?.checking == true -> "Rovian Defender is checking it"
                        working?.installing == true -> "With Android"
                        else -> "Free"
                    }, style = Rovian.small.copy(color = Rovian.Muted))
                }
            }
        }
        // The facts in a row, as on the App Store, only the ones we really know.
        Row(Modifier.padding(top = 22.dp).fillMaxWidth().horizontalScroll(rememberScrollState()).clip(Rovian.TileShape).background(Color.White).padding(vertical = 14.dp)) {
            Fact("Version", p?.label ?: "—", have?.let { "You have ${it.label}" })
            Divider()
            Fact("Size", p?.let { mb(it.size) } ?: "—", null)
            Divider()
            Fact("Type", app.info.kind, null)
            Divider()
            Fact("Released", p?.published?.atZone(ZoneId.systemDefault())?.toLocalDate()?.let { "${it.dayOfMonth} ${it.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())}" } ?: "—", null)
            Divider()
            Fact("Checked", "Defender", "before install")
        }
        AnimatedVisibility(verdict != null || working?.checking == true, enter = fadeIn() + expandVertically()) {
            DefenderCard(verdict, Modifier.padding(top = 16.dp))
        }
        if (app.notes != null) {
            Section("What's new", if (state == State.UPDATE || state == State.AVAILABLE) "More" else null, onNotes)
            Text(notesBlocks(app.notes).filter { it.first != 'h' }.take(4).joinToString("\n") { "• ${it.second}" },
                style = Rovian.body.copy(color = Rovian.Ink), modifier = Modifier.padding(horizontal = 4.dp))
        }
        val access = Defender.access(p?.permissions.orEmpty())
        Section("What it can access", null) {}
        Column(Modifier.fillMaxWidth().clip(Rovian.TileShape).background(Color.White)) {
            if (access.isEmpty()) Text(if (p?.permissions.isNullOrEmpty()) "Shown once the catalogue has read this app's file." else "Nothing that needs your permission.",
                style = Rovian.body.copy(color = Rovian.Muted), modifier = Modifier.padding(18.dp))
            access.forEachIndexed { i, a ->
                if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(1.dp).background(Rovian.Line))
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(if (a.sensitive) Rovian.Orange else Rovian.Faint))
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(a.label, style = Rovian.label.copy(color = Rovian.Ink))
                        Text(a.detail, style = Rovian.small.copy(color = Rovian.Muted))
                    }
                    if (a.sensitive) Text("Asks you", style = Rovian.small.copy(color = Rovian.OrangeDeep))
                }
            }
        }
        Text("Read from the app's own file before you download. Android asks before an app gets anything sensitive.",
            style = Rovian.small.copy(color = Rovian.Muted), modifier = Modifier.padding(top = 8.dp, start = 4.dp))
        Section("Information", null) {}
        Column(Modifier.fillMaxWidth().clip(Rovian.TileShape).background(Color.White).padding(horizontal = 18.dp, vertical = 6.dp)) {
            Info("Developer", "Rovian")
            Info("Built by", app.info.repo?.let { "GitHub · $it" } ?: "—")
            Info("Package", p?.packageName ?: app.info.pkg ?: "—")
            Info("Fingerprint", p?.sha256?.take(16)?.let { "SHA-256 $it…" } ?: "—")
        }
        Spacer(Modifier.height(110.dp))
    }
}

@Composable
private fun Fact(title: String, value: String, under: String?) {
    Column(Modifier.width(118.dp).padding(horizontal = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = Rovian.small.copy(color = Rovian.Muted, fontSize = 12.sp))
        Text(value, style = Rovian.label.copy(color = Rovian.Ink, fontSize = 17.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(under ?: " ", style = Rovian.small.copy(color = Rovian.Muted, fontSize = 11.sp), maxLines = 1)
    }
}

@Composable
private fun Divider() = Box(Modifier.width(1.dp).height(46.dp).background(Rovian.Line))

@Composable
private fun Section(title: String, action: String?, onAction: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 10.dp, start = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = Rovian.heading.copy(color = Rovian.Ink))
        Grow()
        if (action != null) Text(action, style = Rovian.label.copy(color = Rovian.OrangeDeep), modifier = Modifier.clip(CircleShape).quietClick(onAction).padding(8.dp))
    }
}

@Composable
private fun Info(k: String, v: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Text(k, style = Rovian.label.copy(color = Rovian.Muted)); Grow()
        Text(v, style = Rovian.label.copy(color = Rovian.Ink), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 16.dp))
    }
}

/** Rovian Defender's checks, each ticking off as it's done. */
@Composable
fun DefenderCard(v: Verdict?, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().clip(Rovian.TileShape).background(Color.White).padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Shield, null, tint = if (v?.blocked == true) Rovian.OrangeDeep else Color(0xFF2EA36B), modifier = Modifier.size(22.dp))
            Text(when {
                v == null -> "Rovian Defender is checking"
                v.blocked -> "Rovian Defender stopped this install"
                v.attention -> v.checks.count { !it.ok }.let { n -> if (n == 0) "Checked by Rovian Defender: passed" else "Checked by Rovian Defender: passed, $n ${if (n == 1) "thing" else "things"} to know" }
                else -> "Checked by Rovian Defender: all clear"
            }, style = Rovian.label.copy(color = Rovian.Ink), modifier = Modifier.padding(start = 10.dp))
        }
        v?.checks?.forEach { c ->
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.Top) {
                Icon(if (c.ok) Icons.Rounded.CheckCircle else Icons.Rounded.Error, null,
                    tint = if (c.ok) Color(0xFF2EA36B) else if (c.blocks) Rovian.OrangeDeep else Color(0xFFE0A030), modifier = Modifier.size(18.dp).padding(top = 2.dp))
                Column(Modifier.padding(start = 10.dp)) {
                    Text(c.title, style = Rovian.label.copy(color = Rovian.Ink, fontSize = 15.sp))
                    Text(c.detail, style = Rovian.small.copy(color = Rovian.Muted))
                }
            }
        }
    }
}
