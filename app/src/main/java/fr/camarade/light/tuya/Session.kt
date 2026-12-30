package fr.camarade.light.tuya

import org.json.JSONException
import org.json.JSONObject
import java.io.Closeable
import java.io.DataInputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.security.GeneralSecurityException
import javax.crypto.Cipher
import kotlin.experimental.xor

/** Connexion TCP locale à une ampoule Tuya (protocoles 3.2 à 3.5). Appels bloquants. */
class Session(
    private val socket: Socket,
    private val id: String,
    localKey: String,
    private val version: String,
) : Closeable {
    private val realKey = localKey.toByteArray(Charsets.ISO_8859_1)
    private var key = realKey
    private var seq = 1
    private var legacyQuery = false
    private lateinit var input: DataInputStream

    private val isNew get() = version == "3.4" || version == "3.5"
    private val versionHeader = version.toByteArray() + ByteArray(12)

    fun open(ip: String, port: Int = 6668, connectMs: Int = 4_000, readMs: Int = 25_000) {
        if (version !in SUPPORTED) throw IOException("protocole $version non pris en charge")
        if (realKey.size != 16) throw BadKeyException()
        socket.tcpNoDelay = true
        // Fermeture nette : le port reste réutilisable tout de suite et l'ampoule libère sa place.
        socket.setSoLinger(true, 0)
        socket.connect(InetSocketAddress(ip, port), connectMs)
        socket.soTimeout = 5_000
        input = DataInputStream(socket.getInputStream().buffered())
        if (isNew) negotiate()
        socket.soTimeout = readMs
    }

    private fun negotiate() {
        val local = Crypto.nonce(16)
        send(Cmd.SESSION_START, local)
        var reply = readRaw()
        while (reply.cmd != Cmd.SESSION_REPLY) reply = readRaw()
        val body = if (version == "3.4") decrypt(reply.payload) else reply.payload
        if (body.size < 48 || !Crypto.hmac(realKey, local).contentEquals(body.copyOfRange(16, 48))) {
            throw BadKeyException()
        }
        val remote = body.copyOf(16)
        send(Cmd.SESSION_FINISH, Crypto.hmac(realKey, remote))
        val mixed = ByteArray(16) { local[it] xor remote[it] }
        key = if (version == "3.4") Crypto.ecbEncrypt(realKey, mixed, pad = false)
        else Crypto.gcm(Cipher.ENCRYPT_MODE, realKey, local.copyOf(12), mixed).copyOf(16)
    }

    /** [otherForm] essaie l'autre formulation 3.3 : certains firmwares ignorent la première sans rien dire. */
    fun query(otherForm: Boolean = false) = when {
        isNew -> send(Cmd.QUERY_NEW, "{}".toByteArray())
        legacyQuery != otherForm -> send(
            Cmd.CONTROL_NEW,
            identity().put("dps", JSONObject().apply { QUERY_DPS.forEach { put(it, JSONObject.NULL) } }).bytes(),
        )
        else -> send(Cmd.QUERY, identity().put("gwId", id).bytes())
    }

    fun set(dps: Map<String, Any>) {
        val values = JSONObject(dps)
        if (isNew) {
            val now = System.currentTimeMillis() / 1000
            send(
                Cmd.CONTROL_NEW,
                JSONObject().put("protocol", 5).put("t", now).put("data", JSONObject().put("dps", values)).bytes(),
            )
        } else {
            send(Cmd.CONTROL, identity().put("dps", values).bytes())
        }
    }

    fun heartbeat() = send(Cmd.HEARTBEAT, JSONObject().put("gwId", id).put("devId", id).bytes())

    /** Attend le prochain état publié par l'ampoule ; null si la trame n'en contient pas. */
    fun readDps(): JSONObject? {
        val frame = readRaw()
        if (frame.cmd == Cmd.HEARTBEAT || frame.payload.isEmpty()) return null
        var body = frame.payload
        if (version == "3.4") body = decrypt(body)
        if (body.startsWith(version.toByteArray())) body = body.copyOfRange(versionHeader.size, body.size)
        if (!isNew && body.size % 16 == 0) body = decrypt(body)
        val text = body.toString(Charsets.UTF_8).trimEnd('\u0000')
        // Certains firmwares 3.3 (identifiant de 22 caractères) exigent une autre forme de requête.
        if (!isNew && !legacyQuery && "data unvalid" in text) {
            legacyQuery = true
            query()
            return null
        }
        return try {
            val json = JSONObject(text)
            json.optJSONObject("dps") ?: json.optJSONObject("data")?.optJSONObject("dps")
        } catch (_: JSONException) {
            null
        }
    }

    private fun readRaw() = Frames.read(input, if (isNew) key else null)

    @Synchronized
    private fun send(cmd: Int, payload: ByteArray) {
        val needsHeader = cmd !in Cmd.withoutVersionHeader
        val frame = when (version) {
            "3.5" -> Frames.pack6699(seq, cmd, if (needsHeader) versionHeader + payload else payload, key)
            "3.4" -> Frames.pack55aa(
                seq, cmd, Crypto.ecbEncrypt(key, if (needsHeader) versionHeader + payload else payload), key,
            )
            else -> {
                val sealed = Crypto.ecbEncrypt(key, payload)
                Frames.pack55aa(seq, cmd, if (needsHeader) versionHeader + sealed else sealed, null)
            }
        }
        seq++
        socket.getOutputStream().run { write(frame); flush() }
    }

    private fun decrypt(data: ByteArray) = try {
        Crypto.ecbDecrypt(key, data)
    } catch (_: GeneralSecurityException) {
        throw BadKeyException()
    }

    private fun identity() = JSONObject()
        .put("devId", id).put("uid", id).put("t", (System.currentTimeMillis() / 1000).toString())

    private fun JSONObject.bytes() = toString().toByteArray()

    private fun ByteArray.startsWith(prefix: ByteArray) = size >= prefix.size && copyOf(prefix.size).contentEquals(prefix)

    override fun close() = socket.close()

    private companion object {
        val SUPPORTED = setOf("3.2", "3.3", "3.4", "3.5")
        val QUERY_DPS = listOf("1", "2", "3", "4", "5", "20", "21", "22", "23", "24")
    }
}
