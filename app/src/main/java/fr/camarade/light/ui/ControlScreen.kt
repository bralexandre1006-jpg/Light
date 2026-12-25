package fr.camarade.light.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.camarade.light.Lamp
import fr.camarade.light.LampState
import kotlin.math.abs
import kotlin.math.roundToInt

private class Preset(val label: String, val hue: Float, val saturation: Float)

private val PRESETS = listOf(
    Preset("Rouge", 0f, 1f),
    Preset("Orange", 28f, 1f),
    Preset("Vert", 130f, 1f),
    Preset("Turquoise", 175f, 0.9f),
    Preset("Bleu", 228f, 1f),
    Preset("Violet", 275f, 0.9f),
)

@Composable
fun ControlScreen(title: String, lamps: List<Lamp>, onBack: () -> Unit, onChange: ((LampState) -> LampState) -> Unit) {
    val ready = lamps.filter { it.ready }
    val lead = ready.firstOrNull { it.state.on } ?: ready.firstOrNull() ?: lamps.firstOrNull() ?: return
    val state = lead.state
    val enabled = ready.isNotEmpty()
    val on = ready.any { it.state.on }
    val tint = state.tint()
    val glow by animateColorAsState(tint, tween(150), label = "lueur")
    val power by animateFloatAsState(if (on) 0.35f + 0.55f * state.level else 0f, tween(350), label = "puissance")

    Column(
        Modifier
            .fillMaxSize()
            .beam({ glow }, { power }, source = 14f)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBox("Retour", onBack, background = Room.copy(alpha = 0.55f)) { drawBack(Ink) }
            Spacer(Modifier.weight(1f))
            PowerButton(on, enabled, Ink, title, { onChange { it.copy(on = !on) } })
        }
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth()) {
            Text(
                title, Modifier.padding(top = 20.dp), maxLines = 2, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.displaySmall,
            )
            Text(
                when {
                    !enabled -> "Connexion perdue, nouvel essai en cours…"
                    lamps.size > 1 -> "${ready.size} ampoule${if (ready.size > 1) "s" else ""} réglée${if (ready.size > 1) "s" else ""} ensemble"
                    !on -> "Éteinte"
                    else -> "Allumée"
                },
                Modifier.padding(top = 2.dp, bottom = 20.dp),
                color = if (enabled) Ink.copy(alpha = 0.8f) else Alert,
                style = MaterialTheme.typography.bodyLarge,
            )
            Segment(listOf("Couleur", "Blanc"), if (state.colour) 0 else 1, enabled, { i ->
                onChange { it.copy(on = true, colour = i == 0) }
            })
            Spacer(Modifier.height(24.dp))
            if (state.colour) {
                ColourWheel(
                    state.hue, state.saturation, tint, enabled,
                    { h, s -> onChange { it.copy(on = true, colour = true, hue = h, saturation = s) } },
                    Modifier.widthIn(max = 300.dp).fillMaxWidth().align(Alignment.CenterHorizontally),
                )
                Row(Modifier.fillMaxWidth().padding(top = 20.dp), Arrangement.SpaceBetween) {
                    PRESETS.forEach { p ->
                        Swatch(
                            Color.hsv(p.hue, p.saturation, 1f), p.label,
                            selected = abs(state.hue - p.hue) < 2f && abs(state.saturation - p.saturation) < 0.02f,
                            enabled = enabled,
                            onClick = { onChange { it.copy(on = true, colour = true, hue = p.hue, saturation = p.saturation) } },
                        )
                    }
                }
            } else if (state.hasWarmth) {
                SliderTitle("Température", if (state.warmth < 0.34f) "Chaud" else if (state.warmth < 0.67f) "Neutre" else "Froid")
                BeamSlider(
                    "Température du blanc", state.warmth, Brush.horizontalGradient(listOf(WarmWhite, CoolWhite)), enabled,
                    { v -> onChange { it.copy(on = true, colour = false, warmth = v) } },
                )
            }
            Spacer(Modifier.height(20.dp))
            SliderTitle("Luminosité", "${(state.level * 100).roundToInt().coerceAtLeast(1)} %")
            BeamSlider(
                "Luminosité", state.level, Brush.horizontalGradient(listOf(lerp(Room, tint, 0.18f), tint)), enabled,
                { v -> onChange { it.copy(on = true, level = v) } },
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SliderTitle(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
        Text(value, color = Ink.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyLarge)
    }
}
