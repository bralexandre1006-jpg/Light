package fr.camarade.light.ui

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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

object Icons {
    val Power = icon("M12 3V11M7 6A8 8 0 1 0 17 6")
    val Linked = icon("M10 14A4.500 4.500 0 0 0 16.400 14L19 11.400A4.500 4.500 0 0 0 12.600 5L11.500 6.100M14 10A4.500 4.500 0 0 0 7.600 10L5 12.600A4.500 4.500 0 0 0 11.400 19L12.500 17.900")
    val Settings = icon("M4 8H12.500M17.500 8H20M4 16H6.500M11.500 16H20M12.500 8A2.500 2.500 0 1 0 17.500 8A2.500 2.500 0 1 0 12.500 8M6.500 16A2.500 2.500 0 1 0 11.500 16A2.500 2.500 0 1 0 6.500 16")
    val Back = icon("M15 5L8 12L15 19")
    val Plus = icon("M12 5V19M5 12H19")
    val Sun = icon("M8 12A4 4 0 1 0 16 12A4 4 0 1 0 8 12M12 2V4M12 20V22M2 12H4M20 12H22M5 5L6.400 6.400M17.600 17.600L19 19M5 19L6.400 17.600M17.600 6.400L19 5")
    val Warmth = icon("M10 14V5A2 2 0 0 1 14 5V14A4 4 0 1 1 10 14")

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
            .then(if (glow != null) Modifier.glowing(glow, CircleShape) else Modifier.matte(CircleShape)),
        Alignment.Center,
    ) { Box(Modifier.alpha(if (enabled) 1f else 0.35f), Alignment.Center, content = content) }
}

fun inkOn(tint: Color) = if (tint.luminance() > 0.45f) Room else Color.White

@Composable
private fun Modifier.touch(enabled: Boolean, onPosition: Density.(Offset, Size) -> Unit): Modifier {
    val latest by rememberUpdatedState(onPosition)
    return pointerInput(enabled) {
        if (!enabled) return@pointerInput
        awaitEachGesture {
            val area = Size(size.width.toFloat(), size.height.toFloat())
            val down = awaitFirstDown()
            down.consume()
            latest(this@pointerInput, down.position, area)
            drag(down.id) {
                it.consume()
                latest(this@pointerInput, it.position, area)
            }
        }
    }
}

class PadMark(val label: String, val hue: Float, val saturation: Float, val tint: Color, val active: Boolean)

/** Pavé des couleurs : teinte de gauche à droite, du vif (haut) au pâle (bas). */
@Composable
fun ColourPad(marks: List<PadMark>, enabled: Boolean, onPick: (hue: Float, saturation: Float) -> Unit, modifier: Modifier = Modifier) {
    val text = rememberTextMeasurer()
    val style = MaterialTheme.typography.titleMedium
    Box(modifier.well(RoundedCornerShape(42.dp), RoundedCornerShape(34.dp))) {
        Canvas(
            Modifier
                .fillMaxSize()
                .semantics {
                    contentDescription = "Pavé des couleurs"
                    marks.firstOrNull { it.active }?.let {
                        stateDescription = "Teinte ${it.hue.roundToInt()} degrés, saturation ${(it.saturation * 100).roundToInt()} %"
                    }
                }
                .touch(enabled) { p, area ->
                    val inset = PAD_INSET.dp.toPx()
                    onPick(
                        ((p.x - inset) / (area.width - 2 * inset)).coerceIn(0f, 1f) * 359f,
                        1f - ((p.y - inset) / (area.height - 2 * inset)).coerceIn(0f, 1f),
                    )
                }
                .alpha(if (enabled) 1f else 0.25f)
                .dots(Color.Black.copy(alpha = 0.28f)),
        ) {
            val inset = PAD_INSET.dp.toPx()
            drawRect(Brush.horizontalGradient(HUES, inset, size.width - inset))
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.85f)), inset, size.height))
            drawRect(Color.Black.copy(alpha = 0.30f))
            marks.sortedBy { it.active }.forEach { m ->
                val at = Offset(
                    inset + m.hue / 359f * (size.width - 2 * inset),
                    inset + (1f - m.saturation) * (size.height - 2 * inset),
                )
                val r = (if (m.active) 20 else 14).dp.toPx()
                drawCircle(Color.Black.copy(alpha = 0.35f), r + 3.dp.toPx(), at + Offset(0f, 2.dp.toPx()))
                drawCircle(Color.White.copy(alpha = if (m.active) 1f else 0.75f), r, at)
                drawCircle(m.tint, r - 3.dp.toPx(), at)
                val number = text.measure(m.label, style.copy(color = inkOn(m.tint)))
                drawText(number, topLeft = at - Offset(number.size.width / 2f, number.size.height / 2f))
            }
        }
    }
}

private const val PAD_INSET = 22
private val HUES = List(7) { Color.hsv((it * 60f) % 360f, 1f, 1f) }

/** Capsule verticale : on glisse de bas en haut. */
@Composable
fun Capsule(
    label: String, value: Float, icon: Path, low: Color, high: Color,
    enabled: Boolean, onValue: (Float) -> Unit, modifier: Modifier = Modifier, filled: Boolean = true,
) {
    Box(modifier.well(CircleShape, CircleShape), Alignment.BottomCenter) {
        Canvas(
            Modifier
                .fillMaxSize()
                .semantics {
                    contentDescription = label
                    progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f)
                    if (enabled) setProgress { onValue(it.coerceIn(0f, 1f)); true } else disabled()
                }
                .touch(enabled) { p, area ->
                    val inset = 16.dp.toPx()
                    onValue((1f - (p.y - inset) / (area.height - 2 * inset)).coerceIn(0f, 1f))
                }
                .alpha(if (enabled) 1f else 0.25f)
                .dots(),
        ) {
            val inset = 16.dp.toPx()
            val y = size.height - inset - value * (size.height - 2 * inset)
            val top = if (filled) y - inset / 2 else 0f
            drawRect(Brush.verticalGradient(listOf(high, low), if (filled) y else 0f, size.height), Offset(0f, top), Size(size.width, size.height - top))
            drawLine(
                Color.White, Offset(size.width * 0.3f, y), Offset(size.width * 0.7f, y), 4.dp.toPx(), StrokeCap.Round,
            )
        }
        val base = lerp(high, low, 0.8f)
        Glyph(icon, if (enabled && value > 0.12f || !filled) inkOn(base) else Ink, 22.dp, Modifier.align(Alignment.BottomCenter).bottomGap())
    }
}

private fun Modifier.bottomGap() = this.graphicsLayer { translationY = -14.dp.toPx() }
