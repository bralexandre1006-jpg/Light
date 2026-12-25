package fr.camarade.light

import org.json.JSONArray
import org.json.JSONObject

data class Look(
    val colour: Boolean,
    val hue: Float = 30f,
    val saturation: Float = 1f,
    val level: Float = 1f,
    val warmth: Float = 0f,
) {
    constructor(s: LampState) : this(s.colour, s.hue, s.saturation, s.level, s.warmth)

    fun applyTo(s: LampState) = if (colour) {
        s.copy(on = true, colour = true, hue = hue, saturation = saturation, level = level)
    } else {
        s.copy(on = true, colour = false, level = level, warmth = warmth)
    }
}

/** Une ambiance : un réglage par ampoule, dans l'ordre de leurs numéros. */
data class Scene(val id: String, val name: String, val looks: List<Look>) {
    fun lookFor(position: Int) = looks[position % looks.size]

    fun encode(): JSONObject = JSONObject().put("id", id).put("name", name).put("looks", JSONArray(looks.map {
        JSONObject().put("colour", it.colour).put("hue", it.hue.toDouble()).put("saturation", it.saturation.toDouble())
            .put("level", it.level.toDouble()).put("warmth", it.warmth.toDouble())
    }))

    companion object {
        fun decode(json: JSONObject): Scene {
            val looks = json.getJSONArray("looks")
            fun JSONObject.float(key: String) = getDouble(key).toFloat()
            return Scene(json.getString("id"), json.getString("name"), List(looks.length()) { i ->
                looks.getJSONObject(i).run {
                    Look(getBoolean("colour"), float("hue"), float("saturation"), float("level"), float("warmth"))
                }
            })
        }

        private fun duo(id: String, name: String, a: Float, b: Float, level: Float) =
            Scene(id, name, listOf(Look(true, a, 1f, level), Look(true, b, 1f, level)))

        val defaults = listOf(
            duo("film", "Film", 258f, 335f, 0.25f),
            Scene("lecture", "Lecture", listOf(Look(false, level = 0.85f, warmth = 0.35f))),
            duo("couchant", "Couchant", 4f, 30f, 0.6f),
            duo("ocean", "Océan", 225f, 178f, 0.5f),
            duo("fete", "Fête", 300f, 130f, 1f),
            duo("nuit", "Nuit", 10f, 10f, 0.05f),
        )
    }
}
