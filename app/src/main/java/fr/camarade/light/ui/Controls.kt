package fr.camarade.light.ui

import android.graphics.BlurMaskFilter
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

object Icons {
    val Power = icon("M12 3V11M7 6A8 8 0 1 0 17 6")
    val Linked = icon("M10 14A4.500 4.500 0 0 0 16.400 14L19 11.400A4.500 4.500 0 0 0 12.600 5L11.500 6.100M14 10A4.500 4.500 0 0 0 7.600 10L5 12.600A4.500 4.500 0 0 0 11.400 19L12.500 17.900")
    val Split = icon("M16.500 16.500L19 14A4.800 4.800 0 0 0 12.200 7.200L11 8.400M7.500 7.500L5 10A4.800 4.800 0 0 0 11.800 16.800L13 15.600M4 4L20 20")
    val Settings = icon("M4 8H12.500M17.500 8H20M4 16H6.500M11.500 16H20M12.500 8A2.500 2.500 0 1 0 17.500 8A2.500 2.500 0 1 0 12.500 8M6.500 16A2.500 2.500 0 1 0 11.500 16A2.500 2.500 0 1 0 6.500 16")
    val Back = icon("M15 5L8 12L15 19")
    val Plus = icon("M12 5V19M5 12H19")
    val Sun = icon("M8 12A4 4 0 1 0 16 12A4 4 0 1 0 8 12M12 2V4M12 20V22M2 12H4M20 12H22M5 5L6.400 6.400M17.600 17.600L19 19M5 19L6.400 17.600M17.600 6.400L19 5")

    private fun icon(data: String): Path = PathParser().parsePathString(data).toPath()
}

@Composable
fun Glyph(icon: Path, color: Color = Ink, size: Dp = 26.dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        scale(this.size.width / 24f, Offset.Zero) {
            drawPath(icon, color, style = Stroke(2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/** Appui avec ressort et vibration, comme dans l'app télécommande. */
@Composable
fun Modifier.springy(
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    longLabel: String? = null,
    onLongClick: (() -> Unit)? = null,
): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.92f else 1f, spring(dampingRatio = 0.45f, stiffness = if (pressed) 1400f else 380f), label = "appui",
    )
    val view = LocalView.current
    LaunchedEffect(pressed) { if (pressed) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
    return this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .semantics { contentDescription = label }
        .combinedClickable(
            interactionSource = source, indication = null, enabled = enabled, role = Role.Button,
            onLongClickLabel = longLabel, onLongClick = onLongClick, onClick = onClick,
        )
}

@Composable
fun Puck(
    label: String,
    onClick: () -> Unit,
    size: Dp,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    glow: Color? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier
            .size(size)
            .springy(label, onClick, enabled)
            .then(if (glow != null) Modifier.glowing(glow, CircleShape) else Modifier.glass(CircleShape)),
        Alignment.Center,
    ) { Box(Modifier.alpha(if (enabled) 1f else 0.35f), Alignment.Center, content = content) }
}

fun inkOn(tint: Color) = if (tint.luminance() > 0.36f) Room else Color.White

@Composable
private fun Modifier.touch(enabled: Boolean, onHold: (Boolean) -> Unit = {}, onPosition: Density.(Offset, Size) -> Unit): Modifier {
    val latest by rememberUpdatedState(onPosition)
    return pointerInput(enabled) {
        if (!enabled) return@pointerInput
        awaitEachGesture {
            val area = Size(size.width.toFloat(), size.height.toFloat())
            val down = awaitFirstDown()
            down.consume()
            onHold(true)
            try {
                latest(this@pointerInput, down.position, area)
                drag(down.id) {
                    it.consume()
                    latest(this@pointerInput, it.position, area)
                }
            } finally {
                onHold(false)
            }
        }
    }
}

class DiscMark(val hue: Float, val saturation: Float, val tint: Color, val active: Boolean)

private val shadow = Paint().apply {
    color = Color.Black.copy(alpha = 0.45f)
    asFrameworkPaint().maskFilter = BlurMaskFilter(18f, BlurMaskFilter.Blur.NORMAL)
}

private fun DrawScope.drawHandle(at: Offset, radius: Float, tint: Color, ring: Color = Color.White) {
    drawIntoCanvas { it.drawCircle(at + Offset(0f, radius * 0.18f), radius, shadow) }
    drawCircle(ring, radius, at)
    drawCircle(tint, radius - 3.dp.toPx(), at)
}

// Moyenne glissante : sans elle, chaque couleur de la palette laisse une arête visible sur le disque.
private val WHEEL = List(73) { i ->
    val around = (-4..4).map { shown((i * 5f + it * 6f + 360f) % 360f) }
    Color(around.map { it.red }.average().toFloat(), around.map { it.green }.average().toFloat(), around.map { it.blue }.average().toFloat())
}

/** Disque des couleurs : la teinte tourne, le centre est pâle. */
@Composable
fun ColourDisc(marks: List<DiscMark>, enabled: Boolean, onPick: (hue: Float, saturation: Float) -> Unit, modifier: Modifier = Modifier) {
    Canvas(
        modifier
            .semantics {
                contentDescription = "Disque des couleurs"
                marks.firstOrNull { it.active }?.let {
                    stateDescription = "Teinte ${it.hue.roundToInt()} degrés, saturation ${(it.saturation * 100).roundToInt()} %"
                }
            }
            .touch(enabled) { p, area ->
                val d = p - Offset(area.width / 2, area.height / 2)
                val angle = (atan2(d.y, d.x) * 180f / PI.toFloat() + 360f) % 360f
                onPick(angle, (d.getDistance() / (area.width / 2 * REACH)).coerceIn(0f, 1f))
            }
            .alpha(if (enabled) 1f else 0.25f),
    ) {
        val r = size.minDimension / 2
        drawDisc(Brush.sweepGradient(WHEEL))
        drawCircle(
            Brush.radialGradient(
                0f to Color(0xFFFFFAF5), 0.12f to Color(0xFFFFFAF5).copy(alpha = 0.90f), 0.32f to Color(0xFFFFFAF5).copy(alpha = 0.50f),
                0.58f to Color(0xFFFFFAF5).copy(alpha = 0.16f), 0.85f to Color.Transparent,
                radius = r,
            ),
            r,
        )
        drawRim()
        marks.sortedBy { it.active }.forEach { m ->
            val angle = m.hue * PI.toFloat() / 180f
            val at = center + Offset(cos(angle), sin(angle)) * (m.saturation * r * REACH)
            drawHandle(at, (if (m.active) 20 else 14).dp.toPx(), m.tint, Color.White.copy(alpha = if (m.active) 1f else 0.8f))
        }
    }
}

/** Disque des blancs : chaud à gauche, froid à droite. */
@Composable
fun WhiteDisc(warmth: Float, enabled: Boolean, onWarmth: (Float) -> Unit, modifier: Modifier = Modifier) {
    val tint = white(warmth)
    Canvas(
        modifier
            .semantics {
                contentDescription = "Température du blanc"
                stateDescription = if (warmth < 0.34f) "Chaud" else if (warmth < 0.67f) "Neutre" else "Froid"
                progressBarRangeInfo = ProgressBarRangeInfo(warmth, 0f..1f)
                if (enabled) setProgress { onWarmth(it.coerceIn(0f, 1f)); true } else disabled()
            }
            .touch(enabled) { p, area ->
                val span = area.width * REACH
                onWarmth(((p.x - (area.width - span) / 2) / span).coerceIn(0f, 1f))
            }
            .alpha(if (enabled) 1f else 0.25f),
    ) {
        drawDisc(Brush.horizontalGradient(listOf(Color(0xFFFF9A45), Color(0xFFFFD9AE), Color(0xFFFFFAF4), Color(0xFFB9D2FF))))
        drawRim()
        drawHandle(Offset(size.width * ((1 - REACH) / 2 + warmth * REACH), center.y), 20.dp.toPx(), tint)
    }
}

private const val REACH = 0.80f

private fun DrawScope.drawDisc(brush: Brush) {
    val r = size.minDimension / 2
    drawIntoCanvas { canvas ->
        val halo = Paint().apply { asFrameworkPaint().maskFilter = BlurMaskFilter(r * 0.20f, BlurMaskFilter.Blur.NORMAL) }
        brush.applyTo(size, halo, 0.42f)
        canvas.drawCircle(center, r * 0.98f, halo)
    }
    drawCircle(brush, r)
}

private fun DrawScope.drawRim() {
    val r = size.minDimension / 2
    drawCircle(Brush.radialGradient(0.80f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.26f), radius = r), r)
    drawCircle(
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.26f), Color.Transparent), center.y - r, center.y - r * 0.25f,
        ),
        r,
    )
}

/** Une nuance : le nom sert aux lecteurs d'écran, [picked] l'élargit. */
class Shade(val name: String, val tint: Color, val picked: Boolean, val onPick: () -> Unit)

/** Nuancier : des gélules lumineuses, celle qui est choisie s'étire et rayonne. */
@Composable
fun Shades(shades: List<Shade>, enabled: Boolean, modifier: Modifier = Modifier) {
    Row(modifier.alpha(if (enabled) 1f else 0.25f), Arrangement.spacedBy(7.dp)) {
        shades.forEach { shade ->
            val lift by animateFloatAsState(
                if (shade.picked) 1f else 0f, spring(dampingRatio = 0.62f, stiffness = 420f), label = "nuance",
            )
            Canvas(
                Modifier.weight((1f + 0.95f * lift).coerceAtLeast(0.5f)).fillMaxHeight()
                    .springy(shade.name, shade.onPick, enabled).semantics { selected = shade.picked },
            ) {
                val glow = lift.coerceIn(0f, 1f)
                val corner = CornerRadius(minOf(size.width, size.height) / 2)
                drawIntoCanvas {
                    pillGlow.color = shade.tint.copy(alpha = 0.20f + 0.65f * glow)
                    it.drawRoundRect(0f, 2.dp.toPx(), size.width, size.height, corner.x, corner.y, pillGlow)
                }
                drawRoundRect(
                    Brush.verticalGradient(
                        0f to lerp(shade.tint, Color.White, 0.30f + 0.18f * glow), 0.5f to shade.tint,
                        1f to lerp(shade.tint, Color.Black, 0.24f - 0.16f * glow),
                    ),
                    cornerRadius = corner,
                )
                drawRoundRect(
                    Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.60f), Color.White.copy(alpha = 0.04f))),
                    cornerRadius = corner, style = Stroke(1.dp.toPx()),
                )
                if (glow > 0f) drawCircle(inkOn(shade.tint).copy(alpha = glow * 0.9f), 3.5.dp.toPx())
            }
        }
    }
}

private val pillGlow = Paint().apply { asFrameworkPaint().maskFilter = BlurMaskFilter(20f, BlurMaskFilter.Blur.NORMAL) }

/** Petit bouton qui montre l'autre disque : les blancs, ou les couleurs. */
@Composable
fun ModeButton(toWhite: Boolean, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Canvas(
        modifier.size(48.dp).springy(if (toWhite) "Passer aux blancs" else "Passer aux couleurs", onClick, enabled)
            .alpha(if (enabled) 1f else 0.25f),
    ) {
        val r = 18.dp.toPx()
        drawIntoCanvas { it.drawCircle(center + Offset(0f, r * 0.15f), r, shadow) }
        if (toWhite) drawCircle(Brush.linearGradient(listOf(WarmWhite, Color(0xFFFFF6EA), CoolWhite), center - Offset(r, r), center + Offset(r, r)), r)
        else {
            drawCircle(Brush.sweepGradient(WHEEL), r)
            drawCircle(Brush.radialGradient(listOf(Color.White, Color.Transparent), radius = r * 0.8f), r * 0.8f)
        }
        drawCircle(Color.White, r, style = Stroke(2.dp.toPx()))
    }
}

/** Luminosité verticale, comme dans le centre de contrôle ; la valeur ne s'affiche que pendant le geste. */
@Composable
fun LevelBar(level: Float, tint: Color, on: Boolean, enabled: Boolean, onLevel: (Float) -> Unit, modifier: Modifier = Modifier) {
    var held by remember { mutableStateOf(false) }
    val reading by animateFloatAsState(if (held) 1f else 0f, label = "valeur")
    val swell by animateFloatAsState(if (held) 1.035f else 1f, spring(dampingRatio = 0.6f, stiffness = 500f), label = "prise")
    val shape = RoundedCornerShape(34.dp)
    Box(
        modifier
            .graphicsLayer { scaleX = swell; scaleY = swell }
            .drawBehind { if (on && enabled) drawGlow(tint, 0.30f * level, Offset(center.x, size.height * (1f - level / 2)), size.height * 0.62f) }
            .glass(shape)
            .semantics {
                contentDescription = "Luminosité"
                progressBarRangeInfo = ProgressBarRangeInfo(level, 0f..1f)
                if (enabled) setProgress { onLevel(it.coerceIn(0f, 1f)); true } else disabled()
            }
            .touch(enabled, { held = it }) { p, area ->
                val rim = 14.dp.toPx()
                onLevel((1f - (p.y - rim) / (area.height - 2 * rim)).coerceIn(0f, 1f))
            }
            .alpha(if (enabled) 1f else 0.3f),
    ) {
        val shade = if (on) tint else Color(0xFF55565E)
        Canvas(Modifier.fillMaxSize()) {
            val top = size.height * (1f - (0.05f + 0.95f * level))
            drawRect(
                Brush.verticalGradient(0f to lerp(shade, Color.White, 0.48f), 0.45f to shade, 1f to lerp(shade, Color.Black, 0.30f), startY = top, endY = size.height),
                Offset(0f, top), Size(size.width, size.height - top),
            )
            val grip = Size(size.width * 0.34f, 4.dp.toPx())
            val y = (top + 9.dp.toPx()).coerceAtMost(size.height - 16.dp.toPx())
            drawRoundRect(inkOn(shade).copy(alpha = 0.85f), Offset((size.width - grip.width) / 2, y), grip, CornerRadius(grip.height / 2))
        }
        Glyph(
            Icons.Sun, if (level > 0.16f) inkOn(lerp(shade, Color.Black, 0.18f)) else Ink, 26.dp,
            Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp),
        )
        Text(
            "${(level * 100).roundToInt().coerceAtLeast(1)}", Modifier.align(Alignment.Center).alpha(reading),
            color = if (level > 0.52f) inkOn(shade) else Ink, style = MaterialTheme.typography.titleLarge,
        )
    }
}
