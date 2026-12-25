package fr.camarade.light.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import fr.camarade.light.LampState
import fr.camarade.light.Look
import fr.camarade.light.R
import fr.camarade.light.hsvToRgb

val Room = Color(0xFF0B0B0C)
val Matte = Color(0xFF1F2024)
val Well = Color(0xFF121316)
val Ink = Color(0xFFF2F2F4)
val Muted = Color(0xFFA2A3AA)
val Alert = Color(0xFFFF7A6B)
val WarmWhite = Color(0xFFFFB56B)
val CoolWhite = Color(0xFFD9E6FF)
val Backdrop = Brush.verticalGradient(0f to Color(0xFF1C1D21), 0.75f to Room)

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
            bodyLarge = style(16, 23),
            bodyMedium = style(14, 20),
            bodySmall = style(13, 17),
            labelLarge = style(16, 20, FontWeight.SemiBold),
        ),
    ) {
        CompositionLocalProvider(LocalContentColor provides Ink) {
            Box(Modifier.fillMaxSize().background(Color.Black)) { content() }
        }
    }
}

private fun tint(colour: Boolean, hue: Float, saturation: Float, warmth: Float): Color =
    if (colour) Color(0xFF000000 or hsvToRgb(hue, saturation, 1f).toLong()) else lerp(WarmWhite, CoolWhite, warmth)

fun LampState.tint() = tint(colour, hue, saturation, warmth)
fun Look.tint() = tint(colour, hue, saturation, warmth)

/** Relief mat des boutons, repris de l'app télécommande. */
fun Modifier.matte(shape: Shape, elevation: Dp = 12.dp): Modifier = this
    .shadow(elevation, shape, ambientColor = Color.Black, spotColor = Color.Black)
    .background(Brush.linearGradient(listOf(Color(0xFF26272B), Color(0xFF17181B))), shape)
    .border(
        1.dp,
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.09f), Color.Transparent, Color.Black.copy(alpha = 0.35f))),
        shape,
    )

/** Bouton allumé : bombé, dans la couleur de l'ampoule, avec son halo. */
fun Modifier.glowing(tint: Color, shape: Shape): Modifier = this
    .drawBehind {
        val radius = size.maxDimension * 0.78f
        drawCircle(
            Brush.radialGradient(0.45f to tint.copy(alpha = 0.42f), 1f to Color.Transparent, center = center, radius = radius),
            radius,
        )
    }
    .clip(shape)
    .drawBehind {
        drawRect(
            Brush.radialGradient(
                0f to lerp(tint, Color.White, 0.42f), 0.55f to tint, 1f to lerp(tint, Color.Black, 0.38f),
                center = Offset(size.width * 0.32f, size.height * 0.22f), radius = size.maxDimension * 0.95f,
            ),
        )
    }
    .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.35f), Color.Transparent)), shape)

/** Creux bordé où vient le doigt. Le contenu se dessine dans [inner]. */
fun Modifier.well(outer: Shape, inner: Shape, rim: Dp = 8.dp): Modifier = this
    .matte(outer)
    .border(rim, Matte, outer)
    .padding(rim)
    .clip(inner)
    .background(Well)
    .border(1.5.dp, Brush.verticalGradient(listOf(Color.Black, Color.Transparent, Color.White.copy(alpha = 0.05f))), inner)

fun Modifier.dots(color: Color = Color.White.copy(alpha = 0.13f)): Modifier = drawWithCache {
    val step = 22.dp.toPx()
    val columns = (size.width / step).toInt().coerceAtLeast(1)
    val rows = (size.height / step).toInt().coerceAtLeast(1)
    val left = (size.width - (columns - 1) * step) / 2
    val top = (size.height - (rows - 1) * step) / 2
    val points = List(columns * rows) { Offset(left + it % columns * step, top + it / columns * step) }
    onDrawWithContent {
        drawContent()
        drawPoints(points, PointMode.Points, color, 2.5.dp.toPx(), StrokeCap.Round)
    }
}
