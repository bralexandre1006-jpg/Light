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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import kotlin.math.hypot
import kotlin.math.pow

const val SPLASH_MS = 2500f
private const val LIT_AT = 1040f
private const val REVEAL_AT = 1780f

private val Off = Color(0xFF4A4B50)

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
    val side = 250.dp.toPx()
    val fade = 1f - seg(t, REVEAL_AT, SPLASH_MS)
    if (t < REVEAL_AT) drawRect(Color.Black)

    val at = Offset(center.x, center.y - (1f - backOut(seg(t, 80f, 700f))) * (center.y + side))
    val glow = when {
        t >= LIT_AT -> 1f
        t in 880f..930f -> 0.6f
        t in 970f..1000f -> 0.35f
        else -> 0f
    }
    if (glow > 0f) {
        val flood = seg(t, 1300f, 1640f).pow(1.6f)
        val full = hypot(size.width, size.height)
        val radius = side * (0.75f + 0.35f * easeOut(seg(t, LIT_AT, 1300f))) + full * 3f * flood
        drawRect(
            Brush.radialGradient(
                0f to Color.White.copy(alpha = (0.60f + 0.40f * flood) * glow * fade),
                (0.4f + 0.3f * flood) to Color(0xFFFFE6BF).copy(alpha = (0.34f + 0.66f * flood) * glow * fade),
                1f to Color.Transparent,
                center = at, radius = radius,
            ),
        )
    }
    val pop = seg(t, LIT_AT, 1280f)
    val bulb = lerp(Off, Color.White, glow)
    val out = 1f - seg(t, 1560f, REVEAL_AT)
    if (out > 0f) {
        // Au cœur de la lumière, le logo passe en ambre pour rester lisible jusqu'au bout.
        val ink = lerp(bulb, Color(0xFFFFA63D), seg(t, 1360f, 1500f))
        drawLogo(ink.copy(alpha = out), side, at, rays = pop, rayScale = 0.75f + 0.25f * backOut(pop))
    }
}
