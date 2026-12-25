package fr.camarade.light.tuya

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest

enum class Region(val label: String, val host: String) {
    CentralEurope("Europe centrale", "openapi.tuyaeu.com"),
    WesternEurope("Europe de l'Ouest", "openapi-weaz.tuyaeu.com"),
    WesternAmerica("Amérique Ouest", "openapi.tuyaus.com"),
    EasternAmerica("Amérique Est", "openapi-ueaz.tuyaus.com"),
}

data class Credentials(val accessId: String, val secret: String, val region: Region)

data class CloudLamp(val id: String, val name: String, val localKey: String)

class CloudException(message: String) : Exception(message)

/** Sert uniquement à récupérer la liste des ampoules et leurs clés locales. */
class Cloud(private val credentials: Credentials) {

    suspend fun lamps(): List<CloudLamp> = withContext(Dispatchers.IO) {
        try {
            val token = get("/v1.0/token?grant_type=1", null).getJSONObject("result").getString("access_token")
            val lamps = mutableListOf<CloudLamp>()
            var others = 0
            var cursor: String? = null
            do {
                val query = listOfNotNull(cursor?.let { "last_row_key" to it }, "size" to "50")
                val result = get("/v1.0/iot-01/associated-users/devices", token, query).getJSONObject("result")
                val devices = result.optJSONArray("devices")
                for (i in 0 until (devices?.length() ?: 0)) {
                    val device = devices!!.getJSONObject(i)
                    if (device.optString("category") in LIGHT_CATEGORIES) {
                        lamps += CloudLamp(device.getString("id"), device.optString("name", "Ampoule"), device.optString("local_key"))
                    } else others++
                }
                val next = result.optString("last_row_key").takeIf { it.isNotEmpty() && it != cursor }
                cursor = next
            } while (result.optBoolean("has_more") && next != null)
            if (lamps.isEmpty()) {
                throw CloudException(
                    if (others > 0) "$others appareil(s) trouvé(s), mais aucune ampoule."
                    else "Aucun appareil. Relie ton compte Smart Life au projet (étape 3) et vérifie la région.",
                )
            }
            lamps
        } catch (_: IOException) {
            throw CloudException("Serveur Tuya injoignable. Vérifie ta connexion Internet.")
        } catch (_: JSONException) {
            throw CloudException("Réponse de Tuya illisible. Réessaie dans un instant.")
        }
    }

    private fun get(path: String, token: String?, query: List<Pair<String, String>> = emptyList()): JSONObject {
        val signedPath = path + query.asQuery { it }
        val url = "https://${credentials.region.host}$path" + query.asQuery { URLEncoder.encode(it, "UTF-8") }
        val now = System.currentTimeMillis().toString()
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.setRequestProperty("client_id", credentials.accessId)
            connection.setRequestProperty("t", now)
            connection.setRequestProperty("sign_method", "HMAC-SHA256")
            connection.setRequestProperty("sign", sign(credentials, now, token, signedPath))
            if (token != null) connection.setRequestProperty("access_token", token)
            val stream = if (connection.responseCode < 400) connection.inputStream else connection.errorStream
            val json = JSONObject((stream ?: throw IOException()).bufferedReader().use { it.readText() })
            if (!json.optBoolean("success")) throw CloudException(explain(json.optInt("code"), json.optString("msg")))
            return json
        } finally {
            connection.disconnect()
        }
    }

    private fun List<Pair<String, String>>.asQuery(encode: (String) -> String) =
        if (isEmpty()) "" else joinToString("&", "?") { (k, v) -> "$k=${encode(v)}" }

    companion object {
        private val LIGHT_CATEGORIES = setOf("dj", "dd", "xdd", "fwd", "dc", "fsd", "tyndj", "gyd", "tgq", "tgkg")

        fun sign(credentials: Credentials, now: String, token: String?, path: String): String {
            val emptyBody = MessageDigest.getInstance("SHA-256").digest(ByteArray(0)).hex()
            val text = credentials.accessId + token.orEmpty() + now + "GET\n$emptyBody\n\n$path"
            return Crypto.hmac(credentials.secret.toByteArray(), text.toByteArray()).hex().uppercase()
        }

        private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

        private fun explain(code: Int, message: String) = when (code) {
            1004, 1005 -> "Access ID ou Access Secret incorrect."
            2007, 28841107 -> "Mauvaise région pour ce projet Tuya."
            28841101, 28841105, 28841106 -> "Active le service « IoT Core » dans ton projet Tuya."
            28841002 -> "L'abonnement gratuit « IoT Core » a expiré : prolonge-le sur le site Tuya."
            1114 -> "La liste blanche d'adresses IP du projet Tuya bloque l'app."
            else -> "Tuya a refusé : $message ($code)"
        }
    }
}
