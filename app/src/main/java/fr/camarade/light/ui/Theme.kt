package fr.camarade.light.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import fr.camarade.light.LampState
import fr.camarade.light.R
import fr.camarade.light.hsvToRgb

val Room = Color(0xFF0E0F13)
val Wall = Color(0xFF1A1C22)
val Ink = Color(0xFFF1F0EC)
val Muted = Color(0xFFA5A6AD)
val Alert = Color(0xFFFF8A75)
val WarmWhite = Color(0xFFFFB56B)
val CoolWhite = Color(0xFFD9E6FF)

private val Bricolage = FontFamily(
    Font(R.font.bricolage_regular, FontWeight.Normal),
    Font(R.font.bricolage_semibold, FontWeight.SemiBold),
)

private fun style(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Bricolage, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight)

@Composable
fun LightTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = WarmWhite, onPrimary = Room, background = Room, surface = Room, onSurface = Ink,
            surfaceVariant = Wall, onSurfaceVariant = Muted, outline = Color(0xFF5B5D66), error = Alert,
        ),
        typography = Typography(
            displaySmall = style(38, 42, FontWeight.SemiBold),
            titleMedium = style(18, 22, FontWeight.SemiBold),
            bodyLarge = style(16, 23),
            bodyMedium = style(14, 20),
            bodySmall = style(13, 18),
            labelLarge = style(16, 20, FontWeight.SemiBold),
        ),
    ) {
        CompositionLocalProvider(LocalContentColor provides Ink) {
            Box(Modifier.fillMaxSize().background(Room)) { content() }
        }
    }
}

fun LampState.tint(): Color =
    if (colour) Color(0xFF000000 or hsvToRgb(hue, saturation, 1f).toLong()) else lerp(WarmWhite, CoolWhite, warmth)

/** Faisceau d'un spot GU10 sur un mur : part du haut, au centre. [power] entre 0 et 1. */
fun Modifier.beam(tint: () -> Color, power: () -> Float, source: Float = 0f): Modifier = drawBehind {
    val strength = power()
    if (strength > 0.01f) drawBeam(tint(), strength, source)
}

private fun DrawScope.drawBeam(tint: Color, strength: Float, source: Float) {
    val top = source * density
    val layers = 20
    for (i in 0 until layers) {
        val spread = 0.17f + 0.020f * i
        val reach = top + (size.height - top) * (0.78f + 0.016f * i)
        val path = Path().apply {
            moveTo(size.width / 2, top - size.height * 0.10f)
            quadraticTo(size.width * (0.5f - spread * 0.55f), top + reach * 0.12f, size.width * (0.5f - spread), reach)
            lineTo(size.width * (0.5f + spread), reach)
            quadraticTo(size.width * (0.5f + spread * 0.55f), top + reach * 0.12f, size.width / 2, top - size.height * 0.10f)
            close()
        }
        drawPath(
            path,
            Brush.verticalGradient(
                0f to tint.copy(alpha = 0.10f * strength),
                0.45f to tint.copy(alpha = 0.038f * strength),
                1f to Color.Transparent,
                startY = top, endY = reach,
            ),
        )
    }
    val glow = size.width * 0.42f
    drawRect(
        Brush.radialGradient(
            0f to lerp(tint, Color.White, 0.55f).copy(alpha = 0.9f * strength),
            0.25f to tint.copy(alpha = 0.45f * strength),
            1f to Color.Transparent,
            center = Offset(size.width / 2, top), radius = glow,
        ),
        size = Size(size.width, top + glow),
    )
}
