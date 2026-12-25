package fr.camarade.light.ui

import android.graphics.BlurMaskFilter
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.camarade.light.Lamp
import fr.camarade.light.UiState
import fr.camarade.light.tuya.Link
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Lumière affichée d'une ampoule, animée. */
class Glow(val tint: Color, val power: Float)

@Composable
fun rememberGlows(lamps: List<Lamp>): List<Glow> = lamps.map { lamp ->
    val tint by animateColorAsState(lamp.state.tint(), tween(250), label = "teinte")
    val power by animateFloatAsState(
        if (lamp.ready && lamp.state.on) 0.35f + 0.65f * lamp.state.level else 0f, tween(450), label = "puissance",
    )
    Glow(tint, power)
}

/** Un petit élan à chaque allumage ou changement de branchement, puis l'ampoule se stabilise. */
@Composable
private fun rememberSwing(vararg causes: Any): Float {
    val angle = remember { Animatable(0f) }
    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(*causes) {
        if (settled) angle.animateTo(0f, spring(dampingRatio = 0.16f, stiffness = 26f), initialVelocity = 26f)
        settled = true
    }
    return angle.value
}

/**
 * Les ampoules suspendues. Reliées, leurs câbles partent du bouton central ; séparées, chacun rejoint le plafond.
 */
@Composable
fun Lamps(ui: UiState, glows: List<Glow>, actions: RemoteActions, onEdit: (String) -> Unit, modifier: Modifier) {
    val lamps = ui.lamps
    val linked by animateFloatAsState(
        if (ui.linked && lamps.size > 1) 1f else 0f, spring(dampingRatio = 0.7f, stiffness = 90f), label = "câble",
    )
    val swings = lamps.mapIndexed { i, lamp -> rememberSwing(lamp.state.on, ui.linked) * if (i % 2 == 0) 1f else -1f }

    BoxWithConstraints(modifier) {
        val cell = maxOf(maxWidth / lamps.size, 112.dp)
        val label = 62.dp
        val bulb = minOf(maxHeight - label - 96.dp, cell * 1.12f, 218.dp)
        val drop = maxHeight - label - bulb
        val inner = cell * lamps.size
        Box(if (inner > maxWidth) Modifier.horizontalScroll(rememberScrollState()) else Modifier) {
            Canvas(Modifier.width(inner).fillMaxHeight()) {
                val hook = NODE_Y.dp.toPx() + 14.dp.toPx()
                val tops = lamps.indices.map { i ->
                    val x = cell.toPx() * (i + 0.5f)
                    val a = swings[i] * PI.toFloat() / 180f
                    val length = drop.toPx() - hook
                    Offset(x - sin(a) * length, hook + cos(a) * length)
                }
                lamps.indices.forEach { i ->
                    val g = glows[i]
                    drawGlow(g.tint, 0.60f * g.power, tops[i] + Offset(0f, bulb.toPx() * 0.66f), bulb.toPx() * (0.95f + 0.75f * g.power))
                }
                lamps.indices.forEach { i ->
                    drawCable(tops[i], cell.toPx() * (i + 0.5f), hook, linked, glows[i])
                    drawOpal(glows[i].tint, glows[i].power, tops[i], bulb.toPx(), swings[i])
                }
            }
            Row(Modifier.width(inner).fillMaxHeight()) {
                lamps.forEachIndexed { i, lamp ->
                    LampLabel(
                        lamp, i + 1, chosen = ui.targets.any { it.id == lamp.id },
                        onClick = { actions.link(lamps.size == 1, lamp.id) }, onEdit = { onEdit(lamp.id) },
                        Modifier.width(cell).padding(top = 72.dp),
                    )
                }
            }
            if (lamps.size > 1) {
                Puck(
                    if (ui.linked) "Séparer les ampoules" else "Relier les ampoules",
                    { actions.link(!ui.linked, ui.targets.first().id) }, 52.dp,
                    Modifier.offset(inner / 2 - 26.dp, (NODE_Y - 26).dp), glow = if (ui.linked) Ink else null,
                ) { Glyph(if (ui.linked) Icons.Linked else Icons.Split, if (ui.linked) Room else Ink, 24.dp) }
            }
        }
    }
}

/** Centre vertical du bouton de liaison, aligné sur la barre du haut. */
const val NODE_Y = 34

private val cableGlow = Paint().apply {
    style = PaintingStyle.Stroke
    asFrameworkPaint().maskFilter = BlurMaskFilter(14f, BlurMaskFilter.Blur.NORMAL)
}

private fun DrawScope.drawCable(end: Offset, x: Float, hook: Float, linked: Float, glow: Glow) {
    val side = if (x < center.x) -1f else 1f
    val node = Offset(center.x + side * 20.dp.toPx(), NODE_Y.dp.toPx())
    val start = lerp(Offset(x, -90.dp.toPx()), node, linked)
    val first = lerp(Offset(x, 0f), Offset(x - side * 26.dp.toPx(), node.y + 2.dp.toPx()), linked)
    val second = lerp(Offset(x, hook), Offset(x, node.y + 2.dp.toPx()), linked)
    val cable = Path().apply {
        moveTo(start.x, start.y)
        cubicTo(first.x, first.y, second.x, second.y, end.x, end.y + 2.dp.toPx())
    }
    drawPath(cable, Color(0xFF2E2F35), style = Stroke(3.5.dp.toPx(), cap = StrokeCap.Round))
    drawPath(cable, Color.White.copy(alpha = 0.10f), style = Stroke(1.dp.toPx(), cap = StrokeCap.Round))
    if (glow.power > 0f && linked > 0f) {
        val far = lerp(glow.tint, Color.White, 0.75f)
        drawIntoCanvas {
            cableGlow.color = glow.tint.copy(alpha = 0.7f * linked.coerceIn(0f, 1f))
            cableGlow.strokeWidth = 4.dp.toPx()
            it.drawPath(cable, cableGlow)
        }
        val live = linked.coerceIn(0f, 1f)
        drawPath(
            cable, Brush.linearGradient(listOf(far.copy(alpha = live), lerp(glow.tint, Color.White, 0.25f).copy(alpha = live)), start, end),
            style = Stroke(2.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}

@Composable
private fun LampLabel(lamp: Lamp, number: Int, chosen: Boolean, onClick: () -> Unit, onEdit: () -> Unit, modifier: Modifier) {
    val presence by animateFloatAsState(if (chosen) 1f else 0.5f, tween(300), label = "présence")
    val status = when {
        lamp.link == Link.BadKey -> "Clé refusée"
        lamp.link == Link.Unreachable -> "Injoignable"
        !lamp.ready -> "Recherche…"
        lamp.state.on -> "${(lamp.state.level * 100).roundToInt().coerceAtLeast(1)} %"
        else -> "Éteinte"
    }
    Box(
        modifier
            .fillMaxHeight()
            .springy("Ampoule $number, ${lamp.name}, $status", onClick, longLabel = "Renommer ou faire clignoter", onLongClick = onEdit)
            .semantics { selected = chosen },
        Alignment.BottomCenter,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                Modifier.alpha(presence), Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
            ) {
                Box(Modifier.size(22.dp).background(if (chosen) Ink else Color.White.copy(alpha = 0.25f), CircleShape), Alignment.Center) {
                    Text("$number", color = if (chosen) Room else Ink, style = MaterialTheme.typography.labelSmall)
                }
                Text(
                    lamp.name, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = if (lamp.ready) Ink else Muted, style = MaterialTheme.typography.titleMedium,
                )
            }
            Text(status, Modifier.padding(top = 1.dp), Muted, maxLines = 1, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
