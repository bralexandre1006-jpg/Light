package fr.camarade.light

import androidx.compose.runtime.Composable
import com.github.takahirom.roborazzi.captureRoboImage
import fr.camarade.light.tuya.Link
import fr.camarade.light.ui.ControlScreen
import fr.camarade.light.ui.HomeScreen
import fr.camarade.light.ui.LightTheme
import fr.camarade.light.ui.SetupScreen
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
        lamp("Bureau", LampState(true, true, 228f, 1f, 0.9f)),
        lamp("Lit", LampState(true, false, level = 0.45f, warmth = 0.1f)),
        lamp("Plafonnier du salon", LampState(true, true, 350f, 0.9f, 0.7f)),
        lamp("Entrée", LampState(false)),
        lamp("Couloir", LampState(), Link.Unreachable),
    )

    private fun shot(name: String, content: @Composable () -> Unit) =
        captureRoboImage("build/screens/$name.png") { LightTheme(content) }

    @Test fun home() = shot("home") { HomeScreen(UiState(false, lamps), {}, {}, {}, { _, _ -> }) }
    @Test fun colour() = shot("colour") { ControlScreen("Bureau", lamps.take(1), {}, {}) }
    @Test fun white() = shot("white") { ControlScreen("Lit", lamps.drop(1).take(1), {}, {}) }
    @Test fun setup() = shot("setup") { SetupScreen(null, false, "Access ID ou Access Secret incorrect.", null, {}) }

    @Test
    @Config(qualifiers = "fr-w360dp-h640dp-xhdpi", fontScale = 1.3f)
    fun small() = shot("small") { ControlScreen("Toutes", lamps, {}, {}) }
}
