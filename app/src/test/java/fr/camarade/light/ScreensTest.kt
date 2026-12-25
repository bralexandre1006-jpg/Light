package fr.camarade.light

import androidx.compose.runtime.Composable
import com.github.takahirom.roborazzi.captureRoboImage
import fr.camarade.light.tuya.Link
import fr.camarade.light.ui.LightTheme
import fr.camarade.light.ui.RemoteActions
import fr.camarade.light.ui.RemoteScreen
import fr.camarade.light.ui.SetupScreen
import fr.camarade.light.ui.SplashFrame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "fr-w412dp-h915dp-xhdpi", application = android.app.Application::class)
class ScreensTest {
    private fun lamp(name: String, state: LampState, link: Link = Link.Connected) =
        Lamp(name, name, link, state, if (link == Link.Connected) Schema.Modern else null)

    private val lamps = listOf(
        lamp("Bureau", LampState(true, true, 228f, 1f, 0.8f)),
        lamp("Lit", LampState(true, true, 335f, 0.8f, 0.45f)),
    )
    private val ui = UiState(false, lamps, scenes = Scene.defaults, activeScene = "film")
    private val none = RemoteActions({}, { _, _ -> }, {}, { _, _, _ -> }, {}, { _, _ -> }, {}, {})

    private fun shot(name: String, content: @Composable () -> Unit) =
        captureRoboImage("build/screens/$name.png") { LightTheme(content) }

    @Test fun linked() = shot("linked") { RemoteScreen(ui, none) }
    @Test fun split() = shot("split") {
        RemoteScreen(
            ui.copy(linked = false, selected = "Lit", activeScene = "lecture", lamps = listOf(lamps[0], lamp("Lit", LampState(true, false, level = 0.85f, warmth = 0.3f)))),
            none,
        )
    }
    @Test fun offline() = shot("offline") {
        RemoteScreen(ui.copy(activeScene = null, lamps = lamps.map { it.copy(link = Link.Unreachable, schema = null) }), none)
    }
    @Test fun setup() = shot("setup") { SetupScreen(null, false, "Access ID ou Access Secret incorrect.", null, {}) }
    @Test fun splash() = listOf(350f, 800f, 1150f, 1400f, 1600f, 2100f).forEach { t ->
        shot("splash_${t.toInt()}") { RemoteScreen(ui, none); SplashFrame { t } }
    }

    @Test
    @Config(qualifiers = "fr-w360dp-h640dp-xhdpi", fontScale = 1.3f)
    fun small() = shot("small") { RemoteScreen(ui, none) }
}
