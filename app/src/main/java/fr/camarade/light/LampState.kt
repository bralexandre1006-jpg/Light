package fr.camarade.light

import org.json.JSONObject
import kotlin.math.roundToInt

data class LampState(
    val on: Boolean = false,
    val colour: Boolean = false,
    val hue: Float = 30f,
    val saturation: Float = 1f,
    val level: Float = 1f,
    val warmth: Float = 0f,
    val hasWarmth: Boolean = true,
)

/** Traduit l'état d'une ampoule vers les « data points » Tuya (nouvelle numérotation 20+, ancienne 1+). */
enum class Schema(
    private val power: String,
    private val mode: String,
    private val brightness: String,
    private val warmth: String,
    private val colour: String,
    private val min: Int,
    private val max: Int,
) {
    Modern("20", "21", "22", "23", "24", 10, 1000),
    Legacy("1", "2", "3", "4", "5", 25, 255);

    fun decode(previous: LampState, dps: JSONObject, full: Boolean): LampState {
        var s = previous
        if (dps.has(power)) s = s.copy(on = dps.optBoolean(power))
        if (dps.has(mode)) s = s.copy(colour = dps.optString(mode) == "colour")
        if (dps.has(colour)) parseColour(dps.optString(colour))?.let { (h, sat, v) ->
            s = s.copy(hue = h, saturation = sat, level = if (s.colour) v else s.level)
        }
        if (dps.has(brightness) && !s.colour) {
            s = s.copy(level = ((dps.optInt(brightness) - min).toFloat() / (max - min)).coerceIn(0f, 1f))
        }
        if (dps.has(warmth)) s = s.copy(warmth = (dps.optInt(warmth).toFloat() / max).coerceIn(0f, 1f), hasWarmth = true)
        else if (full) s = s.copy(hasWarmth = false)
        return s
    }

    fun changes(from: LampState, to: LampState): Map<String, Any> = buildMap {
        if (to.on != from.on) put(power, to.on)
        val switched = to.colour != from.colour
        if (switched) put(mode, if (to.colour) "colour" else "white")
        if (to.colour) {
            if (switched || to.hue != from.hue || to.saturation != from.saturation || to.level != from.level) {
                put(colour, formatColour(to))
            }
        } else {
            if (switched || to.level != from.level) put(brightness, (min + to.level * (max - min)).roundToInt())
            if (to.hasWarmth && (switched || to.warmth != from.warmth)) put(warmth, (to.warmth * max).roundToInt())
        }
    }

    private fun formatColour(s: LampState): String {
        val h = s.hue.roundToInt() % 360
        val v = s.level.coerceAtLeast(0.01f)
        if (this == Modern) return "%04x%04x%04x".format(h, (s.saturation * 1000).roundToInt(), (v * 1000).roundToInt())
        val rgb = hsvToRgb(s.hue, s.saturation, v)
        return "%06x%04x%02x%02x".format(rgb, h, (s.saturation * 255).roundToInt(), (v * 255).roundToInt())
    }

    private fun parseColour(hex: String): Triple<Float, Float, Float>? = runCatching {
        fun part(from: Int, to: Int) = hex.substring(from, to).toInt(16).toFloat()
        when (hex.length) {
            12 -> Triple(part(0, 4), part(4, 8) / 1000, part(8, 12) / 1000)
            14 -> Triple(part(6, 10), part(10, 12) / 255, part(12, 14) / 255)
            else -> null
        }
    }.getOrNull()

    companion object {
        fun detect(dps: JSONObject): Schema? = when {
            Modern.run { listOf(power, mode, brightness, colour) }.any(dps::has) -> Modern
            dps.has(Legacy.power) -> Legacy
            else -> null
        }
    }
}

fun hsvToRgb(hue: Float, saturation: Float, value: Float): Int {
    fun channel(n: Int): Int {
        val k = (n + hue / 60f) % 6
        return ((value - value * saturation * minOf(k, 4 - k, 1f).coerceAtLeast(0f)) * 255).roundToInt()
    }
    return (channel(5) shl 16) or (channel(3) shl 8) or channel(1)
}
