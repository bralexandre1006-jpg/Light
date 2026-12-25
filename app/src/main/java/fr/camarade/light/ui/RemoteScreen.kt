package fr.camarade.light.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fr.camarade.light.Lamp
import fr.camarade.light.LampState
import fr.camarade.light.Scene
import fr.camarade.light.UiState
import fr.camarade.light.tuya.Link
import kotlin.math.abs
import kotlin.math.roundToInt

class RemoteActions(
    val change: ((LampState) -> LampState) -> Unit,
    val link: (linked: Boolean, selected: String?) -> Unit,
    val play: (Scene) -> Unit,
    val saveScene: (id: String?, name: String, recapture: Boolean) -> Unit,
    val deleteScene: (String) -> Unit,
    val rename: (id: String, name: String) -> Unit,
    val identify: (String) -> Unit,
    val settings: () -> Unit,
)

private sealed interface Sheet {
    data class OfLamp(val id: String) : Sheet
    data class OfScene(val scene: Scene?) : Sheet
}

private val QUICK = listOf(
    Triple("Rouge", 0f, 1f), Triple("Orange", 26f, 1f), Triple("Vert", 130f, 1f),
    Triple("Bleu", 225f, 1f), Triple("Violet", 272f, 1f), Triple("Rose", 325f, 0.85f),
)

@Composable
fun RemoteScreen(ui: UiState, actions: RemoteActions) {
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    val targets = ui.targets
    val ready = targets.filter { it.ready }
    val lead = ready.firstOrNull { it.state.on } ?: ready.firstOrNull() ?: targets.firstOrNull() ?: return
    val state = lead.state
    val enabled = ready.isNotEmpty()
    val on = ready.any { it.state.on }
    val tint by animateColorAsState(state.tint(), tween(200), label = "teinte")

    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), Alignment.TopCenter) {
        val screen = maxHeight
        val disc = minOf(maxWidth - 172.dp, 228.dp)
        Column(
            Modifier.widthIn(max = 520.dp).verticalScroll(rememberScrollState()).height(maxOf(screen, 780.dp))
                .padding(top = 8.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Puck("Réglages Tuya", actions.settings, 52.dp) { Glyph(Icons.Settings, size = 22.dp) }
                Notice(ui, Modifier.weight(1f).padding(horizontal = 12.dp))
                Puck(
                    if (on) "Éteindre" else "Allumer", { actions.change { it.copy(on = !on) } }, 52.dp,
                    enabled = enabled, glow = if (on) tint else null,
                ) { Glyph(Icons.Power, if (on) inkOn(tint) else Ink, 24.dp) }
            }

            Lamps(ui, actions, { sheet = Sheet.OfLamp(it) }, Modifier.fillMaxWidth().weight(1f))

            Segment(
                listOf("Couleur", "Blanc"), if (state.colour) 0 else 1, enabled,
                { i -> actions.change { it.copy(on = true, colour = i == 0) } }, Modifier.width(232.dp),
            )
            Spacer(Modifier.height(20.dp))
            Crossfade(state.colour, label = "disque") { colour ->
                Row(
                    Modifier.fillMaxWidth().height(disc), Arrangement.SpaceEvenly, Alignment.CenterVertically,
                ) {
                    val pick = { h: Float, s: Float ->
                        actions.change { it.copy(on = true, colour = true, hue = h, saturation = s) }
                    }
                    if (colour) {
                        Quick(QUICK.take(3), state, enabled, pick)
                        ColourDisc(
                            ui.lamps.mapIndexedNotNull { i, lamp ->
                                if (!lamp.ready || !lamp.state.on || !lamp.state.colour) null
                                else DiscMark(
                                    "${i + 1}", lamp.state.hue, lamp.state.saturation, lamp.state.tint(),
                                    targets.any { it.id == lamp.id },
                                )
                            },
                            enabled, pick, Modifier.size(disc),
                        )
                        Quick(QUICK.drop(3), state, enabled, pick)
                    } else {
                        Text("Chaud", Modifier.width(56.dp), Muted, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
                        WhiteDisc(state.warmth, enabled && state.hasWarmth, { v ->
                            actions.change { it.copy(on = true, colour = false, warmth = v) }
                        }, Modifier.size(disc))
                        Text("Froid", Modifier.width(56.dp), Muted, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            Spacer(Modifier.height(22.dp))
            LevelBar(
                state.level, tint, on, enabled, { v -> actions.change { it.copy(on = true, level = v) } },
                Modifier.padding(horizontal = 20.dp).fillMaxWidth().height(58.dp),
            )
            Spacer(Modifier.height(16.dp))
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(ui.scenes, key = { it.id }) { scene ->
                    SceneCard(scene, ui.activeScene == scene.id, { actions.play(scene) }, { sheet = Sheet.OfScene(scene) })
                }
                item(key = "+") {
                    Box(
                        Modifier.springy("Créer une ambiance", { sheet = Sheet.OfScene(null) }).size(80.dp).glass(SceneShape),
                        Alignment.Center,
                    ) { Glyph(Icons.Plus) }
                }
            }
        }
    }

    when (val open = sheet) {
        is Sheet.OfLamp -> ui.lamps.indexOfFirst { it.id == open.id }.takeIf { it >= 0 }?.let { i ->
            LampSheet(ui.lamps[i], i + 1, actions) { sheet = null }
        }
        is Sheet.OfScene -> SceneSheet(open.scene, actions) { sheet = null }
        null -> Unit
    }
}

@Composable
private fun Notice(ui: UiState, modifier: Modifier) {
    val alert = when {
        !ui.onWifi -> "Connecte le téléphone au Wi-Fi des ampoules"
        ui.lamps.any { it.link == Link.BadKey } -> "Clé refusée : resynchronise dans les réglages"
        ui.lamps.all { it.link == Link.Unreachable } -> "Aucune ampoule ne répond. Sont-elles sous tension ?"
        else -> null
    }
    Text(
        alert.orEmpty(), modifier, Alert, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
private fun Quick(colours: List<Triple<String, Float, Float>>, state: LampState, enabled: Boolean, onPick: (Float, Float) -> Unit) {
    Column(Modifier.fillMaxHeight(), Arrangement.SpaceEvenly) {
        colours.forEach { (name, h, s) ->
            val picked = state.on && abs(state.hue - h) < 2f && abs(state.saturation - s) < 0.02f
            Swatch(name, shown(h, s), picked, enabled) { onPick(h, s) }
        }
    }
}

/** Les ampoules et leur vraie lumière, branchées sur le bouton qui les relie. */
@Composable
private fun Lamps(ui: UiState, actions: RemoteActions, onEdit: (String) -> Unit, modifier: Modifier) {
    val lamps = ui.lamps
    val linked by animateFloatAsState(if (ui.linked) 1f else 0f, tween(450), label = "câble")
    val tints = lamps.map { lamp ->
        animateColorAsState(lamp.state.tint(), tween(250), label = "teinte").value
    }
    val powers = lamps.map { lamp ->
        animateFloatAsState(
            if (lamp.ready && lamp.state.on) 0.45f + 0.55f * lamp.state.level else 0f, tween(400), label = "puissance",
        ).value
    }
    BoxWithConstraints(modifier) {
        val cell = maxOf(maxWidth / lamps.size, 104.dp)
        val bulb = minOf(cell * 0.92f, maxHeight - 86.dp, 190.dp)
        val baseY = maxOf((maxHeight - 86.dp - bulb) / 2, 0.dp) + bulb
        val nodeY = baseY + 6.dp
        val inner = cell * lamps.size
        Box(if (inner > maxWidth) Modifier.horizontalScroll(rememberScrollState()) else Modifier) {
            Canvas(Modifier.width(inner).fillMaxHeight()) {
                val y = (baseY - bulb * 0.54f).toPx()
                lamps.indices.forEach { i ->
                    val x = cell.toPx() * (i + 0.5f)
                    drawGlow(tints[i], 0.62f * powers[i], Offset(x, y), bulb.toPx() * (1.15f + 0.75f * powers[i]))
                }
                if (lamps.size > 1) lamps.indices.forEach { i ->
                    val from = Offset(cell.toPx() * (i + 0.5f), (baseY - bulb * 0.09f).toPx())
                    val towards = if (from.x < center.x) -1f else 1f
                    val to = Offset(center.x + towards * 26.dp.toPx(), nodeY.toPx())
                    val wire = Path().apply {
                        moveTo(from.x, from.y)
                        cubicTo(from.x, to.y + 2.dp.toPx(), from.x - towards * 18.dp.toPx(), to.y, to.x, to.y)
                    }
                    drawPath(wire, Color.White.copy(alpha = 0.13f), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                    val live = linked * if (powers[i] > 0f) 1f else 0f
                    if (live > 0f) {
                        for ((width, alpha) in listOf(9f to 0.10f, 5f to 0.22f, 2.2f to 1f)) {
                            drawPath(
                                wire,
                                Brush.linearGradient(
                                    listOf(tints[i].copy(alpha = alpha * live), lerp(tints[i], Color.White, 0.7f).copy(alpha = alpha * live)), from, to,
                                ),
                                style = Stroke(width.dp.toPx(), cap = StrokeCap.Round),
                            )
                        }
                    }
                }
            }
            Row(Modifier.width(inner).fillMaxHeight()) {
                lamps.forEachIndexed { i, lamp ->
                    LampCell(
                        lamp, i + 1, tints[i], powers[i], ui.targets.any { it.id == lamp.id }, bulb, baseY,
                        { actions.link(lamps.size == 1, lamp.id) }, { onEdit(lamp.id) }, Modifier.width(cell),
                    )
                }
            }
            if (lamps.size > 1) {
                Puck(
                    if (ui.linked) "Séparer les ampoules" else "Relier les ampoules",
                    { actions.link(!ui.linked, ui.targets.first().id) }, 52.dp,
                    Modifier.offset(inner / 2 - 26.dp, nodeY - 26.dp), glow = if (ui.linked) Ink else null,
                ) { Glyph(if (ui.linked) Icons.Linked else Icons.Split, if (ui.linked) Room else Ink, 24.dp) }
            }
        }
    }
}

@Composable
private fun LampCell(
    lamp: Lamp, number: Int, tint: Color, power: Float, chosen: Boolean, bulb: Dp, baseY: Dp,
    onClick: () -> Unit, onEdit: () -> Unit, modifier: Modifier,
) {
    val presence by animateFloatAsState(if (chosen) 1f else 0.45f, tween(300), label = "présence")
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
            .semantics { selected = chosen }
            .alpha(presence),
    ) {
        Canvas(Modifier.fillMaxWidth().height(baseY)) {
            drawBulb(tint, power, bulb.toPx() * 1.12f, Offset(center.x, (baseY - bulb / 2).toPx()))
        }
        Column(
            Modifier.offset(y = baseY + 26.dp).fillMaxWidth().padding(horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "$number  ${lamp.name}", maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (lamp.ready) Ink else Muted, style = MaterialTheme.typography.titleMedium,
            )
            Text(status, maxLines = 1, color = Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

private val SceneShape = RoundedCornerShape(24.dp)

@Composable
private fun SceneCard(scene: Scene, active: Boolean, onPlay: () -> Unit, onEdit: () -> Unit) {
    val glows = scene.looks.map { it.tint() to (0.68f + 0.32f * it.level) }
    Box(
        Modifier
            .springy("Ambiance ${scene.name}", onPlay, longLabel = "Modifier l'ambiance", onLongClick = onEdit)
            .size(112.dp, 80.dp)
            .clip(SceneShape)
            .background(
                Brush.linearGradient(glows.map { (tint, strength) -> lerp(Color.Black, tint, strength * 0.92f) }.let { if (it.size > 1) it else it + it }),
            )
            .drawBehind {
                drawGlow(lerp(glows.first().first, Color.White, 0.25f), glows.first().second * 0.6f, Offset(size.width * 0.2f, 0f), size.width * 0.6f)
                drawRect(Brush.verticalGradient(0.4f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.42f)))
            }
            .border(
                if (active) 2.dp else 1.dp,
                if (active) SolidColor(Color.White)
                else Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.04f))),
                SceneShape,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        Alignment.BottomStart,
    ) {
        Text(scene.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LampSheet(lamp: Lamp, number: Int, actions: RemoteActions, onClose: () -> Unit) {
    var name by remember { mutableStateOf(lamp.name) }
    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(true), containerColor = Matte) {
        SheetBody("Ampoule $number", name, { name = it }) {
            Button({ actions.identify(lamp.id) }, Modifier.fillMaxWidth().height(54.dp), enabled = lamp.ready, colors = quiet()) {
                Text("Faire clignoter", style = MaterialTheme.typography.labelLarge)
            }
            Save(name) { actions.rename(lamp.id, name.trim()); onClose() }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SceneSheet(scene: Scene?, actions: RemoteActions, onClose: () -> Unit) {
    var name by remember { mutableStateOf(scene?.name.orEmpty()) }
    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(true), containerColor = Matte) {
        SheetBody(if (scene == null) "Nouvelle ambiance" else "Modifier l'ambiance", name, { name = it }) {
            if (scene == null) {
                Text(
                    "Elle enregistre la couleur et la luminosité actuelles de chaque ampoule.",
                    color = Muted, style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                Button(
                    { actions.saveScene(scene.id, name.trim().ifEmpty { scene.name }, true); onClose() },
                    Modifier.fillMaxWidth().height(54.dp), colors = quiet(),
                ) { Text("Remplacer par les couleurs actuelles", style = MaterialTheme.typography.labelLarge) }
            }
            Save(name) { actions.saveScene(scene?.id, name.trim(), false); onClose() }
            if (scene != null) {
                TextButton({ actions.deleteScene(scene.id); onClose() }, Modifier.align(Alignment.CenterHorizontally)) {
                    Text("Supprimer l'ambiance", color = Alert, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun quiet() = ButtonDefaults.buttonColors(
    containerColor = Color.White.copy(alpha = 0.10f), contentColor = Ink,
)

@Composable
private fun Save(name: String, onSave: () -> Unit) =
    Button(onSave, Modifier.fillMaxWidth().height(54.dp), enabled = name.isNotBlank()) {
        Text("Enregistrer", style = MaterialTheme.typography.labelLarge)
    }

@Composable
private fun SheetBody(
    title: String, name: String, onName: (String) -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        Arrangement.spacedBy(14.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(
            name, { onName(it.take(24)) }, Modifier.fillMaxWidth(),
            label = { Text("Nom") }, singleLine = true, shape = RoundedCornerShape(18.dp),
        )
        content()
        Spacer(Modifier.height(10.dp))
    }
}
