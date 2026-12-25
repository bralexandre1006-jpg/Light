package fr.camarade.light.ui

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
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
    val tint by animateColorAsState(state.tint(), label = "teinte")

    BoxWithConstraints(Modifier.fillMaxSize().background(Backdrop).windowInsetsPadding(WindowInsets.safeDrawing), Alignment.TopCenter) {
        val screen = maxHeight
        val narrow = maxWidth < 390.dp
        Column(
            Modifier.widthIn(max = 520.dp).verticalScroll(rememberScrollState()).heightIn(min = screen).height(maxOf(screen, 730.dp))
                .padding(top = 10.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val side = Modifier.padding(horizontal = 24.dp)
            Row(side.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Puck(
                    if (on) "Éteindre" else "Allumer", { actions.change { it.copy(on = !on) } }, 76.dp,
                    enabled = enabled, glow = if (on) tint else null,
                ) { Glyph(Icons.Power, if (on) inkOn(tint) else Ink, 34.dp) }
                if (ui.lamps.size > 1) {
                    Puck(
                        if (ui.linked) "Séparer les ampoules" else "Relier les ampoules",
                        { actions.link(!ui.linked, lead.id) }, 76.dp, glow = if (ui.linked) Ink else null,
                    ) { Glyph(Icons.Linked, if (ui.linked) Room else Ink, 32.dp) }
                }
                Puck("Réglages Tuya", actions.settings, 76.dp) { Glyph(Icons.Settings, size = 30.dp) }
            }

            Column(side, Arrangement.spacedBy(12.dp)) {
                ui.lamps.withIndex().chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        pair.forEach { (i, lamp) ->
                            LampKey(
                                lamp, i + 1, chosen = targets.any { it.id == lamp.id },
                                onClick = { actions.link(ui.lamps.size == 1, lamp.id) },
                                onEdit = { sheet = Sheet.OfLamp(lamp.id) },
                                Modifier.weight(1f),
                            )
                        }
                    }
                }
                Text(
                    when {
                        !ui.onWifi -> "Connecte le téléphone au Wi-Fi des ampoules."
                        ui.lamps.any { it.link == Link.BadKey } -> "Clé refusée : resynchronise dans les réglages."
                        ui.lamps.none { it.ready } && ui.lamps.all { it.link == Link.Unreachable } ->
                            "Aucune ampoule ne répond. Vérifie qu'elles sont sous tension."
                        ui.lamps.size < 2 -> "Appui long pour renommer ou faire clignoter"
                        ui.linked -> "Reliées : tu règles tout ensemble"
                        else -> "Tu règles « ${targets.first().name} » seule"
                    },
                    Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                    color = if (!ui.onWifi || ui.lamps.any { it.link == Link.BadKey }) Alert else Muted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            val marks = ui.lamps.mapIndexedNotNull { i, lamp ->
                if (!lamp.ready || !lamp.state.on || !lamp.state.colour) null
                else PadMark("${i + 1}", lamp.state.hue, lamp.state.saturation, lamp.state.tint(), targets.any { it.id == lamp.id })
            }
            ColourPad(marks, enabled, { h, s ->
                actions.change { it.copy(on = true, colour = true, hue = h, saturation = s) }
            }, side.fillMaxWidth().weight(1f))

            LazyRow(contentPadding = PaddingValues(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(ui.scenes, key = { it.id }) { scene ->
                    SceneKey(scene, ui.activeScene == scene.id, { actions.play(scene) }, { sheet = Sheet.OfScene(scene) })
                }
                item(key = "+") {
                    Box(
                        Modifier.springy("Créer une ambiance", { sheet = Sheet.OfScene(null) }).size(84.dp).matte(RoundedCornerShape(26.dp), 8.dp),
                        Alignment.Center,
                    ) { Glyph(Icons.Plus) }
                }
            }

            Row(side.fillMaxWidth().height(156.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Capsule(
                    "Luminosité", state.level, Icons.Sun, lerp(Well, tint, 0.45f), tint, enabled,
                    { v -> actions.change { it.copy(on = true, level = v) } }, Modifier.width(82.dp).fillMaxHeight(),
                )
                Column(Modifier.fillMaxHeight(), Arrangement.SpaceEvenly) {
                    QUICK.chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(if (narrow) 5.dp else 10.dp)) {
                            row.forEach { (name, h, s) ->
                                Puck(name, {
                                    actions.change { it.copy(on = true, colour = true, hue = h, saturation = s) }
                                }, if (narrow) 44.dp else 50.dp, enabled = enabled) {
                                    Box(Modifier.size(26.dp).background(Color.hsv(h, s, 1f), CircleShape))
                                }
                            }
                        }
                    }
                }
                Capsule(
                    "Chaleur du blanc", 1f - state.warmth, Icons.Warmth, CoolWhite, WarmWhite, enabled && state.hasWarmth,
                    { v -> actions.change { it.copy(on = true, colour = false, warmth = 1f - v) } },
                    Modifier.width(82.dp).fillMaxHeight(), filled = false,
                )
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
private fun LampKey(lamp: Lamp, number: Int, chosen: Boolean, onClick: () -> Unit, onEdit: () -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(28.dp)
    val lit = lamp.ready && lamp.state.on
    val tint by animateColorAsState(if (lit) lamp.state.tint() else Color(0xFF6A6B72), label = "teinte")
    val status = when {
        lamp.link == Link.BadKey -> "Clé refusée"
        lamp.link == Link.Unreachable -> "Injoignable"
        !lamp.ready -> "Recherche…"
        lit -> "${(lamp.state.level * 100).roundToInt().coerceAtLeast(1)} %"
        else -> "Éteinte"
    }
    Row(
        modifier
            .springy("Ampoule $number, ${lamp.name}, $status", onClick, longLabel = "Renommer ou faire clignoter", onLongClick = onEdit)
            .semantics { selected = chosen }
            .height(78.dp)
            .matte(shape)
            .then(if (lit) Modifier.clip(shape).background(Brush.horizontalGradient(listOf(tint.copy(alpha = 0.30f), Color.Transparent))) else Modifier)
            .then(if (chosen) Modifier.border(2.dp, Ink.copy(alpha = 0.85f), shape) else Modifier)
            .padding(start = 10.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Logo(tint, lit, Modifier.size(46.dp))
        Column(Modifier.padding(start = 8.dp)) {
            Text(
                "$number · ${lamp.name}", maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (lamp.ready) Ink else Muted, style = MaterialTheme.typography.titleMedium,
            )
            Text(status, maxLines = 1, color = Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun SceneKey(scene: Scene, active: Boolean, onPlay: () -> Unit, onEdit: () -> Unit) {
    val shape = RoundedCornerShape(26.dp)
    Column(
        Modifier
            .springy("Ambiance ${scene.name}", onPlay, longLabel = "Modifier l'ambiance", onLongClick = onEdit)
            .size(84.dp)
            .matte(shape, 8.dp)
            .then(if (active) Modifier.border(2.dp, Ink.copy(alpha = 0.85f), shape) else Modifier)
            .padding(horizontal = 6.dp, vertical = 10.dp),
        Arrangement.SpaceBetween, Alignment.CenterHorizontally,
    ) {
        val colours = scene.looks.map { it.tint().dimmed(it.level) }
        Box(
            Modifier.size(36.dp).background(
                if (colours.size > 1) Brush.linearGradient(colours) else Brush.linearGradient(listOf(colours[0], colours[0])),
                CircleShape,
            ),
        )
        Text(scene.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
    }
}

private fun Color.dimmed(level: Float) = lerp(Color.Black, this, 0.45f + 0.55f * level)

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
