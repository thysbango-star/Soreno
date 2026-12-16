package com.rovian.soreno.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rovian.soreno.R
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * The Rovian design pattern, copied from the "Hey, Catherine" screens (every Rovian app follows it):
 *
 *  - a warm cream canvas that blushes to peach at the bottom; one ink colour; one warm accent
 *  - big, light titles in two tones ("Hey," muted, "Catherine" ink)
 *  - everything you press is round: pill chips (black when chosen, milk-glass when not), 48 dp circle buttons,
 *    a black pill for the main action, small yellow badges
 *  - photos sit in 32 dp cards with their name over a soft fade; people sit in flower-shaped frames
 *  - a black bar at the bottom; the chosen tab is a white circle
 *  - type is Inter: Display cuts for titles, Text cuts for everything else
 */
object Rovian {
    // Colour
    val Canvas = Color(0xFFF7F1EC)
    val CanvasTop = Color(0xFFFFFCFA)
    val Blush = Color(0xFFF6DCE1)
    val Peach = Color(0xFFF7C1CB)
    val Orange = Color(0xFFFF3358)   // Soreno red-pink (named Orange: the shared Rovian design slot for the brand colour)
    val OrangeDeep = Color(0xFFE0244A)
    val Ink = Color(0xFF111111)
    val Muted = Color(0xFF948A83)
    val Faint = Color(0xFFC5BBB4)
    val Milk = Color(0xB3FFFFFF)        // milk glass on light
    val MilkOnColour = Color(0x40FFFFFF) // milk glass on orange or a photo
    val Card = Color(0xFFFFFFFF)
    val Line = Color(0x14111111)
    val Badge = Color(0xFFF7C948)
    val Blue = Color(0xFF3D7BFF)

    val canvasBrush = Brush.verticalGradient(0f to CanvasTop, 0.55f to Canvas, 1f to Blush)
    val warmBrush = Brush.verticalGradient(listOf(Color(0xFFFF7A90), Orange, OrangeDeep))

    // Shape
    val CardShape = RoundedCornerShape(32.dp)
    val TileShape = RoundedCornerShape(26.dp)
    val SheetShape = RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp)

    // Type
    val Display = FontFamily(
        Font(R.font.inter_display_light, FontWeight.Light),
        Font(R.font.inter_display_regular, FontWeight.Normal),
        Font(R.font.inter_display_medium, FontWeight.Medium),
        Font(R.font.inter_display_semibold, FontWeight.SemiBold),
        Font(R.font.inter_display_bold, FontWeight.Bold),
        Font(R.font.inter_display_black, FontWeight.Black),
    )
    val Text = FontFamily(
        Font(R.font.inter_text_regular, FontWeight.Normal),
        Font(R.font.inter_text_medium, FontWeight.Medium),
        Font(R.font.inter_text_semibold, FontWeight.SemiBold),
        Font(R.font.inter_text_bold, FontWeight.Bold),
    )

    val hero = TextStyle(fontFamily = Display, fontWeight = FontWeight.Normal, fontSize = 42.sp, lineHeight = 46.sp, letterSpacing = (-0.8).sp)
    val title = TextStyle(fontFamily = Display, fontWeight = FontWeight.Normal, fontSize = 32.sp, lineHeight = 36.sp, letterSpacing = (-0.5).sp)
    val heading = TextStyle(fontFamily = Display, fontWeight = FontWeight.Medium, fontSize = 22.sp, lineHeight = 27.sp, letterSpacing = (-0.2).sp)
    val body = TextStyle(fontFamily = Text, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 21.sp)
    val label = TextStyle(fontFamily = Text, fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 19.sp)
    val small = TextStyle(fontFamily = Text, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 17.sp)
    val tiny = TextStyle(fontFamily = Text, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp)
    val number = TextStyle(fontFamily = Display, fontWeight = FontWeight.Normal, fontSize = 44.sp, lineHeight = 48.sp, letterSpacing = (-1).sp, fontFeatureSettings = "tnum")
}

// ------------------------------------------------------------------------------------------------ text

/** "Hey, Catherine": the first words muted, the rest in ink. */
@Composable
fun TwoTone(muted: String, strong: String, style: TextStyle = Rovian.hero, mutedColor: Color = Rovian.Faint, strongColor: Color = Rovian.Ink, modifier: Modifier = Modifier) {
    Text(buildAnnotatedString {
        withStyle(SpanStyle(color = mutedColor)) { append(muted) }
        append(" ")
        withStyle(SpanStyle(color = strongColor)) { append(strong) }
    }, style = style, modifier = modifier)
}

// ------------------------------------------------------------------------------------------------ press

/** Everything you can press gives a little: 0.96 while held, back on a soft spring. */
fun Modifier.press(onClick: () -> Unit): Modifier = composed {
    val scale = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    this
        .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
        .pointerInput(onClick) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                scope.launch { scale.animateTo(0.95f, tween(90)) }
                val up = waitForUpOrCancellation()
                scope.launch { scale.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow)) }
                if (up != null) onClick()
            }
        }
}

// ------------------------------------------------------------------------------------------------ controls

/** A round 48 dp button: milk glass, or black when [dark]. An optional yellow badge with a number. */
@Composable
fun CircleButton(icon: ImageVector, label: String, dark: Boolean = false, onColour: Boolean = false, badge: Int? = null, size: Dp = 48.dp, onClick: () -> Unit) {
    Box(Modifier.size(size)) {
        Box(
            Modifier.size(size).press(onClick).clip(CircleShape)
                .background(if (dark) Rovian.Ink else if (onColour) Rovian.MilkOnColour else Rovian.Milk),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, label, tint = if (dark || onColour) Color.White else Rovian.Ink, modifier = Modifier.size(size * 0.46f))
        }
        if (badge != null && badge > 0) Box(
            Modifier.align(Alignment.TopEnd).offset(x = 3.dp, y = (-3).dp).size(18.dp).clip(CircleShape).background(Rovian.Badge),
            contentAlignment = Alignment.Center,
        ) { Text("$badge", style = Rovian.tiny.copy(color = Rovian.Ink, fontWeight = FontWeight.Bold, fontSize = 10.sp)) }
    }
}

/** A pill chip. Chosen = black with white words; otherwise milk glass, with a little × if it can be removed. */
@Composable
fun Chip(text: String, selected: Boolean, removable: Boolean = false, onColour: Boolean = false, icon: ImageVector? = null, onClick: () -> Unit) {
    Row(
        Modifier.height(44.dp).press(onClick).clip(CircleShape)
            .background(if (selected) Rovian.Ink else if (onColour) Rovian.MilkOnColour else Rovian.Milk)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (removable && !selected) {
            Icon(Icons.Rounded.Close, null, tint = Rovian.Ink, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
        } else if (icon != null) {
            Icon(icon, null, tint = if (selected || onColour) Color.White else Rovian.Ink, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = Rovian.label.copy(color = if (selected || onColour) Color.White else Rovian.Ink))
    }
}

/** The main action: a black pill (or white on dark). */
@Composable
fun BlackPill(text: String, modifier: Modifier = Modifier, white: Boolean = false, icon: ImageVector? = null, onClick: () -> Unit) {
    Row(
        modifier.height(54.dp).press(onClick).clip(CircleShape).background(if (white) Color.White else Rovian.Ink).padding(horizontal = 26.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        Text(text, style = Rovian.label.copy(color = if (white) Rovian.Ink else Color.White, fontSize = 16.sp))
        if (icon != null) { Spacer(Modifier.width(10.dp)); Icon(icon, null, tint = if (white) Rovian.Ink else Color.White, modifier = Modifier.size(18.dp)) }
    }
}

/** The black bar along the bottom; the chosen tab is a white circle. */
@Composable
fun TabBar(tabs: List<Pair<ImageVector, String>>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    Row(
        modifier.fillMaxWidth().clip(Rovian.SheetShape).background(Rovian.Ink).navigationBarsPadding().padding(horizontal = 18.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEachIndexed { i, (icon, label) ->
            val on = i == selected
            Box(
                Modifier.size(54.dp).press { onSelect(i) }.clip(CircleShape).background(if (on) Color.White else Color.Transparent),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, label, tint = if (on) Rovian.Ink else Color.White, modifier = Modifier.size(24.dp)) }
        }
    }
}

/** A floating milk-glass bar (Capture's albums): the chosen tab is a black circle. */
@Composable
fun FloatingTabs(tabs: List<Pair<ImageVector, String>>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    Row(
        modifier.height(72.dp).clip(CircleShape).background(Color(0xE6FFFFFF)).border(1.dp, Rovian.Line, CircleShape).padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEachIndexed { i, (icon, label) ->
            val on = i == selected
            Box(
                Modifier.size(56.dp).press { onSelect(i) }.clip(CircleShape).background(if (on) Rovian.Ink else Color.Transparent),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, label, tint = if (on) Color.White else Rovian.Ink, modifier = Modifier.size(24.dp)) }
        }
    }
}

@Composable
fun RowScope.Grow() = Spacer(Modifier.weight(1f))

// ------------------------------------------------------------------------------------------------ shapes

/** The flower frame people sit in: a circle with soft scallops round its edge. */
class FlowerShape(private val petals: Int = 8, private val depth: Float = 0.085f) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val p = Path()
        val c = Offset(size.width / 2, size.height / 2)
        val r = size.minDimension / 2
        val steps = 180
        for (i in 0..steps) {
            val a = 2 * PI * i / steps
            val rr = r * (1 - depth + depth * cos(petals * a)).toFloat()
            val x = c.x + rr * cos(a).toFloat(); val y = c.y + rr * sin(a).toFloat()
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close()
        return Outline.Generic(p)
    }
}

/** A small dark pill over a photo or a person ("0.2 km", "26 photos"). */
@Composable
fun Tag(text: String, modifier: Modifier = Modifier, light: Boolean = false) {
    Text(text, style = Rovian.tiny.copy(color = if (light) Rovian.Ink else Color.White),
        modifier = modifier.clip(CircleShape).background(if (light) Color(0xE6FFFFFF) else Color(0xCC1C1C1C)).padding(horizontal = 9.dp, vertical = 4.dp))
}

/** A clickable area without the ripple (the press scale is the feedback). */
fun Modifier.quietClick(onClick: () -> Unit): Modifier = composed {
    clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
}
