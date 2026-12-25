package fr.camarade.light.ui

import android.graphics.BlurMaskFilter
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser

private const val BULB =
    "M52.15 87.65C53.49 87.19 54.41 86.54 55.11 85.54C55.44 85.07 55.57 84.95 55.88 84.83C56.74 84.51 57.26 83.78 57.26 82.88C57.26 81.98 57.94 82.06 50.08 82.06C46.36 82.06 43.21 82.08 43.07 82.11C42.05 82.31 42.77 84.38 44.01 84.82C44.34 84.94 44.46 85.03 44.62 85.30C45.31 86.48 46.80 87.47 48.41 87.84C49.37 88.06 51.24 87.96 52.15 87.65ZM59.01 80.54C60.10 79.99 60.10 78.24 59.01 77.66C58.58 77.43 41.45 77.43 40.95 77.66C39.73 78.22 39.75 80.04 40.99 80.57C41.48 80.79 58.58 80.76 59.01 80.54ZM59.36 75.99C60.64 75.64 60.86 73.74 59.70 73.04C59.40 72.86 40.84 72.79 40.38 72.97C39.14 73.44 39.18 75.41 40.43 75.95C40.78 76.10 58.82 76.14 59.36 75.99ZM59.71 71.10C60.82 70.59 61.16 69.97 61.44 67.96C61.91 64.47 62.88 62.56 66.22 58.50C68.70 55.50 69.91 53.45 70.78 50.84C74.26 40.29 67.12 28.58 55.42 25.64C45.31 23.10 34.77 27.82 30.30 36.88C26.92 43.73 27.83 51.20 32.80 57.34C33.17 57.80 33.92 58.71 34.45 59.37C37.02 62.55 38.04 64.76 38.48 68.08C38.70 69.79 38.92 70.28 39.71 70.84C40.51 71.39 39.89 71.36 50.04 71.35C59.21 71.33 59.21 71.33 59.71 71.10ZM41.67 67.80C41.20 63.78 39.62 60.52 36.25 56.56C32.88 52.60 31.58 49.52 31.57 45.44C31.52 34.89 41.57 26.80 52.79 28.35C63.57 29.84 70.80 40.27 67.73 49.88C67.08 51.92 66.06 53.65 64.05 56.15C59.81 61.43 58.82 63.37 58.29 67.48L58.19 68.26L55.52 68.26L52.85 68.26L52.90 66.45C52.93 65.45 52.99 62.26 53.03 59.37C53.08 56.48 53.13 53.67 53.16 53.13L53.21 52.15L54.45 52.15C57.35 52.15 58.71 51.74 59.97 50.48C62.75 47.72 60.55 43.51 56.62 44.08C53.97 44.47 52.02 46.65 51.32 50.02C51.25 50.34 48.83 50.37 48.77 50.06C48.04 46.44 45.76 44.17 42.87 44.18C39.25 44.19 37.57 47.75 39.96 50.35C41.16 51.66 42.32 52.06 45.16 52.13L46.89 52.17L46.89 52.70C46.89 52.99 46.95 55.99 47.01 59.37C47.07 62.75 47.13 66.13 47.13 66.89L47.13 68.26L44.43 68.26L41.72 68.26L41.67 67.80ZM49.05 60.38C49.00 56.05 48.94 52.43 48.94 52.35C48.92 52.20 48.99 52.19 50.04 52.19L51.15 52.19L51.13 53.27C51.12 53.86 51.08 56.79 51.04 59.77C50.99 62.75 50.94 65.88 50.91 66.73L50.86 68.26L50.01 68.26L49.15 68.26L49.05 60.38ZM43.66 50.11C41.71 49.76 40.52 48.24 41.16 46.91C41.62 45.95 42.91 45.69 44.18 46.31C45.33 46.87 46.65 48.88 46.65 50.08C46.65 50.28 44.74 50.30 43.66 50.11ZM53.40 49.94C53.67 48.45 54.73 46.92 55.92 46.32C58.74 44.90 60.44 48.20 57.66 49.71C57.02 50.06 55.98 50.24 54.56 50.24L53.34 50.24L53.40 49.94Z"

private const val GLASS =
    "M41.67 67.80C41.20 63.78 39.62 60.52 36.25 56.56C32.88 52.60 31.58 49.52 31.57 45.44C31.52 34.89 41.57 26.80 52.79 28.35C63.57 29.84 70.80 40.27 67.73 49.88C67.08 51.92 66.06 53.65 64.05 56.15C59.81 61.43 58.82 63.37 58.29 67.48L58.19 68.26L55.52 68.26L52.85 68.26L52.90 66.45C52.93 65.45 52.99 62.26 53.03 59.37C53.08 56.48 53.13 53.67 53.16 53.13L53.21 52.15L54.45 52.15C57.35 52.15 58.71 51.74 59.97 50.48C62.75 47.72 60.55 43.51 56.62 44.08C53.97 44.47 52.02 46.65 51.32 50.02C51.25 50.34 48.83 50.37 48.77 50.06C48.04 46.44 45.76 44.17 42.87 44.18C39.25 44.19 37.57 47.75 39.96 50.35C41.16 51.66 42.32 52.06 45.16 52.13L46.89 52.17L46.89 52.70C46.89 52.99 46.95 55.99 47.01 59.37C47.07 62.75 47.13 66.13 47.13 66.89L47.13 68.26L44.43 68.26L41.72 68.26L41.67 67.80Z"

private const val RAYS =
    "M24.13 46.75C25.37 46.10 25.44 44.42 24.26 43.72C23.88 43.50 23.88 43.50 20.02 43.48C15.72 43.45 15.68 43.45 15.12 43.95C14.07 44.88 14.52 46.57 15.91 46.89C16.04 46.92 17.87 46.94 19.98 46.94C23.73 46.92 23.81 46.92 24.13 46.75ZM83.93 46.93C85.37 46.71 85.95 45.02 84.94 44.01C84.39 43.46 84.41 43.46 80.19 43.46C75.97 43.46 76.00 43.46 75.43 44.02C74.46 44.98 74.97 46.66 76.30 46.89C76.72 46.96 83.49 46.99 83.93 46.93ZM31.05 28.20C32.01 27.91 32.61 26.96 32.37 26.09C32.26 25.68 32.13 25.54 28.35 21.88C26.15 19.76 25.95 19.62 25.17 19.62C23.77 19.62 22.84 20.95 23.46 22.07C23.62 22.34 25.01 23.71 28.88 27.42C29.73 28.23 30.28 28.43 31.05 28.20ZM70.31 28.05C70.81 27.78 76.38 22.37 76.57 21.97C77.08 20.84 76.17 19.62 74.82 19.62C73.90 19.62 74.13 19.43 70.34 23.12C68.62 24.80 67.79 25.66 67.69 25.88C67.03 27.33 68.85 28.83 70.31 28.05ZM50.58 21.12C51.08 20.97 51.65 20.40 51.79 19.92C51.96 19.35 51.97 10.58 51.80 10.11C51.33 8.78 49.57 8.40 48.56 9.41C47.99 9.98 48.00 9.86 48.02 15.19C48.05 19.90 48.05 19.90 48.27 20.27C48.73 21.05 49.66 21.39 50.58 21.12Z"

private fun path(data: String) = PathParser().parsePathString(data).toPath()

private val bulbPath: Path by lazy { path(BULB).apply { fillType = PathFillType.EvenOdd } }
private val glassPath: Path by lazy { path(GLASS) }
private val raysPath: Path by lazy { path(RAYS) }

private val wideBloom = bloom(7f)
private val tightBloom = bloom(2.2f)

private fun bloom(radius: Float) = Paint().apply {
    asFrameworkPaint().maskFilter = BlurMaskFilter(radius, BlurMaskFilter.Blur.NORMAL)
}

/** Le logo en néon : [power] va de 0 (éteint) à 1 (pleine lumière). */
fun DrawScope.drawBulb(
    tint: Color, power: Float, side: Float, at: Offset = center, alpha: Float = 1f, rayScale: Float = 1f,
    off: Color = Color(0xFF45464D),
) {
    withTransform({
        translate(at.x - side / 2, at.y - side * 0.484f)
        scale(side / 100f, side / 100f, Offset.Zero)
    }) {
        if (power > 0f) {
            drawPath(
                glassPath,
                Brush.radialGradient(
                    0f to lerp(tint, Color.White, 0.7f).copy(alpha = 0.80f * power * alpha),
                    0.35f to tint.copy(alpha = 0.62f * power * alpha),
                    1f to tint.copy(alpha = 0.18f * power * alpha),
                    center = Offset(50f, 50f), radius = 27f,
                ),
            )
            drawIntoCanvas { canvas ->
                for ((paint, strength) in listOf(wideBloom to 1f, tightBloom to 0.95f)) {
                    paint.color = tint.copy(alpha = strength * power * alpha)
                    canvas.drawPath(bulbPath, paint)
                    withTransform({ scale(rayScale, rayScale, Offset(50f, 46f)) }) { canvas.drawPath(raysPath, paint) }
                }
            }
        }
        val core = lerp(off, lerp(tint, Color.White, 0.64f), (power * 2.2f).coerceAtMost(1f))
        drawPath(bulbPath, core.copy(alpha = alpha))
        if (power > 0f) withTransform({ scale(rayScale, rayScale, Offset(50f, 46f)) }) {
            drawPath(raysPath, core.copy(alpha = (0.3f + 0.7f * power) * alpha))
        }
    }
}
