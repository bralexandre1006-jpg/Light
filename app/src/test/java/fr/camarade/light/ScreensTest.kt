package fr.camarade.light

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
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

    private val bars = PaddingValues(top = 44.dp, bottom = 22.dp)

    /** Faux habillage de téléphone : heure, caméra percée et barre des gestes par-dessus l'app. */
    @Composable
    private fun Phone(screen: @Composable () -> Unit) {
        screen()
        Text("9:41", Modifier.padding(start = 30.dp, top = 13.dp), style = MaterialTheme.typography.titleSmall)
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(Color.Black, 11.dp.toPx(), Offset(center.x, 22.dp.toPx()))
            drawRoundRect(
                Color.White.copy(alpha = 0.85f), Offset(center.x - 62.dp.toPx(), size.height - 11.dp.toPx()), Size(124.dp.toPx(), 4.dp.toPx()),
                CornerRadius(2.dp.toPx()),
            )
        }
    }

    @Test fun linked() = shot("linked") { Phone { RemoteScreen(ui, none, bars) } }
    @Test fun split() = shot("split") { Phone {
        RemoteScreen(
            ui.copy(linked = false, selected = "Lit", activeScene = "lecture", lamps = listOf(lamps[0], lamp("Lit", LampState(true, false, level = 0.85f, warmth = 0.3f)))),
            none, bars,
        )
    } }
    @Test fun offline() = shot("offline") { Phone {
        RemoteScreen(ui.copy(activeScene = null, lamps = lamps.map { it.copy(link = Link.Unreachable, schema = null) }), none, bars)
    } }
    @Test fun setup() = shot("setup") { SetupScreen(null, false, "Access ID ou Access Secret incorrect.", null, {}) }
    @Test fun splash() = listOf(350f, 800f, 1150f, 1400f, 1600f, 2100f).forEach { t ->
        shot("splash_${t.toInt()}") { Phone { RemoteScreen(ui, none, bars) }; SplashFrame { t } }
    }

    @Test fun whites() = shot("whites") { Phone {
        RemoteScreen(ui.copy(activeScene = null, scenes = ui.scenes.takeLast(3) + Scene("x", "Mon salon", listOf(Look(true, 200f), Look(true, 290f))), lamps = lamps.map { it.copy(state = LampState(true, false, level = 0.6f, warmth = 0.5f)) }), none, bars)
    } }

    @Test
    @Config(qualifiers = "fr-w393dp-h852dp-xhdpi")
    fun compact() = shot("compact") { Phone { RemoteScreen(ui, none, bars) } }

    @Test
    @Config(qualifiers = "fr-w360dp-h640dp-xhdpi", fontScale = 1.3f)
    fun small() = shot("small") { Phone { RemoteScreen(ui, none, bars) } }
}
