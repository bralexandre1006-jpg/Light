package fr.camarade.light.tuya

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress

/** Écoute les annonces UDP des appareils Tuya sur le Wi-Fi. */
class Discovery(
    private val prepare: (DatagramSocket) -> Unit,
    private val localAddress: () -> LocalAddress?,
    private val onFound: (id: String, endpoint: Endpoint) -> Unit,
) {
    data class LocalAddress(val ip: String, val broadcast: InetAddress)

    suspend fun run() = withContext(Dispatchers.IO) {
        launch { listen(6666) }
        launch { listen(6667) }
        launch { listen(7000) }
        // Les ampoules 3.5 ne s'annoncent que si on les appelle.
        while (isActive) {
            runCatching { call() }
            delay(6_000)
        }
    }

    private fun call() {
        val address = localAddress() ?: return
        val body = JSONObject().put("from", "app").put("ip", address.ip).toString().toByteArray()
        val frame = Frames.pack6699(0, Cmd.DISCOVER, body, Crypto.udpKey)
        DatagramSocket().use {
            prepare(it)
            it.broadcast = true
            it.send(DatagramPacket(frame, frame.size, address.broadcast, 7000))
        }
    }

    private suspend fun listen(port: Int) {
        while (true) {
            try {
                coroutineScope {
                    val socket = DatagramSocket(null)
                    launch(Dispatchers.Unconfined) {
                        try { awaitCancellation() } finally { socket.close() }
                    }
                    socket.reuseAddress = true
                    socket.bind(InetSocketAddress(port))
                    val packet = DatagramPacket(ByteArray(4096), 4096)
                    while (isActive) {
                        packet.length = 4096
                        socket.receive(packet)
                        parse(packet.data.copyOf(packet.length))?.let { (id, endpoint) -> onFound(id, endpoint) }
                    }
                }
            } catch (_: IOException) {
                delay(3_000)
            }
        }
    }

    companion object {
        fun parse(packet: ByteArray): Pair<String, Endpoint>? = runCatching {
            val payload = Frames.read(DataInputStream(ByteArrayInputStream(packet)), if (packet[2] == 0x66.toByte()) Crypto.udpKey else null).payload
            val clear = if (payload.first() == '{'.code.toByte()) payload else Crypto.ecbDecrypt(Crypto.udpKey, payload)
            val json = JSONObject(clear.toString(Charsets.UTF_8).trimEnd('\u0000'))
            json.getString("gwId") to Endpoint(json.getString("ip"), json.getString("version"))
        }.getOrNull()
    }
}
