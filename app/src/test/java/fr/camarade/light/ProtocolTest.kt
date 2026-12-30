package fr.camarade.light

import fr.camarade.light.tuya.BadKeyException
import fr.camarade.light.tuya.Cloud
import fr.camarade.light.tuya.Cmd
import fr.camarade.light.tuya.Credentials
import fr.camarade.light.tuya.Crypto
import fr.camarade.light.tuya.Discovery
import fr.camarade.light.tuya.Endpoint
import fr.camarade.light.tuya.Finder
import fr.camarade.light.tuya.Frames
import fr.camarade.light.tuya.LampLink
import fr.camarade.light.tuya.Link
import fr.camarade.light.tuya.Region
import fr.camarade.light.tuya.Session
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.DataInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class ProtocolTest {
    // LIGHT_FAKE_BULBS="3.3=17033,3.4=17034,3.5=17035", servies par tools/fake_bulb.py
    private val bulbs = System.getenv("LIGHT_FAKE_BULBS").orEmpty().split(",").filter { "=" in it }
        .map { it.split("=").let { (v, p) -> Endpoint("127.0.0.1", v, p.toInt()) } }
    private val key = "0123456789abcdef"

    @Test
    fun `pilote une ampoule de chaque version`() = runBlocking {
        assumeTrue(bulbs.isNotEmpty())
        for (bulb in bulbs) {
            val links = CopyOnWriteArrayList<Link>()
            val received = CopyOnWriteArrayList<JSONObject>()
            val link = LampLink("bulb", key, MutableStateFlow(bulb), ::Socket, links::add, received::add)
            val job = launch(Dispatchers.IO) { link.run() }
            withTimeout(5_000) { while (received.isEmpty()) delay(20) }
            assertEquals(bulb.version, 505, received[0].getInt("22"))
            repeat(30) { link.set(mapOf("21" to "colour", "24" to "%04x03e803e8".format(it))); delay(10) }
            withTimeout(6_000) { while (received.last().optString("24") != "001d03e803e8") delay(20) }
            assertEquals(setOf(Link.Connected), links.toSet())
            withTimeout(3_000) { job.cancel(); job.join() }
        }
    }

    /** Ampoule 3.3 qui garde la connexion ouverte mais n'envoie son état qu'à partir de la demande n° [from]. */
    private fun shyBulb(from: Int, check: suspend (Endpoint, asks: AtomicInteger, connections: AtomicInteger) -> Unit) {
        val asks = AtomicInteger()
        val connections = AtomicInteger()
        ServerSocket(0).use { server ->
            thread(isDaemon = true) {
                while (true) runCatching {
                    server.accept().use { socket ->
                        connections.incrementAndGet()
                        val input = DataInputStream(socket.getInputStream())
                        while (true) {
                            val cmd = Frames.read(input, null).cmd
                            if ((cmd != Cmd.QUERY && cmd != Cmd.CONTROL_NEW) || asks.incrementAndGet() < from) continue
                            val state = Crypto.ecbEncrypt(key.toByteArray(), """{"dps":{"20":true,"22":505}}""".toByteArray())
                            socket.getOutputStream().write(Frames.pack55aa(1, cmd, state, null))
                        }
                    }
                }.onFailure { if (server.isClosed) return@thread }
            }
            runBlocking { check(Endpoint("127.0.0.1", "3.3", server.localPort), asks, connections) }
        }
    }

    @Test
    fun `redemande son etat a une ampoule muette`() = listOf(3 to 1, 6 to 2).forEach { (from, expected) ->
        shyBulb(from) { endpoint, asks, connections ->
            val received = CopyOnWriteArrayList<JSONObject>()
            val link = LampLink("bulb", key, MutableStateFlow(endpoint), ::Socket, {}, received::add, askEveryMs = 150)
            coroutineScope {
                val job = launch(Dispatchers.IO) { link.run() }
                withTimeout(5_000) { while (received.isEmpty()) delay(20) }
                delay(500)
                assertEquals(from, asks.get())
                assertEquals(expected, connections.get())
                job.cancel()
            }
        }
    }

    /** Ampoule 3.3 dont [drop] décide, connexion par connexion, si elle raccroche aussitôt. */
    private fun flakyBulb(drop: (Int) -> Boolean, host: String = "127.0.0.1", check: suspend (Endpoint, commands: List<String>, hangUp: () -> Unit) -> Unit) {
        val commands = CopyOnWriteArrayList<String>()
        val current = AtomicReference<Socket>()
        ServerSocket(0, 50, InetAddress.getByName(host)).use { server ->
            thread(isDaemon = true) {
                var count = 0
                while (true) runCatching {
                    server.accept().use { socket ->
                        if (drop(++count)) return@use
                        current.set(socket)
                        val input = DataInputStream(socket.getInputStream())
                        while (true) {
                            val frame = Frames.read(input, null)
                            if (frame.cmd == Cmd.CONTROL) {
                                val body = frame.payload.copyOfRange(15, frame.payload.size)
                                commands += Crypto.ecbDecrypt(key.toByteArray(), body).toString(Charsets.UTF_8)
                            } else {
                                val state = Crypto.ecbEncrypt(key.toByteArray(), """{"dps":{"20":true,"22":505}}""".toByteArray())
                                socket.getOutputStream().write(Frames.pack55aa(1, frame.cmd, state, null))
                            }
                        }
                    }
                }.onFailure { if (server.isClosed) return@thread }
            }
            runBlocking { check(Endpoint(host, "3.3", server.localPort), commands) { current.get().close() } }
        }
    }

    @Test
    fun `traverse une courte coupure sans la montrer`() = flakyBulb({ it in listOf(1, 2, 4, 5) }) { endpoint, commands, hangUp ->
        val links = CopyOnWriteArrayList<Link>()
        val troubles = CopyOnWriteArrayList<String>()
        val received = CopyOnWriteArrayList<JSONObject>()
        val link = LampLink("bulb", key, MutableStateFlow(endpoint), ::Socket, links::add, received::add, troubles::add)
        coroutineScope {
            val job = launch(Dispatchers.IO) { link.run() }
            withTimeout(6_000) { while (received.isEmpty()) delay(20) }
            assertEquals(2, troubles.size)
            hangUp()
            withTimeout(2_000) { while (troubles.size < 3) delay(5) }
            link.set(mapOf("20" to false))
            withTimeout(8_000) { while (commands.isEmpty()) delay(20) }
            assertEquals(false, JSONObject(commands.single()).getJSONObject("dps").getBoolean("20"))
            assertEquals(setOf(Link.Connected), links.toSet())
            job.cancel()
        }
    }

    @Test
    fun `revient par le meme port pour liberer sa place`() {
        val ports = CopyOnWriteArrayList<Int>()
        val fresh = { object : Socket() {
            override fun connect(to: SocketAddress, timeout: Int) { super.connect(to, timeout); ports += localPort }
        } }
        flakyBulb({ false }) { endpoint, _, _ ->
            repeat(3) { round ->
                val links = CopyOnWriteArrayList<Link>()
                val link = LampLink("bulb", key, MutableStateFlow(endpoint), fresh, links::add, { true })
                coroutineScope {
                    val job = launch(Dispatchers.IO) { link.run() }
                    withTimeout(3_000) { while (links.isEmpty()) delay(10) }
                    assertEquals(round + 1, ports.size)
                    job.cancel()
                }
            }
            assertEquals(1, ports.toSet().size)
        }
    }

    @Test
    fun `retrouve une ampoule qui a change d adresse`() = flakyBulb({ false }, "127.0.0.77") { endpoint, _, _ ->
        val finder = Finder(::Socket, endpoint.port)
        val hosts = (1..254).map { "127.0.0.$it" }
        assertEquals(endpoint, finder.find("bulb", key, listOf("3.3"), hosts))
        assertEquals(null, finder.find("bulb", "fedcba9876543210", listOf("3.3"), hosts))
    }

    @Test
    fun `finit par signaler une ampoule absente puis la retrouve`() {
        var absent = true
        flakyBulb({ absent }) { endpoint, _, _ ->
            val links = CopyOnWriteArrayList<Link>()
            val link = LampLink("bulb", key, MutableStateFlow(endpoint), ::Socket, links::add, { true }, graceMs = 800)
            coroutineScope {
                val job = launch(Dispatchers.IO) { link.run() }
                withTimeout(6_000) { while (links.isEmpty()) delay(20) }
                assertEquals(Link.Unreachable, links.first())
                absent = false
                link.nudge()
                withTimeout(1_500) { while (links.last() != Link.Connected) delay(20) }
                job.cancel()
            }
        }
    }

    @Test
    fun `signale une mauvaise cle`() {
        assumeTrue(bulbs.isNotEmpty())
        for (bulb in bulbs.filter { it.version != "3.3" }) {
            Session(Socket(), "bulb", "ffffffffffffffff", bulb.version).use {
                val error = assertThrows(java.io.IOException::class.java) { it.open(bulb.ip, bulb.port) }
                println("${bulb.version} mauvaise clé -> $error")
            }
        }
        Session(Socket(), "bulb", "courte", "3.3").use {
            assertThrows(BadKeyException::class.java) { it.open("127.0.0.1") }
        }
    }

    @Test
    fun `lit les annonces UDP`() {
        val fixtures = javaClass.getResource("/udp.txt")!!.readText().trim().lines()
        assertEquals(2, fixtures.size)
        fixtures.forEach { line ->
            val (version, hex) = line.split(" ")
            val packet = hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
            assertEquals("abc" to Endpoint("192.168.1.42", version), Discovery.parse(packet))
        }
        assertEquals(null, Discovery.parse(ByteArray(40)))
    }

    @Test
    fun `signe comme tinytuya`() {
        val c = Credentials("id123", "secret456", Region.CentralEurope)
        assertEquals(
            javaClass.getResource("/sign.txt")!!.readText().trim(),
            Cloud.sign(c, "1700000000000", "tok", "/v1.0/iot-01/associated-users/devices?size=50"),
        )
    }

    @Test
    fun `traduit les etats dans les deux numerotations`() {
        val full = JSONObject("""{"20":true,"21":"colour","22":505,"23":500,"24":"00f003e801f4"}""")
        assertEquals(Schema.Modern, Schema.detect(full))
        val blue = Schema.Modern.decode(LampState(), full, true)
        assertEquals(LampState(true, true, 240f, 1f, 0.5f, 0.5f, true), blue)
        assertEquals(mapOf("20" to false), Schema.Modern.changes(blue, blue.copy(on = false)))
        assertEquals(mapOf("24" to "000003e801f4"), Schema.Modern.changes(blue, blue.copy(hue = 0f)))
        assertEquals(mapOf("21" to "white", "22" to 505, "23" to 500), Schema.Modern.changes(blue, blue.copy(colour = false)))

        val old = JSONObject("""{"1":true,"2":"colour","3":255,"5":"0000ff00f0ffff"}""")
        val state = Schema.Legacy.decode(LampState(), old, true)
        assertEquals(240f, state.hue)
        assertTrue(!state.hasWarmth)
        assertEquals("ff00000000ffff", Schema.Legacy.changes(state, state.copy(hue = 0f))["5"])
        assertEquals(0x0000ff, hsvToRgb(240f, 1f, 1f))
        assertEquals(0xffff00, hsvToRgb(60f, 1f, 1f))
    }

    @Test
    fun `conserve les donnees enregistrees`() {
        val saved = Saved(
            Credentials("a", "b", Region.WesternEurope),
            listOf(SavedLamp("1", "Salon", "k<&'\"", Endpoint("10.0.0.2", "3.5")), SavedLamp("2", "Bureau", "k", renamed = true)),
            Scene.defaults.take(2), linked = false,
        )
        assertEquals(saved, Store.decode(JSONObject(Store.encode(saved).toString())))
    }

    @Test
    fun `relit les donnees de la version 0_1`() {
        val old = Store.decode(JSONObject("""{"lamps":[{"id":"1","name":"Salon","key":"k"}]}"""))
        assertEquals(Saved(null, listOf(SavedLamp("1", "Salon", "k"))), old)
        assertEquals(Scene.defaults, old.scenes)
    }

    @Test
    fun `une ambiance donne sa couleur a chaque ampoule`() {
        val ocean = Scene.defaults.first { it.id == "ocean" }
        val start = LampState(on = false)
        assertEquals("00e103e801f4", Schema.Modern.changes(start, ocean.lookFor(0).applyTo(start))["24"])
        assertEquals("00b203e801f4", Schema.Modern.changes(start, ocean.lookFor(1).applyTo(start))["24"])
        val reading = Scene.defaults.first { it.id == "lecture" }
        assertEquals(reading.lookFor(0), reading.lookFor(1))
    }
}
