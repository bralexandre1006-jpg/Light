package fr.camarade.light.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.camarade.light.Lamp
import fr.camarade.light.UiState
import fr.camarade.light.tuya.Link
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    ui: UiState,
    onOpen: (Lamp) -> Unit,
    onOpenAll: () -> Unit,
    onSettings: () -> Unit,
    onPower: (ids: List<String>, on: Boolean) -> Unit,
) {
    if (ui.loading) return
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val direction = LocalLayoutDirection.current
    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp + insets.calculateStartPadding(direction),
            end = 16.dp + insets.calculateEndPadding(direction),
            top = 8.dp + insets.calculateTopPadding(),
            bottom = 24.dp + insets.calculateBottomPadding(),
        ),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header", span = { GridItemSpan(maxLineSpan) }) { Header(ui, onSettings) }
        if (ui.lamps.size > 1) {
            item(key = "all", span = { GridItemSpan(maxLineSpan) }) { AllRow(ui.lamps, onOpenAll, onPower) }
        }
        items(ui.lamps, key = { it.id }) { lamp ->
            LampTile(lamp, { onOpen(lamp) }, { onPower(listOf(lamp.id), !lamp.state.on) })
        }
    }
}

@Composable
private fun Header(ui: UiState, onSettings: () -> Unit) {
    val lit = ui.lamps.count { it.ready && it.state.on }
    val ready = ui.lamps.count { it.ready }
    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        IconBox("Réglages Tuya", onSettings, Modifier.align(Alignment.End)) { drawSettings(Ink) }
        Text(
            when {
                ready == 0 -> "Ampoules"
                lit == 0 -> "Tout est éteint"
                lit == 1 -> "1 allumée"
                else -> "$lit allumées"
            },
            Modifier.padding(start = 4.dp),
            style = MaterialTheme.typography.displaySmall,
        )
        val notice = when {
            !ui.onWifi -> "Connecte le téléphone au Wi-Fi des ampoules."
            ui.lamps.any { it.link == Link.BadKey } -> "Une ampoule a changé de clé : resynchronise dans les réglages."
            else -> null
        }
        if (notice != null) {
            Text(notice, Modifier.padding(start = 4.dp, top = 6.dp), color = Alert, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun AllRow(lamps: List<Lamp>, onOpen: () -> Unit, onPower: (List<String>, Boolean) -> Unit) {
    val ready = lamps.filter { it.ready }
    val anyOn = ready.any { it.state.on }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Wall)
            .clickable(enabled = ready.isNotEmpty(), onClickLabel = "Régler toutes les ampoules", onClick = onOpen)
            .padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Toutes", style = MaterialTheme.typography.titleMedium)
            Text(
                "${ready.size} sur ${lamps.size} joignables",
                color = Muted, style = MaterialTheme.typography.bodySmall,
            )
        }
        PowerButton(anyOn, ready.isNotEmpty(), Ink, "toutes les ampoules", { onPower(ready.map { it.id }, !anyOn) })
    }
}

@Composable
private fun LampTile(lamp: Lamp, onOpen: () -> Unit, onPower: () -> Unit) {
    val state = lamp.state
    val tint by animateColorAsState(state.tint(), tween(250), label = "teinte")
    val power by animateFloatAsState(
        if (lamp.ready && state.on) 0.4f + 0.6f * state.level else 0f, tween(350), label = "puissance",
    )
    Column(
        Modifier
            .fillMaxWidth()
            .height(212.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Wall)
            .beam({ tint }, { power })
            .clickable(enabled = lamp.ready, onClickLabel = "Régler ${lamp.name}", onClick = onOpen)
            .padding(12.dp),
    ) {
        Spacer(Modifier.weight(1f))
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f).padding(start = 4.dp, bottom = 3.dp, end = 6.dp)) {
                Text(
                    lamp.name, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    color = if (lamp.ready) Ink else Muted, style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    when {
                        lamp.link == Link.BadKey -> "Clé refusée"
                        lamp.link == Link.Unreachable -> "Injoignable"
                        !lamp.ready -> "Recherche…"
                        state.on -> "${(state.level * 100).roundToInt().coerceAtLeast(1)} %"
                        else -> "Éteinte"
                    },
                    color = if (lamp.ready && state.on) Ink else Muted, style = MaterialTheme.typography.bodySmall,
                )
            }
            PowerButton(state.on, lamp.ready, tint, lamp.name, onPower)
        }
    }
}
