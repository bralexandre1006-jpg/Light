package fr.camarade.light.ui

import android.graphics.BlurMaskFilter
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import kotlin.random.Random

/** Hauteur totale de l'ampoule, culot compris, et position du verre, en unités du dessin. */
const val OPAL_HEIGHT = 122f
private const val SOCKET = 32f

private val glassShape: Path by lazy {
    Path().apply {
        moveTo(-11.5f, 0f)
        cubicTo(-12f, 15f, -39f, 21f, -39f, 52f)
        cubicTo(-39f, 73.500f, -21.500f, 90f, 0f, 90f)
        cubicTo(21.500f, 90f, 39f, 73.500f, 39f, 52f)
        cubicTo(39f, 21f, 12f, 15f, 11.5f, 0f)
        close()
    }
}

private fun blurred(radius: Float) = Paint().apply {
    asFrameworkPaint().maskFilter = BlurMaskFilter(radius, BlurMaskFilter.Blur.NORMAL)
}

private val halo = blurred(22f)
private val bloom = blurred(7f)
private val sheen = blurred(4f)

/** Ampoule opaline suspendue : [top] est le point d'attache du câble, [degrees] son balancement. */
fun DrawScope.drawOpal(tint: Color, power: Float, top: Offset, height: Float, degrees: Float) {
    val unit = height / OPAL_HEIGHT
    withTransform({
        rotate(degrees, top)
        translate(top.x, top.y + SOCKET * unit)
        scale(unit, unit, Offset.Zero)
    }) {
        if (power > 0f) drawIntoCanvas { canvas ->
            halo.color = tint.copy(alpha = 0.34f * power)
            canvas.drawPath(glassShape, halo)
            bloom.color = tint.copy(alpha = 0.30f * power)
            canvas.drawPath(glassShape, bloom)
        }
        drawGlass(tint, power)
        drawSocket(tint, power)
    }
}

private fun DrawScope.drawGlass(tint: Color, power: Float) {
    drawPath(
        glassShape,
        Brush.radialGradient(
            0f to Color(0xFF3B3C44), 0.55f to Color(0xFF26272D), 1f to Color(0xFF131417),
            center = Offset(-14f, 34f), radius = 72f,
        ),
    )
    if (power > 0f) {
        // Les teintes pâles sont densifiées plutôt que grisées : le verre n'éblouit pas mais paraît allumé.
        val rich = Color(tint.red * tint.red, tint.green * tint.green, tint.blue * tint.blue)
        val pale = tint.luminance()
        val body = lerp(lerp(tint, rich, 0.75f * pale), Color.Black, 0.06f * pale + 0.18f * (1f - power.coerceAtMost(1f)))
        drawPath(
            glassShape,
            Brush.radialGradient(
                0f to lerp(body, Color.White, 0.36f), 0.38f to lerp(body, Color.White, 0.15f), 0.70f to body,
                1f to lerp(lerp(body, rich, 0.4f), Color.Black, 0.24f), center = Offset(0f, 50f), radius = 50f,
            ),
            alpha = (power * 3f).coerceAtMost(1f),
        )
    }
    clipPath(glassShape) {
        // Le verre s'assombrit au col, puis accroche deux reflets.
        drawRect(
            Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f - 0.30f * power.coerceAtMost(1f)), Color.Transparent), 0f, 16f),
            Offset(-40f, 0f), Size(80f, 24f),
        )
        drawIntoCanvas { canvas ->
            sheen.color = Color.White.copy(alpha = if (power > 0f) 0.36f else 0.20f)
            canvas.save()
            canvas.translate(-21f, 38f)
            canvas.rotate(28f)
            canvas.drawOval(-4.5f, -13f, 4.5f, 13f, sheen)
            canvas.restore()
            sheen.color = Color.White.copy(alpha = if (power > 0f) 0.16f else 0.09f)
            canvas.drawOval(6f, 78f, 26f, 85f, sheen)
        }
    }
    drawPath(
        glassShape,
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.30f)), 0f, 90f,
        ),
        style = Stroke(0.7f),
    )
}

private fun DrawScope.drawSocket(tint: Color, power: Float) {
    val metal = Brush.horizontalGradient(
        0f to Color(0xFF0C0C0E), 0.22f to Color(0xFF5C5D65), 0.34f to Color(0xFF2B2C31),
        0.72f to Color(0xFF141518), 0.90f to Color(0xFF3A3B41), 1f to Color(0xFF0C0C0E), startX = -13f, endX = 13f,
    )
    drawRoundRect(metal, Offset(-4f, -SOCKET), Size(8f, 8f), CornerRadius(3f))
    drawRoundRect(metal, Offset(-12f, -27f), Size(24f, 26f), CornerRadius(5f))
    if (power > 0f) drawRect(
        Brush.verticalGradient(listOf(Color.Transparent, tint.copy(alpha = 0.42f * power)), -18f, -3f),
        Offset(-12f, -18f), Size(24f, 15f),
    )
    drawRoundRect(metal, Offset(-13.500f, -4f), Size(27f, 6f), CornerRadius(2.500f))
    if (power > 0f) drawRoundRect(tint.copy(alpha = 0.50f * power), Offset(-13.500f, -4f), Size(27f, 6f), CornerRadius(2.500f))
}

/** Perle de lumière : la même matière que les ampoules, en petit. */
fun DrawScope.drawBead(tint: Color, strength: Float, at: Offset, radius: Float) {
    drawGlow(tint, 0.55f * strength, at, radius * 2.3f)
    drawCircle(
        Brush.radialGradient(
            0f to lerp(tint, Color.White, 0.70f * strength), 0.45f to lerp(tint, Color.White, 0.18f),
            1f to lerp(tint, Color.Black, 0.22f + 0.25f * (1f - strength)),
            center = at - Offset(radius * 0.18f, radius * 0.24f), radius = radius * 1.25f,
        ),
        radius, at,
    )
    drawCircle(
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.55f), Color.Transparent), at.y - radius, at.y + radius * 0.4f),
        radius - 0.5f, at, style = Stroke(1f),
    )
}

private val grainTile: ImageBitmap by lazy {
    val side = 128
    val random = Random(7)
    val pixels = IntArray(side * side) { (random.nextInt(0, 7) shl 24) or if (random.nextBoolean()) 0xFFFFFF else 0 }
    android.graphics.Bitmap.createBitmap(pixels, side, side, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
}

/** Grain très léger : casse les paliers visibles dans les dégradés sombres. */
fun Modifier.grain(): Modifier = drawWithCache {
    val brush = ShaderBrush(ImageShader(grainTile, TileMode.Repeated, TileMode.Repeated))
    onDrawBehind { drawRect(brush) }
}
