package fr.camarade.light.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import fr.camarade.light.LampState
import fr.camarade.light.Look
import fr.camarade.light.R

val Room = Color(0xFF08080A)
val Matte = Color(0xFF1A1A1E)
val Ink = Color(0xFFF2F2F4)
val Muted = Color(0xFFA2A3AA)
val Alert = Color(0xFFFF7A6B)
val WarmWhite = Color(0xFFFFB56B)
val CoolWhite = Color(0xFFD9E6FF)

private val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

private fun style(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Inter, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight)

@Composable
fun LightTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Ink, onPrimary = Room, background = Room, surface = Room, onSurface = Ink,
            surfaceVariant = Matte, onSurfaceVariant = Muted, outline = Color(0xFF5A5B60), error = Alert,
        ),
        typography = Typography(
            displaySmall = style(32, 37, FontWeight.Bold).copy(letterSpacing = (-0.03).em),
            titleLarge = style(22, 27, FontWeight.Bold).copy(letterSpacing = (-0.02).em),
            titleMedium = style(16, 20, FontWeight.SemiBold),
            titleSmall = style(14, 18, FontWeight.SemiBold),
            bodyLarge = style(16, 23),
            bodyMedium = style(14, 20),
            bodySmall = style(13, 17),
            labelSmall = style(12, 14, FontWeight.Bold),
            labelLarge = style(16, 20, FontWeight.SemiBold),
        ),
    ) {
        CompositionLocalProvider(LocalContentColor provides Ink) {
            Box(Modifier.fillMaxSize().background(Room)) { content() }
        }
    }
}

// Teintes d'affichage : les primaires RGB pures sont criardes à l'écran, l'ampoule reçoit toujours la vraie valeur.
private val PALETTE = listOf(
    0f to Color(0xFFFF3B47), 28f to Color(0xFFFF8630), 55f to Color(0xFFFFCB45), 120f to Color(0xFF3FDD78),
    178f to Color(0xFF38D6E0), 225f to Color(0xFF4470FF), 270f to Color(0xFF9859FF), 322f to Color(0xFFFF55B5),
    360f to Color(0xFFFF3B47),
)

fun shown(hue: Float, saturation: Float = 1f): Color {
    val h = hue.coerceIn(0f, 360f)
    val next = PALETTE.indexOfFirst { it.first >= h }.coerceAtLeast(1)
    val (from, a) = PALETTE[next - 1]
    val (to, b) = PALETTE[next]
    return lerp(Color(0xFFFFF6EE), lerp(a, b, (h - from) / (to - from)), saturation)
}

/** Du blanc chaud au blanc froid, en passant par un vrai blanc plutôt que par un beige rosé. */
fun white(warmth: Float): Color {
    val middle = Color(0xFFFFF1DC)
    return if (warmth < 0.5f) lerp(WarmWhite, middle, warmth * 2) else lerp(middle, CoolWhite, warmth * 2 - 1)
}

private fun tint(colour: Boolean, hue: Float, saturation: Float, warmth: Float): Color =
    if (colour) shown(hue, saturation) else white(warmth)

fun LampState.tint() = tint(colour, hue, saturation, warmth)
fun Look.tint() = tint(colour, hue, saturation, warmth)

/** Teinte mate : les couleurs pâles gagnent en densité, sans éclat ni gris. */
fun matte(tint: Color): Color {
    val rich = Color(tint.red * tint.red, tint.green * tint.green, tint.blue * tint.blue)
    val pale = tint.luminance()
    return lerp(lerp(tint, rich, 0.75f * pale), Color.Black, 0.06f * pale)
}

/** Halo qui s'éteint en douceur, sans bord visible. */
fun DrawScope.drawGlow(tint: Color, strength: Float, at: Offset, radius: Float) {
    if (strength <= 0f || radius <= 0f) return
    drawCircle(
        Brush.radialGradient(
            0f to tint.copy(alpha = strength), 0.2f to tint.copy(alpha = strength * 0.74f),
            0.4f to tint.copy(alpha = strength * 0.40f), 0.6f to tint.copy(alpha = strength * 0.16f),
            0.8f to tint.copy(alpha = strength * 0.04f), 1f to tint.copy(alpha = 0f),
            center = at, radius = radius,
        ),
        radius, at,
    )
}

/** Verre sombre : un voile clair et une arête qui accroche la lumière. */
fun Modifier.glass(shape: Shape, tint: Color = Color.White): Modifier = this
    .clip(shape)
    .background(Brush.verticalGradient(listOf(tint.copy(alpha = 0.13f), tint.copy(alpha = 0.06f))))
    .border(
        1.dp,
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.03f), Color.White.copy(alpha = 0.08f))),
        shape,
    )

/** Bouton actif, mat, dans la couleur de l'ampoule. */
fun Modifier.glowing(tint: Color, shape: Shape): Modifier = this
    .clip(shape)
    .background(Brush.verticalGradient(listOf(lerp(matte(tint), Color.White, 0.08f), lerp(matte(tint), Color.Black, 0.16f))))
    .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.28f), Color.Transparent)), shape)
