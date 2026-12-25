package fr.camarade.light.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.camarade.light.Lamp
import fr.camarade.light.LampState
import fr.camarade.light.Scene
import fr.camarade.light.UiState
import fr.camarade.light.tuya.Link
import kotlin.math.abs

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

    val glows = rememberGlows(ui.lamps)

    BoxWithConstraints(
        Modifier.fillMaxSize().grain().windowInsetsPadding(WindowInsets.safeDrawing), Alignment.TopCenter,
    ) {
        val screen = maxHeight
        val disc = minOf(maxWidth - 172.dp, 216.dp)
        Column(Modifier.widthIn(max = 520.dp).verticalScroll(rememberScrollState()).height(maxOf(screen, 820.dp))) {
            Box(Modifier.fillMaxWidth().weight(1f)) {
                Lamps(ui, glows, actions, { sheet = Sheet.OfLamp(it) }, Modifier.fillMaxSize())
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), Arrangement.SpaceBetween) {
                    Puck("Réglages Tuya", actions.settings, 52.dp) { Glyph(Icons.Settings, size = 22.dp) }
                    Puck(
                        if (on) "Éteindre" else "Allumer", { actions.change { it.copy(on = !on) } }, 52.dp,
                        enabled = enabled, glow = if (on) tint else null,
                    ) { Glyph(Icons.Power, if (on) inkOn(tint) else Ink, 24.dp) }
                }
            }
            Notice(ui)
            Spacer(Modifier.height(16.dp))
            Column(
                Modifier.padding(horizontal = 10.dp).fillMaxWidth().litPanel(RoundedCornerShape(40.dp), glows).padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Segment(
                    listOf("Couleur", "Blanc"), if (state.colour) 0 else 1, enabled,
                    { i -> actions.change { it.copy(on = true, colour = i == 0) } }, Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(18.dp))
                Crossfade(state.colour, label = "disque") { colour ->
                    Row(Modifier.fillMaxWidth().height(disc), Arrangement.SpaceBetween, Alignment.CenterVertically) {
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
                            Text("Chaud", Modifier.width(52.dp), Muted, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
                            WhiteDisc(state.warmth, enabled && state.hasWarmth, { v ->
                                actions.change { it.copy(on = true, colour = false, warmth = v) }
                            }, Modifier.size(disc))
                            Text("Froid", Modifier.width(52.dp), Muted, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                LevelBar(
                    state.level, tint, on, enabled, { v -> actions.change { it.copy(on = true, level = v) } },
                    Modifier.fillMaxWidth().height(56.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
            LazyRow(
                Modifier.padding(bottom = 10.dp), contentPadding = PaddingValues(horizontal = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(ui.scenes, key = { it.id }) { scene ->
                    SceneCard(scene, ui.activeScene == scene.id, { actions.play(scene) }, { sheet = Sheet.OfScene(scene) })
                }
                item(key = "+") {
                    Box(
                        Modifier.springy("Créer une ambiance", { sheet = Sheet.OfScene(null) }).size(72.dp, 88.dp).glass(SceneShape),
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
private fun Notice(ui: UiState) {
    val alert = when {
        !ui.onWifi -> "Connecte le téléphone au Wi-Fi des ampoules"
        ui.lamps.any { it.link == Link.BadKey } -> "Clé refusée : resynchronise dans les réglages"
        ui.lamps.all { it.link == Link.Unreachable } -> "Aucune ampoule ne répond. Sont-elles sous tension ?"
        else -> return
    }
    Text(
        alert, Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp), Alert, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall,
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

/** Panneau de verre éclairé par les ampoules juste au-dessus. */
private fun Modifier.litPanel(shape: Shape, glows: List<Glow>): Modifier = this
    .clip(shape)
    .background(Color(0xFF141417))
    .drawBehind {
        glows.forEachIndexed { i, g ->
            drawGlow(g.tint, 0.34f * g.power, Offset(size.width * (i + 0.5f) / glows.size, -20.dp.toPx()), size.width * 0.52f)
        }
    }
    .border(
        1.dp, Brush.verticalGradient(0f to Color.White.copy(alpha = 0.26f), 0.25f to Color.White.copy(alpha = 0.05f), 1f to Color.White.copy(alpha = 0.07f)),
        shape,
    )

private val SceneShape = RoundedCornerShape(26.dp)

@Composable
private fun SceneCard(scene: Scene, active: Boolean, onPlay: () -> Unit, onEdit: () -> Unit) {
    val first = scene.lookFor(0)
    val second = scene.lookFor(1)
    val lift by animateFloatAsState(if (active) 1f else 0f, tween(250), label = "ambiance")
    Column(
        Modifier
            .springy("Ambiance ${scene.name}", onPlay, longLabel = "Modifier l'ambiance", onLongClick = onEdit)
            .semantics { selected = active }
            .size(94.dp, 88.dp)
            .glass(SceneShape)
            .drawBehind {
                if (lift > 0f) {
                    drawRect(Color.White.copy(alpha = 0.10f * lift))
                    drawGlow(first.tint(), 0.55f * lift, Offset(0f, 0f), size.width * 0.9f)
                    drawGlow(second.tint(), 0.55f * lift, Offset(size.width, 0f), size.width * 0.9f)
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(Modifier.fillMaxWidth().weight(1f)) {
            val r = 13.dp.toPx()
            val y = size.height * 0.56f
            drawBead(first.tint(), 0.45f + 0.55f * first.level, Offset(center.x - r * 0.98f, y), r)
            drawBead(second.tint(), 0.45f + 0.55f * second.level, Offset(center.x + r * 0.98f, y), r)
        }
        Text(
            scene.name, Modifier.padding(start = 8.dp, end = 8.dp, bottom = 11.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = if (active) Ink else Ink.copy(alpha = 0.82f), style = MaterialTheme.typography.titleSmall,
        )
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
