package fr.camarade.light.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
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
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
private fun Modifier.touch(enabled: Boolean, onPosition: Density.(Offset, Size) -> Unit): Modifier {
    val latest by rememberUpdatedState(onPosition)
    return pointerInput(enabled) {
        if (!enabled) return@pointerInput
        val area = Size(size.width.toFloat(), size.height.toFloat())
        awaitEachGesture {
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

@Composable
fun ColourWheel(
    hue: Float,
    saturation: Float,
    tint: Color,
    enabled: Boolean,
    onPick: (hue: Float, saturation: Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier
            .aspectRatio(1f)
            .alpha(if (enabled) 1f else 0.35f)
            .semantics {
                contentDescription = "Roue des couleurs"
                stateDescription = "Teinte ${hue.roundToInt()} degrés, saturation ${(saturation * 100).roundToInt()} %"
            }
            .touch(enabled) { p, area ->
                val dx = p.x - area.width / 2
                val dy = p.y - area.height / 2
                val angle = (atan2(dy, dx) * 180f / PI.toFloat() + 360f) % 360f
                onPick(angle, (hypot(dx, dy) / (area.width / 2 * WHEEL_REACH)).coerceIn(0f, 1f))
            },
    ) {
        val radius = min(size.width, size.height) / 2
        drawCircle(Brush.sweepGradient(HUES), radius)
        drawCircle(Brush.radialGradient(0f to Color.White, 0.9f to Color.White.copy(alpha = 0f), radius = radius), radius)
        val angle = hue * PI.toFloat() / 180f
        val at = center + Offset(cos(angle), sin(angle)) * (saturation * radius * WHEEL_REACH)
        drawCircle(Room.copy(alpha = 0.35f), 19.dp.toPx(), at)
        drawCircle(Color.White, 17.dp.toPx(), at)
        drawCircle(tint, 13.dp.toPx(), at)
    }
}

private const val WHEEL_REACH = 0.88f
private val HUES = List(7) { Color.hsv((it * 60f) % 360f, 1f, 1f) }

@Composable
fun BeamSlider(
    label: String,
    value: Float,
    brush: Brush,
    enabled: Boolean,
    onValue: (Float) -> Unit,
    modifier: Modifier = Modifier,
    spoken: String = "${(value * 100).roundToInt()} %",
) {
    Canvas(
        modifier
            .fillMaxWidth()
            .height(56.dp)
            .alpha(if (enabled) 1f else 0.35f)
            .semantics {
                contentDescription = label
                stateDescription = spoken
                progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f)
                if (enabled) setProgress { onValue(it.coerceIn(0f, 1f)); true } else disabled()
            }
            .touch(enabled) { p, area ->
                val inset = THUMB_INSET.dp.toPx()
                onValue(((p.x - inset) / (area.width - 2 * inset)).coerceIn(0f, 1f))
            },
    ) {
        drawRoundRect(brush, cornerRadius = CornerRadius(18.dp.toPx()))
        val inset = THUMB_INSET.dp.toPx()
        val x = inset + value * (size.width - 2 * inset)
        val thumb = Size(8.dp.toPx(), 34.dp.toPx())
        val at = Offset(x - thumb.width / 2, (size.height - thumb.height) / 2)
        val halo = 2.dp.toPx()
        drawRoundRect(
            Room.copy(alpha = 0.45f), at - Offset(halo, halo),
            Size(thumb.width + 2 * halo, thumb.height + 2 * halo), CornerRadius(thumb.width),
        )
        drawRoundRect(Color.White, at, thumb, CornerRadius(thumb.width))
    }
}

private const val THUMB_INSET = 20

@Composable
fun PowerButton(on: Boolean, enabled: Boolean, tint: Color, name: String, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val fill = if (on && enabled) tint else Color.White.copy(alpha = 0.08f)
    IconBox(
        label = if (on) "Éteindre $name" else "Allumer $name",
        onClick = onToggle, enabled = enabled, modifier = modifier, background = fill,
    ) {
        drawPower(if (on && enabled) (if (tint.luminance() > 0.3f) Room else Color.White) else if (enabled) Ink else Muted.copy(alpha = 0.5f))
    }
}

@Composable
fun IconBox(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    background: Color = Color.Transparent,
    icon: DrawScope.() -> Unit,
) {
    Box(
        modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(background)
            .clickable(enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        Alignment.Center,
    ) {
        Canvas(Modifier.size(22.dp)) { icon() }
    }
}

fun DrawScope.drawPower(color: Color) {
    val stroke = Stroke(2.dp.toPx(), cap = StrokeCap.Round)
    val inset = size.width * 0.12f
    drawArc(
        color, -55f, 290f, false, Offset(inset, inset * 1.4f),
        Size(size.width - 2 * inset, size.height - 2 * inset), style = stroke,
    )
    drawLine(color, Offset(center.x, size.height * 0.05f), Offset(center.x, size.height * 0.46f), stroke.width, StrokeCap.Round)
}

fun DrawScope.drawBack(color: Color) {
    val path = Path().apply {
        moveTo(size.width * 0.62f, size.height * 0.18f)
        lineTo(size.width * 0.30f, size.height * 0.5f)
        lineTo(size.width * 0.62f, size.height * 0.82f)
    }
    drawPath(path, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
}

fun DrawScope.drawSettings(color: Color) {
    val stroke = 2.dp.toPx()
    listOf(0.28f to 0.66f, 0.72f to 0.34f).forEach { (y, x) ->
        val line = size.height * y
        val knob = Offset(size.width * x, line)
        val r = size.width * 0.13f
        drawLine(color, Offset(size.width * 0.06f, line), Offset(knob.x - r, line), stroke, StrokeCap.Round)
        drawLine(color, Offset(knob.x + r, line), Offset(size.width * 0.94f, line), stroke, StrokeCap.Round)
        drawCircle(color, r, knob, style = Stroke(stroke))
    }
}

@Composable
fun Swatch(color: Color, label: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }
            .alpha(if (enabled) 1f else 0.35f)
            .then(if (selected) Modifier.border(2.dp, Ink, CircleShape) else Modifier),
        Alignment.Center,
    ) {
        Box(Modifier.size(36.dp).background(color, CircleShape))
    }
}

@Composable
fun Segment(options: List<String>, selected: Int, enabled: Boolean, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(16.dp)
    Row(modifier.fillMaxWidth().clip(shape).background(Color.White.copy(alpha = 0.07f))) {
        options.forEachIndexed { i, option ->
            Box(
                Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(shape)
                    .background(if (i == selected) Ink else Color.Transparent)
                    .clickable(enabled, role = Role.Tab) { onSelect(i) }
                    .semantics { this.selected = i == selected },
                Alignment.Center,
            ) {
                Text(
                    option,
                    color = if (i == selected) Room else Ink,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}
