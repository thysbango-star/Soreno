package com.rovian.soreno.ui

import androidx.activity.compose.BackHandler
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import com.rovian.soreno.R
import com.rovian.soreno.data.RovianApp
import com.rovian.soreno.design.Grow
import com.rovian.soreno.design.Rovian
import com.rovian.soreno.design.press
import com.rovian.soreno.design.quietClick
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** Each catalogue app's Rovian glass icon (made by Soreno's icon optimizer), or null. */
fun glassIcon(id: String): Int? = when (id) {
    "forma" -> R.drawable.glass_forma
    "nude" -> R.drawable.glass_nude
    "passgate" -> R.drawable.glass_passgate
    "defender" -> R.drawable.glass_defender
    "nebula" -> R.drawable.glass_nebula
    "wave" -> R.drawable.glass_wave
    "r3cket" -> R.drawable.glass_r3cket
    "capture" -> R.drawable.glass_capture
    "rovianapp" -> R.drawable.glass_rovianapp
    "mood" -> R.drawable.glass_mood
    "portal" -> R.drawable.glass_portal
    "soreno" -> R.drawable.glass_soreno
    else -> null
}

/** An app's glass icon, with a soft shadow under it. Falls back to its colours and initial. */
@Composable
fun GlassIcon(app: RovianApp, size: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    val res = glassIcon(app.id)
    Box(modifier.size(size).shadow(size * 0.12f, RoundedCornerShape(size * 0.26f), ambientColor = Color(0x33000000), spotColor = Color(0x33000000))
        .clip(RoundedCornerShape(size * 0.26f)), contentAlignment = Alignment.Center) {
        if (res != null) Image(painterResource(res), app.name, Modifier.fillMaxSize())
        else Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(app.info.from, app.info.to))), contentAlignment = Alignment.Center) {
            Text(app.name.take(1), style = Rovian.title.copy(color = Color.White, fontSize = (size.value * 0.42f).sp))
        }
    }
}

/**
 * Asks for your fingerprint (or face, or the phone's PIN if that's all it has). True: confirmed. False: cancelled or
 * failed. Null: the phone has no screen lock at all, so there's nothing to confirm with.
 */
suspend fun confirmIdentity(activity: FragmentActivity, title: String, subtitle: String): Boolean? {
    val bm = BiometricManager.from(activity)
    val strong = bm.canAuthenticate(BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS
    val any = if (android.os.Build.VERSION.SDK_INT >= 30) BIOMETRIC_WEAK or DEVICE_CREDENTIAL else BIOMETRIC_WEAK
    if (!strong && bm.canAuthenticate(any) != BiometricManager.BIOMETRIC_SUCCESS) return null
    return suspendCancellableCoroutine { cont ->
        val prompt = BiometricPrompt(activity, androidx.core.content.ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { if (cont.isActive) cont.resume(true) }
            override fun onAuthenticationError(code: Int, msg: CharSequence) { if (cont.isActive) cont.resume(false) }
        })
        val info = BiometricPrompt.PromptInfo.Builder().setTitle(title).setSubtitle(subtitle).apply {
            if (android.os.Build.VERSION.SDK_INT >= 30) setAllowedAuthenticators(if (strong) BIOMETRIC_STRONG else any)
            else setNegativeButtonText("Cancel")
            if (strong) setNegativeButtonText("Cancel")
        }.setConfirmationRequired(false).build()
        prompt.authenticate(info)
        cont.invokeOnCancellation { prompt.cancelAuthentication() }
    }
}

private enum class Confirm { ASKING, RETRY, NO_LOCK, DONE }

/**
 * Soreno's "Get" sheet, after the App Store's: the app (or apps), who's getting them, and your fingerprint.
 * When Android says it's you, a ring draws round the fingerprint and turns into a tick, then the sheet goes.
 * [authenticate] is the fingerprint check; the film passes a stand-in.
 */
@Composable
fun GetSheet(apps: List<RovianApp>, who: String, update: Boolean, authenticate: suspend () -> Boolean?, onConfirmed: () -> Unit, onCancel: () -> Unit) {
    var state by remember { mutableStateOf(Confirm.ASKING) }
    val rise = remember { Animatable(1f) }
    val ring = remember { Animatable(0f) }
    val tick = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    BackHandler { if (state != Confirm.DONE) onCancel() }
    suspend fun ask() {
        state = Confirm.ASKING
        when (authenticate()) {
            true -> {
                state = Confirm.DONE
                ring.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
                tick.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 300f))
                delay(520)
                rise.animateTo(1f, tween(260))
                onConfirmed()
            }
            false -> state = Confirm.RETRY
            null -> state = Confirm.NO_LOCK
        }
    }
    LaunchedEffect(Unit) {
        rise.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = 340f))
        delay(150); ask()
    }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.42f * (1f - rise.value))).quietClick { if (state != Confirm.DONE) onCancel() }) {
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().graphicsLayer { translationY = rise.value * size.height }
            .clip(Rovian.SheetShape).background(Rovian.Canvas).quietClick {}.navigationBarsPadding().padding(horizontal = 22.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Soreno", style = Rovian.heading.copy(color = Rovian.Ink))
                Grow()
                if (state != Confirm.DONE) Text("Cancel", style = Rovian.label.copy(color = Rovian.OrangeDeep), modifier = Modifier.clip(CircleShape).quietClick(onCancel).padding(10.dp))
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth().clip(Rovian.TileShape).background(Color.White).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(60.dp)) {
                    apps.take(3).reversed().forEachIndexed { i, a ->
                        val k = apps.take(3).size - 1 - i
                        GlassIcon(a, 56.dp, Modifier.graphicsLayer { translationX = k * 7f; translationY = -k * 5f; scaleX = 1f - k * 0.06f; scaleY = 1f - k * 0.06f })
                    }
                }
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(if (apps.size == 1) apps[0].name else "${apps.size} apps", style = Rovian.label.copy(color = Rovian.Ink, fontSize = 18.sp))
                    Text(if (apps.size == 1) "Rovian · Free · ${apps[0].android?.let { mb(it.size) } ?: ""}" else apps.joinToString(", ") { it.name },
                        style = Rovian.small.copy(color = Rovian.Muted), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 14.dp)) {
                Text("For", style = Rovian.small.copy(color = Rovian.Muted)); Spacer(Modifier.width(8.dp))
                Text(who, style = Rovian.small.copy(color = Rovian.Ink)); Grow()
                Text("Checked by Rovian Defender", style = Rovian.small.copy(color = Rovian.Muted))
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Rovian.Line))
            Column(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                FingerprintTick(state, ring.value, tick.value, Modifier.size(112.dp).then(
                    if (state == Confirm.RETRY) Modifier.press { scope.launch { ask() } } else Modifier))
                Spacer(Modifier.height(14.dp))
                AnimatedContent(state, transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) }, label = "msg") { s ->
                    Text(when (s) {
                        Confirm.ASKING -> "Confirm with your fingerprint"
                        Confirm.RETRY -> "Didn't go through. Tap the fingerprint to try again"
                        Confirm.NO_LOCK -> "Your phone has no screen lock, so there's nothing to confirm with"
                        Confirm.DONE -> "Done"
                    }, style = Rovian.label.copy(color = if (s == Confirm.DONE) Rovian.OrangeDeep else Rovian.Ink))
                }
                if (state == Confirm.NO_LOCK) {
                    Spacer(Modifier.height(14.dp))
                    Box(Modifier.height(54.dp).press { scope.launch { state = Confirm.DONE; ring.animateTo(1f, tween(420)); tick.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 300f)); delay(400); rise.animateTo(1f, tween(240)); onConfirmed() } }
                        .clip(CircleShape).background(Rovian.Orange).padding(horizontal = 34.dp), contentAlignment = Alignment.Center) {
                        Text(if (update) "Update" else "Get", style = Rovian.label.copy(color = Color.White))
                    }
                }
            }
        }
    }
}

/** The fingerprint that a ring draws round, then turns into a tick. */
@Composable
private fun FingerprintTick(state: Confirm, ring: Float, tick: Float, modifier: Modifier) {
    val pulse = rememberInfiniteTransition(label = "pulse")
    val p by pulse.animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Reverse), label = "p")
    val brand = Rovian.Orange
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2
            val fill = (tick * 1.4f).coerceIn(0f, 1f)
            // the light disc behind the fingerprint, filling with colour as the tick arrives
            drawCircle(Color(0xFFFFE3E8).copy(alpha = 1f - fill), r * (0.86f + if (state == Confirm.ASKING) 0.04f * p else 0f))
            drawCircle(brand.copy(alpha = fill), r * 0.86f)
            // the ring that draws round it once Android says it's you
            if (ring > 0f) drawArc(brand, -90f, 360f * ring, false, Offset(size.width / 2 - r * 0.95f, size.height / 2 - r * 0.95f), Size(r * 1.9f, r * 1.9f),
                style = Stroke(width = r * 0.07f, cap = StrokeCap.Round))
            if (tick > 0f) {
                val path = Path().apply { moveTo(size.width * 0.33f, size.height * 0.52f); lineTo(size.width * 0.45f, size.height * 0.64f); lineTo(size.width * 0.68f, size.height * 0.38f) }
                val pm = PathMeasure(); pm.setPath(path, false)
                val part = Path(); pm.getSegment(0f, pm.length * tick.coerceIn(0f, 1f), part, true)
                drawPath(part, Color.White, style = Stroke(width = r * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
        val fade = (1f - tick * 2f).coerceIn(0f, 1f)
        Icon(Icons.Rounded.Fingerprint, null, tint = brand, modifier = Modifier.size(56.dp).graphicsLayer {
            alpha = fade; scaleX = 0.7f + 0.3f * fade; scaleY = 0.7f + 0.3f * fade
        })
    }
}

/** The app page's button: a pill (Get, Update, Open) that turns into a progress ring while it works. */
@Composable
fun GetButton(label: String, progress: Float?, busy: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val working = progress != null || busy
    val w by animateDpAsState(if (working) 44.dp else 112.dp, spring(dampingRatio = 0.8f, stiffness = 420f), label = "w")
    val spin = rememberInfiniteTransition(label = "spin")
    val a by spin.animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "a")
    Box(modifier.height(44.dp).width(w).press(onClick).clip(CircleShape).background(if (working) Rovian.Blush else Rovian.Orange), contentAlignment = Alignment.Center) {
        if (!working) Text(label, style = Rovian.label.copy(color = Color.White, fontSize = 16.sp), maxLines = 1)
        else Canvas(Modifier.size(32.dp)) {
            val st = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
            if (progress != null) {
                drawArc(Color(0x33FF3358), 0f, 360f, false, style = st)
                drawArc(Color(0xFFFF3358), -90f, 360f * progress, false, style = st)
                drawRect(Color(0xFFFF3358), Offset(size.width * 0.36f, size.height * 0.36f), Size(size.width * 0.28f, size.height * 0.28f))
            } else drawArc(Color(0xFFFF3358), a, 270f, false, style = st)
        }
    }
}
