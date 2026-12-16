package com.rovian.soreno.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.rovian.soreno.account.RovianUser
import com.rovian.soreno.account.Vale
import com.rovian.soreno.account.ValeMe
import com.rovian.soreno.design.BlackPill
import com.rovian.soreno.design.Rovian
import com.rovian.soreno.design.TwoTone
import com.rovian.soreno.design.press
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.width

/**
 * You: your Rovian ID (Meditate) and your Vale storage. Signed in, the same account and the same files follow you to
 * any device; signed out, Rovian still works and your name stays on this phone.
 */
@Composable
fun YouScreen(
    name: String, onName: () -> Unit, apps: Int, checkedAt: String?,
    user: RovianUser? = null, me: ValeMe? = null, message: String? = null,
    onSignIn: () -> Unit = {}, onSignOut: () -> Unit = {},
    autoUpdates: Boolean = true, onAutoUpdates: (Boolean) -> Unit = {},
) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize().background(Rovian.canvasBrush).verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 22.dp)) {
        Spacer(Modifier.height(24.dp))
        TwoTone("You,", (user?.name?.substringBefore(' ') ?: name).ifBlank { "there" }, style = Rovian.title)
        Spacer(Modifier.height(24.dp))
        AnimatedContent(user == null, transitionSpec = {
            (fadeIn(spring(stiffness = 500f)) + scaleIn(spring(dampingRatio = 0.86f, stiffness = 420f), initialScale = 0.96f)) togetherWith fadeOut(spring(stiffness = 700f))
        }, label = "account") { out ->
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (out) {
                    Row(Modifier.fillMaxWidth().clip(Rovian.TileShape).background(Color.White).press(onName).padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("What Rovian calls you", style = Rovian.small.copy(color = Rovian.Muted))
                            Text(name.ifBlank { "Not set" }, style = Rovian.label.copy(color = Rovian.Ink))
                        }
                        Text("Change", style = Rovian.label.copy(color = Rovian.OrangeDeep))
                    }
                    Column(Modifier.fillMaxWidth().clip(Rovian.TileShape).background(Color.White).padding(18.dp)) {
                        Text("Rovian ID", style = Rovian.small.copy(color = Rovian.Muted))
                        Text("One account for every Rovian app. Sign in on Rovian's own page and your files in Vale, Rovian's cloud storage, follow you to any device.",
                            style = Rovian.body.copy(color = Rovian.Ink))
                        Spacer(Modifier.height(14.dp))
                        BlackPill("Sign in with Rovian ID", Modifier.fillMaxWidth(), onClick = onSignIn)
                    }
                } else user?.let { u ->
                    Row(Modifier.fillMaxWidth().clip(Rovian.TileShape).background(Color.White).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(46.dp).clip(CircleShape).background(Rovian.warmBrush), contentAlignment = Alignment.Center) {
                            Text(u.name.take(1).uppercase(), style = Rovian.label.copy(color = Color.White))
                        }
                        Column(Modifier.weight(1f).padding(start = 14.dp)) {
                            Text("Rovian ID", style = Rovian.small.copy(color = Rovian.Muted))
                            Text(u.name, style = Rovian.label.copy(color = Rovian.Ink))
                            if (u.email.isNotBlank()) Text(u.email, style = Rovian.small.copy(color = Rovian.Muted))
                        }
                        Text("Sign out", style = Rovian.label.copy(color = Rovian.OrangeDeep), modifier = Modifier.press(onSignOut).padding(6.dp))
                    }
                    Column(Modifier.fillMaxWidth().clip(Rovian.TileShape).background(Color.White).padding(18.dp)) {
                        Text("Vale storage", style = Rovian.small.copy(color = Rovian.Muted))
                        if (me == null) Text("Checking…", style = Rovian.label.copy(color = Rovian.Ink))
                        else {
                            Text("${Vale.human(me.usedBytes)} of ${Vale.human(me.quotaBytes)} used", style = Rovian.label.copy(color = Rovian.Ink))
                            Spacer(Modifier.height(12.dp))
                            UsageBar(if (me.quotaBytes > 0) me.usedBytes.toFloat() / me.quotaBytes else 0f)
                        }
                        Spacer(Modifier.height(14.dp))
                        SoftPill("Open Vale", Icons.Rounded.OpenInNew) {
                            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Vale.WEB)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        }
                    }
                }
            }
        }
        message?.let { Text(it, style = Rovian.small.copy(color = Rovian.OrangeDeep), modifier = Modifier.padding(top = 12.dp)) }
        Spacer(Modifier.height(12.dp))
        // Automatic updates: Soreno updates the apps it installed by itself (Android 12 and later), after Defender checks each one.
        Row(Modifier.fillMaxWidth().clip(Rovian.TileShape).background(Color.White).press { onAutoUpdates(!autoUpdates) }.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Update apps automatically", style = Rovian.label.copy(color = Rovian.Ink))
                Text(if (autoUpdates) "Apps you got from Soreno update by themselves, each checked by Rovian Defender first." else "Soreno tells you about updates; you choose when.",
                    style = Rovian.small.copy(color = Rovian.Muted))
            }
            val k by animateFloatAsState(if (autoUpdates) 1f else 0f, spring(dampingRatio = 0.72f, stiffness = 520f), label = "auto")
            Box(Modifier.size(width = 52.dp, height = 32.dp).clip(CircleShape).background(androidx.compose.ui.graphics.lerp(Rovian.Blush, Rovian.Orange, k)).padding(4.dp)) {
                Box(Modifier.graphicsLayer { translationX = k * 20.dp.toPx() }.size(24.dp).clip(CircleShape).background(Color.White))
            }
        }
        Spacer(Modifier.height(12.dp))
        Column(Modifier.fillMaxWidth().clip(Rovian.TileShape).background(Color.White).padding(18.dp)) {
            Text("Catalogue", style = Rovian.small.copy(color = Rovian.Muted))
            Text("$apps apps, from each app's own GitHub release. Every download is checked against its SHA-256 before Android installs it.", style = Rovian.body.copy(color = Rovian.Ink))
            checkedAt?.let { Text("Checked $it", style = Rovian.small.copy(color = Rovian.Muted), modifier = Modifier.padding(top = 6.dp)) }
        }
        Spacer(Modifier.height(110.dp))
    }
}

/** A rounded bar that eases to its value. */
@Composable
fun UsageBar(k: Float) {
    val shown by animateFloatAsState(k.coerceIn(0f, 1f), spring(dampingRatio = 0.9f, stiffness = 120f), label = "bar")
    Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(Rovian.Blush)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(shown.coerceAtLeast(0.02f)).clip(CircleShape)
            .background(Brush.horizontalGradient(listOf(Color(0xFFFF7A90), Rovian.Orange))))
    }
}

/** A quiet pill for a second action inside a white tile: the canvas colour, so it still reads as a button. */
@Composable
private fun SoftPill(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().height(54.dp).press(onClick).clip(CircleShape).background(Rovian.Canvas).padding(horizontal = 26.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        Text(text, style = Rovian.label.copy(color = Rovian.Ink, fontSize = 16.sp))
        if (icon != null) { Spacer(Modifier.width(10.dp)); androidx.compose.material3.Icon(icon, null, tint = Rovian.Ink, modifier = Modifier.size(18.dp)) }
    }
}
