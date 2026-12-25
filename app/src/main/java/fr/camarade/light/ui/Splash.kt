package fr.camarade.light.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import kotlin.math.hypot
import kotlin.math.pow

const val SPLASH_MS = 2500f
private const val LIT_AT = 1040f
private const val REVEAL_AT = 1780f

private fun seg(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f)
private fun easeOut(x: Float) = 1 - (1 - x).pow(3)
private fun backOut(x: Float) = 1 + 2.6f * (x - 1).pow(3) + 1.6f * (x - 1).pow(2)

/** L'ampoule tombe éteinte, grésille, s'allume, puis sa lumière remplit l'écran et dévoile l'app. */
@Composable
fun Splash(onDone: () -> Unit) {
    val time = remember { Animatable(0f) }
    val view = LocalView.current
    LaunchedEffect(Unit) {
        var buzzed = false
        time.animateTo(SPLASH_MS, tween(SPLASH_MS.toInt(), easing = LinearEasing)) {
            if (!buzzed && value >= LIT_AT) {
                buzzed = true
                view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
            }
        }
        onDone()
    }
    // Tant que l'app est cachée, les appuis ne doivent pas l'atteindre.
    Box(Modifier.pointerInput(Unit) { detectTapGestures { } }) { SplashFrame { time.value } }
}

@Composable
fun SplashFrame(time: () -> Float) = Canvas(Modifier.fillMaxSize()) {
    val t = time()
    if (t < REVEAL_AT) drawRect(Room)

    val side = 230.dp.toPx()
    val at = Offset(center.x, center.y - (1f - backOut(seg(t, 80f, 700f))) * (center.y + side))
    val power = when {
        t >= LIT_AT -> 1f
        t in 880f..930f -> 0.55f
        t in 970f..1000f -> 0.30f
        else -> 0f
    }
    val flood = seg(t, 1360f, 1720f).pow(2.2f)
    if (t < REVEAL_AT) {
        drawGlow(WarmWhite, 0.55f * power, at, side * (1.1f + 0.5f * easeOut(seg(t, LIT_AT, 1300f))))
        val pop = seg(t, LIT_AT, 1280f)
        drawBulb(WarmWhite, power, side, at, rayScale = 0.75f + 0.25f * backOut(pop))
        if (flood > 0f) {
            // Le cœur blanc grandit derrière un front ambré : jamais de gris entre le noir et la lumière.
            val radius = side * 0.55f + hypot(size.width, size.height) * 1.6f * flood
            drawCircle(
                Brush.radialGradient(
                    0f to Color.White, 0.30f to Color(0xFFFFFAF3), 0.46f to Color(0xFFFFEBD0).copy(alpha = 0.95f),
                    0.60f to Color(0xFFFFD7A6).copy(alpha = 0.74f), 0.74f to WarmWhite.copy(alpha = 0.42f),
                    0.88f to WarmWhite.copy(alpha = 0.13f), 1f to WarmWhite.copy(alpha = 0f), center = at, radius = radius,
                ),
                radius, at, alpha = seg(t, 1360f, 1520f),
            )
        }
    } else {
        // Lumière additive : l'app apparaît comme après un éblouissement, sans voile laiteux.
        val rest = (1f - seg(t, REVEAL_AT, SPLASH_MS)).pow(2.4f)
        drawRect(Color(rest, rest * (0.80f + 0.16f * rest), rest * (0.55f + 0.35f * rest)), blendMode = BlendMode.Plus)
    }
}
