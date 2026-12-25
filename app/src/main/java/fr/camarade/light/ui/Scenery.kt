package fr.camarade.light.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import fr.camarade.light.Scene
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/** Petit paysage d'une ambiance, peint avec les couleurs de ses deux ampoules. */
fun DrawScope.drawScenery(scene: Scene) {
    val a = scene.lookFor(0).tint()
    val b = scene.lookFor(1).tint()
    when (scene.id) {
        "film" -> cinema(a, b)
        "lecture" -> reading(a)
        "couchant" -> sunset(a, b)
        "ocean" -> ocean(a, b)
        "fete" -> party(a, b)
        "nuit" -> night(a)
        else -> aurora(a, b, scene.id.hashCode())
    }
    drawRect(Brush.verticalGradient(0.52f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.62f)))
}

private fun Color.dark(amount: Float) = lerp(this, Color(0xFF07070B), amount)
private fun Color.light(amount: Float) = lerp(this, Color.White, amount)
private fun DrawScope.at(x: Float, y: Float) = Offset(size.width * x, size.height * y)

private fun DrawScope.cinema(a: Color, b: Color) {
    drawRect(Brush.verticalGradient(listOf(a.dark(0.72f), b.dark(0.86f))))
    drawGlow(lerp(a, b, 0.5f), 0.75f, at(0.5f, 0.34f), size.width * 0.72f)
    val screen = Size(size.width * 0.64f, size.height * 0.36f)
    val corner = at(0.18f, 0.15f)
    drawRoundRect(
        Brush.linearGradient(listOf(a.light(0.30f), lerp(a, b, 0.5f).light(0.12f), b.light(0.30f)), corner, corner + Offset(screen.width, screen.height)),
        corner, screen, CornerRadius(size.height * 0.05f),
    )
    for (row in 0..1) {
        val y = size.height * (0.70f + row * 0.17f)
        val step = size.width / 6.4f
        for (i in -1..7) {
            val x = step * (i + 0.45f + row * 0.5f)
            drawRoundRect(
                Color(0xFF0B0A10).copy(alpha = if (row == 0) 0.82f else 1f), Offset(x - step * 0.40f, y), Size(step * 0.80f, size.height * 0.4f),
                CornerRadius(step * 0.30f),
            )
        }
    }
}

private fun DrawScope.reading(a: Color) {
    drawRect(Brush.verticalGradient(listOf(a.dark(0.70f), a.dark(0.82f))))
    val cone = Path().apply {
        moveTo(size.width * 0.42f, size.height * 0.25f)
        lineTo(size.width * 0.58f, size.height * 0.25f)
        lineTo(size.width * 0.98f, size.height)
        lineTo(size.width * 0.02f, size.height)
        close()
    }
    drawPath(cone, Brush.verticalGradient(listOf(a.light(0.35f).copy(alpha = 0.85f), a.copy(alpha = 0.10f)), size.height * 0.22f, size.height))
    drawGlow(a.light(0.4f), 0.8f, at(0.5f, 0.27f), size.width * 0.42f)
    drawLine(Color(0xFF17130F), at(0.5f, 0f), at(0.5f, 0.12f), size.width * 0.018f)
    drawPath(
        Path().apply {
            moveTo(size.width * 0.44f, size.height * 0.10f)
            lineTo(size.width * 0.56f, size.height * 0.10f)
            quadraticTo(size.width * 0.62f, size.height * 0.16f, size.width * 0.68f, size.height * 0.27f)
            lineTo(size.width * 0.32f, size.height * 0.27f)
            quadraticTo(size.width * 0.38f, size.height * 0.16f, size.width * 0.44f, size.height * 0.10f)
            close()
        },
        Color(0xFF1D1712),
    )
    for (side in listOf(-1f, 1f)) drawPath(
        Path().apply {
            val x = { v: Float -> size.width * (0.5f + side * v) }
            moveTo(x(0f), size.height * 0.60f)
            cubicTo(x(0.08f), size.height * 0.52f, x(0.20f), size.height * 0.52f, x(0.29f), size.height * 0.57f)
            lineTo(x(0.29f), size.height * 0.71f)
            cubicTo(x(0.20f), size.height * 0.66f, x(0.08f), size.height * 0.66f, x(0f), size.height * 0.74f)
            close()
        },
        Brush.horizontalGradient(
            listOf(a.light(0.45f), a.light(0.85f)), size.width * 0.5f, size.width * (0.5f + side * 0.29f),
        ),
    )
}

private fun DrawScope.sunset(a: Color, b: Color) {
    val sea = size.height * 0.60f
    drawRect(Brush.verticalGradient(0f to a.dark(0.62f), 0.32f to a, 0.60f to b.light(0.20f)))
    drawGlow(b.light(0.55f), 0.9f, at(0.5f, 0.54f), size.width * 0.55f)
    drawCircle(Brush.verticalGradient(listOf(b.light(0.80f), b.light(0.35f)), size.height * 0.32f, sea), size.height * 0.20f, at(0.5f, 0.54f))
    drawRect(Brush.verticalGradient(listOf(a.dark(0.35f), a.dark(0.80f)), sea, size.height), Offset(0f, sea), Size(size.width, size.height - sea))
    val widths = listOf(0.34f, 0.24f, 0.30f, 0.16f, 0.20f)
    widths.forEachIndexed { i, w ->
        val y = sea + size.height * (0.035f + i * 0.055f)
        drawLine(
            b.light(0.55f).copy(alpha = 0.85f - i * 0.15f), Offset(size.width * (0.5f - w / 2), y), Offset(size.width * (0.5f + w / 2), y),
            size.height * 0.018f, StrokeCap.Round,
        )
    }
}

private fun DrawScope.wave(y: Float, height: Float, turns: Float, phase: Float) = Path().apply {
    moveTo(0f, size.height)
    for (i in 0..32) {
        val x = i / 32f
        lineTo(size.width * x, size.height * (y + height * sin((x * turns + phase) * 2 * PI.toFloat())))
    }
    lineTo(size.width, size.height)
    close()
}

private fun DrawScope.ocean(a: Color, b: Color) {
    drawRect(Brush.verticalGradient(listOf(b.dark(0.55f), a.dark(0.35f))))
    drawGlow(b.light(0.55f), 0.85f, at(0.74f, 0.20f), size.width * 0.52f)
    drawCircle(b.light(0.85f), size.height * 0.085f, at(0.74f, 0.20f))
    val layers = listOf(0.40f to b.light(0.10f), 0.53f to lerp(a, b, 0.55f), 0.66f to a, 0.80f to a.dark(0.45f))
    layers.forEachIndexed { i, (y, tint) ->
        drawPath(
            wave(y, 0.045f, 1.15f, i * 0.31f),
            Brush.verticalGradient(listOf(tint.light(0.22f), tint.dark(0.28f)), size.height * (y - 0.05f), size.height * (y + 0.24f)),
        )
    }
}

private fun DrawScope.party(a: Color, b: Color) {
    drawRect(Brush.verticalGradient(listOf(lerp(a, b, 0.35f).dark(0.66f), a.dark(0.86f))))
    val beams = listOf(Triple(0.04f, -34f, a), Triple(0.30f, -12f, b), Triple(0.70f, 14f, a), Triple(0.96f, 36f, b))
    beams.forEach { (x, angle, tint) ->
        rotate(angle, at(x, -0.05f)) {
            drawPath(
                Path().apply {
                    moveTo(size.width * (x - 0.02f), -size.height * 0.05f)
                    lineTo(size.width * (x + 0.02f), -size.height * 0.05f)
                    lineTo(size.width * (x + 0.19f), size.height * 1.3f)
                    lineTo(size.width * (x - 0.19f), size.height * 1.3f)
                    close()
                },
                Brush.verticalGradient(listOf(tint.light(0.35f).copy(alpha = 0.95f), tint.copy(alpha = 0.05f)), 0f, size.height),
            )
        }
        drawGlow(tint.light(0.5f), 0.9f, at(x, 0f), size.width * 0.16f)
    }
    val random = Random(11)
    repeat(20) { i ->
        val spot = at(random.nextFloat(), 0.12f + random.nextFloat() * 0.58f)
        val piece = Size(size.width * 0.035f, size.width * 0.018f)
        rotate(random.nextFloat() * 180f, spot) {
            drawRoundRect(listOf(a, b, Color.White)[i % 3].light(0.45f), spot, piece, CornerRadius(piece.height / 3))
        }
    }
}

private fun DrawScope.night(a: Color) {
    val sky = lerp(Color(0xFF1B1E45), a, 0.30f)
    drawRect(Brush.verticalGradient(listOf(sky.dark(0.70f), sky)))
    val random = Random(5)
    repeat(22) {
        drawCircle(
            Color.White.copy(alpha = 0.25f + 0.6f * random.nextFloat()), size.width * (0.004f + 0.007f * random.nextFloat()),
            at(random.nextFloat(), random.nextFloat() * 0.55f),
        )
    }
    val spot = at(0.66f, 0.30f)
    val r = size.height * 0.17f
    drawGlow(a.light(0.45f), 0.75f, spot, r * 3.2f)
    val moon = Path().apply {
        op(
            Path().apply { addOval(androidx.compose.ui.geometry.Rect(spot, r)) },
            Path().apply { addOval(androidx.compose.ui.geometry.Rect(spot + Offset(-r * 0.50f, -r * 0.30f), r * 0.92f)) },
            PathOperation.Difference,
        )
    }
    drawPath(moon, a.light(0.78f))
    drawPath(wave(0.64f, 0.06f, 0.8f, 0.55f), sky.dark(0.45f))
    drawPath(wave(0.76f, 0.05f, 1.1f, 0.10f), sky.dark(0.78f))
}

private fun DrawScope.aurora(a: Color, b: Color, seed: Int) {
    drawRect(Brush.verticalGradient(listOf(a.dark(0.62f), b.dark(0.72f))))
    val phase = (seed and 0xFF) / 255f
    drawGlow(a, 0.9f, at(0.22f, 0.18f), size.width * 0.62f)
    drawGlow(b, 0.9f, at(0.80f, 0.42f), size.width * 0.62f)
    drawPath(
        wave(0.44f, 0.12f, 0.75f, phase),
        Brush.verticalGradient(listOf(a.light(0.45f).copy(alpha = 0.85f), a.copy(alpha = 0f)), size.height * 0.34f, size.height * 0.85f),
    )
    drawPath(
        wave(0.60f, 0.10f, 0.9f, phase + 0.4f),
        Brush.verticalGradient(listOf(b.light(0.40f).copy(alpha = 0.85f), b.copy(alpha = 0f)), size.height * 0.52f, size.height),
    )
}
