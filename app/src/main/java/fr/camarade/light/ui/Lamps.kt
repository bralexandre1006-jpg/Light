package fr.camarade.light.ui

import android.graphics.BlurMaskFilter
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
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
 * Les ampoules suspendues. Reliées, leurs câbles partent du bouton central, lui-même pendu à la caméra ;
 * séparées, chacune pend du bord de l'écran et celle qui est choisie s'avance.
 */
@Composable
fun Lamps(ui: UiState, glows: List<Glow>, actions: RemoteActions, onEdit: (String) -> Unit, top: Dp, modifier: Modifier) {
    val lamps = ui.lamps
    val linked by animateFloatAsState(
        if (ui.linked && lamps.size > 1) 1f else 0f, spring(dampingRatio = 0.7f, stiffness = 90f), label = "câble",
    )
    val swings = lamps.mapIndexed { i, lamp -> rememberSwing(lamp.state.on, ui.linked) * if (i % 2 == 0) 1f else -1f }
    val nearness = lamps.map { lamp ->
        animateFloatAsState(if (ui.targets.any { it.id == lamp.id }) 1f else 0f, spring(dampingRatio = 0.7f, stiffness = 160f), label = "avancée").value
    }
    val notice = when {
        !ui.onWifi -> "Connecte le téléphone au Wi-Fi des ampoules"
        lamps.any { it.link == Link.BadKey } -> "Clé refusée : resynchronise dans les réglages"
        lamps.all { it.link == Link.Unreachable } -> "Aucune ampoule ne répond. Sont-elles sous tension ?"
        else -> null
    }
    val troubled = notice != null || lamps.any { !it.ready }
    val camera = rememberCamera(top)

    BoxWithConstraints(modifier) {
        val node = top + 32.dp
        val cell = maxOf(maxWidth / lamps.size, 112.dp)
        val floor by animateDpAsState(if (troubled) 46.dp else 26.dp, label = "sol")
        val bulb = minOf(maxHeight - floor - node - 44.dp, cell * 1.24f, 264.dp)
        val spare = maxHeight - floor - node - 44.dp - bulb
        val hang = node + 44.dp + spare * 0.62f
        val inner = cell * lamps.size
        Box(if (inner > maxWidth) Modifier.horizontalScroll(rememberScrollState()) else Modifier) {
            Canvas(Modifier.width(inner).fillMaxHeight()) {
                val hook = node.toPx() + 14.dp.toPx()
                val heights = nearness.map { bulb.toPx() * (0.80f + 0.20f * it) }
                val tops = lamps.indices.map { i ->
                    val x = cell.toPx() * (i + 0.5f)
                    val a = swings[i] * PI.toFloat() / 180f
                    val length = hang.toPx() - hook
                    Offset(x - sin(a) * length, hook + cos(a) * length)
                }
                lamps.indices.forEach { i ->
                    val g = glows[i]
                    drawGlow(
                        g.tint, 0.34f * g.power * (0.6f + 0.4f * nearness[i]), tops[i] + Offset(0f, heights[i] * 0.66f),
                        bulb.toPx() * (1.05f + 0.65f * g.power),
                    )
                }
                if (lamps.size > 1) drawTrunk(Offset(camera ?: center.x, 0f), Offset(center.x, node.toPx()), linked, glows)
                lamps.indices.forEach { i ->
                    drawCable(tops[i], cell.toPx() * (i + 0.5f), hook, node.toPx(), linked, glows[i])
                    drawOpal(glows[i].tint, glows[i].power, tops[i], heights[i], swings[i])
                }
            }
            Row(Modifier.width(inner).fillMaxHeight()) {
                lamps.forEachIndexed { i, lamp ->
                    LampTouch(
                        lamp, i + 1, chosen = ui.targets.any { it.id == lamp.id }, quiet = notice != null,
                        onClick = { actions.link(lamps.size == 1, lamp.id) }, onEdit = { onEdit(lamp.id) },
                        Modifier.width(cell).padding(top = node + 36.dp),
                    )
                }
            }
            if (lamps.size > 1) {
                Puck(
                    if (ui.linked) "Séparer les ampoules" else "Relier les ampoules",
                    { actions.link(!ui.linked, ui.targets.first().id) }, 52.dp,
                    Modifier.offset(inner / 2 - 26.dp, node - 26.dp), glow = if (ui.linked) Ink else null,
                ) { Glyph(if (ui.linked) Icons.Linked else Icons.Split, if (ui.linked) Room else Ink, 24.dp) }
            }
        }
        if (notice != null) Text(
            notice, Modifier.align(Alignment.BottomCenter).padding(horizontal = 24.dp, vertical = 12.dp), Alert,
            textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall,
        )
    }
}

/** Abscisse de la caméra percée dans l'écran, si elle existe. */
@Composable
private fun rememberCamera(top: Dp): Float? {
    val view = LocalView.current
    return remember(top) {
        view.rootWindowInsets?.displayCutout?.boundingRects?.firstOrNull { it.top < view.height / 4 }?.exactCenterX()
    }
}

private fun DrawScope.drawTrunk(from: Offset, to: Offset, linked: Float, glows: List<Glow>) {
    val live = linked.coerceIn(0f, 1f)
    if (live == 0f) return
    drawLine(Color(0xFF2E2F35).copy(alpha = live), from, to, 3.5.dp.toPx())
    val power = glows.maxOf { it.power }
    if (power > 0f) {
        drawGlow(Color.White, 0.16f * live, from, 46.dp.toPx())
        drawLine(Color.White.copy(alpha = 0.85f * live), from, to, 2.dp.toPx())
    }
}

private val cableGlow = Paint().apply {
    style = PaintingStyle.Stroke
    asFrameworkPaint().maskFilter = BlurMaskFilter(14f, BlurMaskFilter.Blur.NORMAL)
}

private fun DrawScope.drawCable(end: Offset, x: Float, hook: Float, nodeY: Float, linked: Float, glow: Glow) {
    val side = if (x < center.x) -1f else 1f
    val node = Offset(center.x + side * 20.dp.toPx(), nodeY)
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
            cableGlow.color = glow.tint.copy(alpha = 0.4f * linked.coerceIn(0f, 1f))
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

/** Zone d'appui d'une ampoule ; un texte n'apparaît que si elle ne répond pas. */
@Composable
private fun LampTouch(lamp: Lamp, number: Int, chosen: Boolean, quiet: Boolean, onClick: () -> Unit, onEdit: () -> Unit, modifier: Modifier) {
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
        if (!lamp.ready && !quiet) Text(status, Modifier.padding(bottom = 12.dp), Muted, maxLines = 1, style = MaterialTheme.typography.bodyMedium)
    }
}
