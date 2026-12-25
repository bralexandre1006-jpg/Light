package fr.camarade.light

import android.os.Build
import android.os.Bundle
import android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.camarade.light.ui.LightTheme
import fr.camarade.light.ui.RemoteActions
import fr.camarade.light.ui.RemoteScreen
import fr.camarade.light.ui.SetupScreen
import fr.camarade.light.ui.Splash

class MainActivity : ComponentActivity() {
    private val model: LightViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        super.onCreate(savedInstanceState)
        // L'app se dessine derrière la caméra et la barre des gestes, sans voile du système.
        window.isNavigationBarContrastEnforced = false
        if (Build.VERSION.SDK_INT >= 30) {
            window.attributes = window.attributes.apply { layoutInDisplayCutoutMode = LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS }
        }
        setContent {
            LightTheme {
                val ui by model.ui.collectAsStateWithLifecycle()
                LifecycleStartEffect(Unit) {
                    model.onVisible()
                    onStopOrDispose { model.onHidden() }
                }
                var settings by rememberSaveable { mutableStateOf(false) }
                var splash by rememberSaveable { mutableStateOf(true) }
                val actions = remember {
                    RemoteActions(
                        change = model::change,
                        link = model::link,
                        play = model::play,
                        saveScene = model::saveScene,
                        deleteScene = model::deleteScene,
                        rename = model::rename,
                        identify = model::identify,
                        settings = { settings = true },
                    )
                }
                BackHandler(enabled = settings && ui.lamps.isNotEmpty()) { settings = false }

                if (!ui.loading) {
                    Crossfade(settings || ui.lamps.isEmpty(), label = "écran") { setup ->
                        if (setup) {
                            SetupScreen(
                                credentials = ui.credentials,
                                syncing = ui.syncing,
                                error = ui.syncError,
                                onBack = if (ui.lamps.isNotEmpty()) ({ settings = false }) else null,
                                onSync = { model.sync(it) { settings = false } },
                            )
                        } else {
                            RemoteScreen(ui, actions)
                        }
                    }
                }
                if (splash) Splash { splash = false }
            }
        }
    }
}
