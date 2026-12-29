package fr.camarade.light.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fr.camarade.light.Lamp
import fr.camarade.light.LampState
import fr.camarade.light.Scene
import fr.camarade.light.UiState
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

private val COLOURS = listOf(
    Triple("Rouge", 0f, 1f), Triple("Orange", 26f, 1f), Triple("Vert", 130f, 1f), Triple("Turquoise", 178f, 1f),
    Triple("Bleu", 225f, 1f), Triple("Violet", 272f, 1f), Triple("Rose", 325f, 0.85f),
)
private val WHITES = listOf("Bougie" to 0f, "Chaud" to 0.25f, "Neutre" to 0.5f, "Jour" to 0.75f, "Froid" to 1f)

/** En dessous de cette hauteur (écran partagé, paysage), l'écran défile au lieu de s'écraser. */
private val MIN_HEIGHT = 540.dp

@Composable
fun RemoteScreen(ui: UiState, actions: RemoteActions, insets: PaddingValues = WindowInsets.safeDrawing.asPaddingValues()) {
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    val targets = ui.targets
    val ready = targets.filter { it.ready }
    val lead = ready.firstOrNull { it.state.on } ?: ready.firstOrNull() ?: targets.firstOrNull() ?: return
    val state = lead.state
    val enabled = ready.isNotEmpty()
    val on = ready.any { it.state.on }
    val tint by animateColorAsState(state.tint(), tween(200), label = "teinte")
    val glows = rememberGlows(ui.lamps)
    val top = insets.calculateTopPadding()

    BoxWithConstraints(Modifier.fillMaxSize().grain()) {
        val tall = maxOf(maxHeight, MIN_HEIGHT)
        val room = tall - top - insets.calculateBottomPadding()
        val inner = minOf(maxWidth, 480.dp) - 40.dp
        val disc = minOf(room * 0.30f, inner - 104.dp, 264.dp)
        // Le défilement couperait la lumière sous la barre d'état : il n'existe que s'il est indispensable.
        val scroll = if (maxHeight < MIN_HEIGHT) Modifier.verticalScroll(rememberScrollState()) else Modifier
        Column(Modifier.fillMaxWidth().then(scroll).height(tall)) {
            Box(Modifier.fillMaxWidth().weight(1f)) {
                Lamps(ui, glows, actions, { sheet = Sheet.OfLamp(it) }, top, Modifier.fillMaxSize())
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = top + 6.dp), Arrangement.SpaceBetween) {
                    Puck("Réglages Tuya", actions.settings, 52.dp) { Glyph(Icons.Settings, size = 22.dp) }
                    Puck(
                        if (on) "Éteindre" else "Allumer", { actions.change { it.copy(on = !on) } }, 52.dp,
                        enabled = enabled, glow = if (on) tint else null,
                    ) { Glyph(Icons.Power, if (on) inkOn(tint) else Ink, 24.dp) }
                }
            }
            Column(
                Modifier.fillMaxWidth().litPanel(glows).padding(top = 22.dp, bottom = insets.calculateBottomPadding() + 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(Modifier.width(inner).height(disc), Arrangement.SpaceBetween) {
                    Box(Modifier.size(disc)) {
                        Crossfade(state.colour, label = "disque") { colour ->
                            if (colour) ColourDisc(
                                ui.lamps.mapNotNull { lamp ->
                                    if (!lamp.ready || !lamp.state.on || !lamp.state.colour) null
                                    else DiscMark(lamp.state.hue, lamp.state.saturation, lamp.state.tint(), targets.any { it.id == lamp.id })
                                },
                                enabled, { h, s -> actions.change { it.copy(on = true, colour = true, hue = h, saturation = s) } }, Modifier.size(disc),
                            ) else WhiteDisc(
                                state.warmth, enabled && state.hasWarmth,
                                { v -> actions.change { it.copy(on = true, colour = false, warmth = v) } }, Modifier.size(disc),
                            )
                        }
                        ModeButton(
                            state.colour, enabled, { actions.change { it.copy(on = true, colour = !state.colour) } },
                            Modifier.align(Alignment.BottomStart).offset((-6).dp, 6.dp),
                        )
                    }
                    LevelBar(
                        state.level, tint, on, enabled, { v -> actions.change { it.copy(on = true, level = v) } },
                        Modifier.width(80.dp).fillMaxHeight(),
                    )
                }
                Crossfade(state.colour, Modifier.padding(top = 20.dp, bottom = 18.dp), label = "nuancier") { colour ->
                    Shades(
                        if (colour) COLOURS.map { (name, h, s) ->
                            val picked = state.on && abs(state.hue - h) < 2f && abs(state.saturation - s) < 0.02f
                            Shade(name, shown(h, s), picked) { actions.change { it.copy(on = true, colour = true, hue = h, saturation = s) } }
                        } else WHITES.map { (name, w) ->
                            Shade(name, white(w), state.on && abs(state.warmth - w) < 0.02f) {
                                actions.change { it.copy(on = true, colour = false, warmth = w) }
                            }
                        },
                        enabled && (colour || state.hasWarmth), Modifier.width(inner).height(48.dp),
                    )
                }
                val card = (room * 0.115f).coerceIn(74.dp, 104.dp)
                LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(ui.scenes, key = { it.id }) { scene ->
                        SceneCard(scene, ui.activeScene == scene.id, card, { actions.play(scene) }, { sheet = Sheet.OfScene(scene) })
                    }
                    item(key = "+") {
                        Box(
                            Modifier.springy("Créer une ambiance", { sheet = Sheet.OfScene(null) }).size(66.dp, card).glass(SceneShape),
                            Alignment.Center,
                        ) { Glyph(Icons.Plus) }
                    }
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

/** Panneau de verre qui descend jusqu'au bord de l'écran ; son arête reflète chaque ampoule. */
private fun Modifier.litPanel(glows: List<Glow>): Modifier {
    val shape = RoundedCornerShape(topStart = 38.dp, topEnd = 38.dp)
    return this
        .clip(shape)
        .background(Color(0xFF121215))
        .drawBehind {
            glows.forEachIndexed { i, g ->
                drawGlow(g.tint, 0.10f * g.power, Offset(size.width * (i + 0.5f) / glows.size, -24.dp.toPx()), size.width * 0.58f)
            }
        }
        .drawWithContent {
            drawContent()
            val edge = Path().apply {
                addRoundRect(RoundRect(Rect(0f, 0f, size.width, size.height + 60.dp.toPx()), CornerRadius(38.dp.toPx())))
            }
            drawPath(edge, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.24f), Color.Transparent), 0f, 60.dp.toPx()), style = Stroke(2.dp.toPx()))
            glows.forEachIndexed { i, g ->
                val at = Offset(size.width * (i + 0.5f) / glows.size, 0f)
                drawPath(
                    edge,
                    Brush.radialGradient(listOf(lerp(g.tint, Color.White, 0.55f).copy(alpha = 0.45f * g.power), Color.Transparent), at, size.width * 0.30f),
                    style = Stroke(3.dp.toPx()),
                )
            }
        }
}

private val SceneShape = RoundedCornerShape(26.dp)

@Composable
private fun SceneCard(scene: Scene, active: Boolean, height: Dp, onPlay: () -> Unit, onEdit: () -> Unit) {
    val lift by animateFloatAsState(if (active) 1f else 0f, tween(250), label = "ambiance")
    Box(
        Modifier
            .springy("Ambiance ${scene.name}", onPlay, longLabel = "Modifier l'ambiance", onLongClick = onEdit)
            .semantics { selected = active }
            .size(maxOf(height * 1.22f, 110.dp), height)
            .clip(SceneShape)
            .drawWithCache {
                val edge = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.42f), Color.White.copy(alpha = 0.06f)))
                onDrawWithContent {
                    drawScenery(scene)
                    drawContent()
                    val round = CornerRadius(26.dp.toPx())
                    drawRoundRect(edge, cornerRadius = round, style = Stroke(2.dp.toPx()))
                    if (lift > 0f) drawRoundRect(Color.White.copy(alpha = lift), cornerRadius = round, style = Stroke(5.dp.toPx()))
                }
            },
        Alignment.BottomStart,
    ) {
        Text(
            scene.name, Modifier.padding(start = 13.dp, end = 10.dp, bottom = 9.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = Color.White, style = MaterialTheme.typography.titleSmall,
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
            lamp.trouble?.let {
                Text("Dernière coupure : $it", color = Muted, style = MaterialTheme.typography.bodyMedium)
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
