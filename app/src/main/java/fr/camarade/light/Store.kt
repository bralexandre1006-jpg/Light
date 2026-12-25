package fr.camarade.light

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import fr.camarade.light.tuya.Credentials
import fr.camarade.light.tuya.Endpoint
import fr.camarade.light.tuya.Region
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class SavedLamp(
    val id: String,
    val name: String,
    val localKey: String,
    val endpoint: Endpoint? = null,
    val renamed: Boolean = false,
)

data class Saved(
    val credentials: Credentials? = null,
    val lamps: List<SavedLamp> = emptyList(),
    val scenes: List<Scene> = Scene.defaults,
    val linked: Boolean = true,
)

/** Clés et identifiants, chiffrés par une clé du Keystore Android qui ne quitte pas le téléphone. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("light", Context.MODE_PRIVATE)

    fun load(): Saved = runCatching {
        val blob = Base64.decode(prefs.getString("data", null) ?: return Saved(), Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, blob, 0, 12))
        decode(JSONObject(cipher.doFinal(blob, 12, blob.size - 12).toString(Charsets.UTF_8)))
    }.getOrDefault(Saved())

    fun save(saved: Saved) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val blob = cipher.iv + cipher.doFinal(encode(saved).toString().toByteArray())
        prefs.edit().putString("data", Base64.encodeToString(blob, Base64.NO_WRAP)).apply()
    }

    private fun key(): SecretKey {
        val keystore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keystore.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build()
        return KeyGenerator.getInstance("AES", "AndroidKeyStore").run { init(spec); generateKey() }
    }

    companion object {
        private const val ALIAS = "light"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"

        fun encode(saved: Saved): JSONObject = JSONObject().apply {
            saved.credentials?.let {
                put("accessId", it.accessId)
                put("secret", it.secret)
                put("region", it.region.name)
            }
            put("lamps", JSONArray(saved.lamps.map { lamp ->
                JSONObject().put("id", lamp.id).put("name", lamp.name).put("key", lamp.localKey)
                    .putOpt("ip", lamp.endpoint?.ip).putOpt("version", lamp.endpoint?.version)
                    .put("renamed", lamp.renamed)
            }))
            put("scenes", JSONArray(saved.scenes.map { it.encode() }))
            put("linked", saved.linked)
        }

        fun decode(json: JSONObject): Saved {
            val lamps = json.getJSONArray("lamps")
            return Saved(
                credentials = if (json.has("accessId")) {
                    Credentials(json.getString("accessId"), json.getString("secret"), Region.valueOf(json.getString("region")))
                } else null,
                lamps = List(lamps.length()) { i ->
                    val lamp = lamps.getJSONObject(i)
                    SavedLamp(
                        lamp.getString("id"), lamp.getString("name"), lamp.getString("key"),
                        if (lamp.has("ip")) Endpoint(lamp.getString("ip"), lamp.getString("version")) else null,
                        lamp.optBoolean("renamed"),
                    )
                },
                scenes = json.optJSONArray("scenes")?.let { a -> List(a.length()) { Scene.decode(a.getJSONObject(it)) } }
                    ?: Scene.defaults,
                linked = json.optBoolean("linked", true),
            )
        }
    }
}
