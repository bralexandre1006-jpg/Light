package fr.camarade.light.tuya

import java.io.DataInputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.zip.CRC32
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

object Cmd {
    const val SESSION_START = 3
    const val SESSION_REPLY = 4
    const val SESSION_FINISH = 5
    const val CONTROL = 7
    const val HEARTBEAT = 9
    const val QUERY = 10
    const val CONTROL_NEW = 13
    const val QUERY_NEW = 16
    const val DISCOVER = 0x25

    val withoutVersionHeader = setOf(SESSION_START, SESSION_REPLY, SESSION_FINISH, HEARTBEAT, QUERY, QUERY_NEW, DISCOVER)
}

class Frame(val cmd: Int, val payload: ByteArray)

class BadKeyException : IOException("clé locale refusée")

object Crypto {
    private val random = SecureRandom()

    val udpKey: ByteArray = MessageDigest.getInstance("MD5").digest("yGAdlopoPVldABfn".toByteArray())

    fun nonce(size: Int) = ByteArray(size).also(random::nextBytes)

    fun ecbEncrypt(key: ByteArray, data: ByteArray, pad: Boolean = true): ByteArray =
        ecb(Cipher.ENCRYPT_MODE, key, data, pad)

    fun ecbDecrypt(key: ByteArray, data: ByteArray): ByteArray = ecb(Cipher.DECRYPT_MODE, key, data, true)

    private fun ecb(mode: Int, key: ByteArray, data: ByteArray, pad: Boolean): ByteArray =
        Cipher.getInstance(if (pad) "AES/ECB/PKCS5Padding" else "AES/ECB/NoPadding").run {
            init(mode, SecretKeySpec(key, "AES"))
            doFinal(data)
        }

    fun gcm(mode: Int, key: ByteArray, iv: ByteArray, data: ByteArray, aad: ByteArray? = null): ByteArray =
        Cipher.getInstance("AES/GCM/NoPadding").run {
            init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
            if (aad != null) updateAAD(aad)
            doFinal(data)
        }

    fun hmac(key: ByteArray, data: ByteArray): ByteArray =
        Mac.getInstance("HmacSHA256").run {
            init(SecretKeySpec(key, "HmacSHA256"))
            doFinal(data)
        }
}

object Frames {
    private const val PREFIX_55AA = 0x000055AA
    private const val SUFFIX_55AA = 0x0000AA55
    private const val PREFIX_6699 = 0x00006699
    private const val SUFFIX_6699 = 0x00009966
    private const val MAX_LENGTH = 65_536

    fun pack55aa(seq: Int, cmd: Int, payload: ByteArray, hmacKey: ByteArray?): ByteArray {
        val checksumSize = if (hmacKey != null) 32 else 4
        val body = ByteBuffer.allocate(16 + payload.size)
            .putInt(PREFIX_55AA).putInt(seq).putInt(cmd).putInt(payload.size + checksumSize + 4)
            .put(payload).array()
        val checksum = checksum(body, hmacKey)
        return ByteBuffer.allocate(body.size + checksum.size + 4).put(body).put(checksum).putInt(SUFFIX_55AA).array()
    }

    fun pack6699(seq: Int, cmd: Int, payload: ByteArray, key: ByteArray): ByteArray {
        val iv = Crypto.nonce(12)
        val header = ByteBuffer.allocate(18)
            .putInt(PREFIX_6699).putShort(0).putInt(seq).putInt(cmd).putInt(12 + payload.size + 16).array()
        val sealed = Crypto.gcm(Cipher.ENCRYPT_MODE, key, iv, payload, header.copyOfRange(4, 18))
        return ByteBuffer.allocate(18 + 12 + sealed.size + 4)
            .put(header).put(iv).put(sealed).putInt(SUFFIX_6699).array()
    }

    /** [key] vérifie le HMAC (3.4) ou déchiffre le GCM (3.5) ; null pour le CRC simple (3.3). */
    fun read(input: DataInputStream, key: ByteArray?): Frame {
        var prefix = input.readInt()
        while (prefix != PREFIX_55AA && prefix != PREFIX_6699) {
            prefix = (prefix shl 8) or input.readUnsignedByte()
        }
        return if (prefix == PREFIX_55AA) read55aa(input, key) else read6699(input, key ?: throw BadKeyException())
    }

    private fun read55aa(input: DataInputStream, hmacKey: ByteArray?): Frame {
        val seq = input.readInt()
        val cmd = input.readInt()
        val length = input.readInt()
        val trailer = if (hmacKey != null) 36 else 8
        if (length !in trailer..MAX_LENGTH) throw IOException("trame invalide")
        val rest = ByteArray(length).also(input::readFully)
        val payload = rest.copyOf(length - trailer)
        val body = ByteBuffer.allocate(16 + payload.size)
            .putInt(PREFIX_55AA).putInt(seq).putInt(cmd).putInt(length).put(payload).array()
        if (!checksum(body, hmacKey).contentEquals(rest.copyOfRange(length - trailer, length - 4))) {
            throw if (hmacKey != null) BadKeyException() else IOException("somme de contrôle invalide")
        }
        return Frame(cmd, stripReturnCode(payload))
    }

    private fun read6699(input: DataInputStream, key: ByteArray): Frame {
        val header = ByteArray(14).also(input::readFully)
        val fields = ByteBuffer.wrap(header)
        val cmd = fields.getInt(6)
        val length = fields.getInt(10)
        if (length !in 28..MAX_LENGTH) throw IOException("trame invalide")
        val rest = ByteArray(length + 4).also(input::readFully)
        val payload = try {
            Crypto.gcm(Cipher.DECRYPT_MODE, key, rest.copyOf(12), rest.copyOfRange(12, length), header)
        } catch (_: java.security.GeneralSecurityException) {
            throw BadKeyException()
        }
        return Frame(cmd, stripReturnCode(payload))
    }

    // Le code retour (4 octets, < 256) est présent ou non selon le firmware et la commande.
    private fun stripReturnCode(p: ByteArray): ByteArray =
        if (p.size >= 4 && p[0] == ZERO && p[1] == ZERO && p[2] == ZERO) p.copyOfRange(4, p.size) else p

    private const val ZERO: Byte = 0

    private fun checksum(body: ByteArray, hmacKey: ByteArray?): ByteArray =
        if (hmacKey != null) Crypto.hmac(hmacKey, body)
        else ByteBuffer.allocate(4).putInt(CRC32().apply { update(body) }.value.toInt()).array()
}
