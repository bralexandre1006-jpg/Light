package fr.camarade.light

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.camarade.light.ui.ControlScreen
import fr.camarade.light.ui.HomeScreen
import fr.camarade.light.ui.LightTheme
import fr.camarade.light.ui.SetupScreen

private const val ALL = "*"
private const val SETUP = "setup"

class MainActivity : ComponentActivity() {
    private val model: LightViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        super.onCreate(savedInstanceState)
        setContent {
            LightTheme {
                val ui by model.ui.collectAsStateWithLifecycle()
                LifecycleStartEffect(Unit) {
                    model.onVisible()
                    onStopOrDispose { model.onHidden() }
                }
                var open by rememberSaveable { mutableStateOf<String?>(null) }
                val target = when {
                    ui.loading -> null
                    ui.lamps.isEmpty() -> SETUP
                    else -> open
                }
                BackHandler(enabled = open != null && ui.lamps.isNotEmpty()) { open = null }

                AnimatedContent(target, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "écran") { screen ->
                    when (screen) {
                        null -> HomeScreen(
                            ui = ui,
                            onOpen = { open = it.id },
                            onOpenAll = { open = ALL },
                            onSettings = { open = SETUP },
                            onPower = { ids, on -> model.change(ids) { it.copy(on = on) } },
                        )
                        SETUP -> SetupScreen(
                            credentials = ui.credentials,
                            syncing = ui.syncing,
                            error = ui.syncError,
                            onBack = if (ui.lamps.isNotEmpty()) ({ open = null }) else null,
                            onSync = { model.sync(it) { open = null } },
                        )
                        else -> {
                            val lamps = if (screen == ALL) ui.lamps else ui.lamps.filter { it.id == screen }
                            ControlScreen(
                                title = if (screen == ALL) "Toutes" else lamps.firstOrNull()?.name.orEmpty(),
                                lamps = lamps,
                                onBack = { open = null },
                                onChange = { change -> model.change(lamps.map { it.id }, change) },
                            )
                        }
                    }
                }
            }
        }
    }
}
