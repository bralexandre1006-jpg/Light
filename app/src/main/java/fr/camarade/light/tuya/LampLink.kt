package fr.camarade.light.tuya

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean

data class Endpoint(val ip: String, val version: String, val port: Int = 6668)

enum class Link { Searching, Connected, Unreachable, BadKey }

/** Garde une ampoule connectée et regroupe les commandes rapprochées (glisser sur la roue). */
class LampLink(
    private val id: String,
    private val localKey: String,
    private val endpoint: StateFlow<Endpoint?>,
    private val newSocket: () -> Socket,
    private val onLink: (Link) -> Unit,
    /** Renvoie faux tant que l'état reçu ne suffit pas à piloter l'ampoule. */
    private val onDps: (JSONObject) -> Boolean,
    private val askEveryMs: Long = 2_000,
) {
    private val pending = LinkedHashMap<String, Any>()
    private val wake = Channel<Unit>(Channel.CONFLATED)

    @Volatile
    private var lastCommandAt = 0L

    fun set(dps: Map<String, Any>) {
        if (dps.isEmpty()) return
        lastCommandAt = System.nanoTime()
        synchronized(pending) { pending.putAll(dps) }
        wake.trySend(Unit)
    }

    suspend fun run() {
        var failures = 0
        while (true) {
            val target = endpoint.filterNotNull().first()
            try {
                session(target) { failures = 0 }
            } catch (e: IOException) {
                currentCoroutineContext().ensureActive()
                onLink(if (e is BadKeyException) Link.BadKey else Link.Unreachable)
            }
            delay(RETRY_MS[failures.coerceAtMost(RETRY_MS.lastIndex)])
            failures++
        }
    }

    private suspend fun session(target: Endpoint, onReady: () -> Unit): Unit = withContext(Dispatchers.IO) {
        val session = Session(newSocket(), id, localKey, target.version)
        coroutineScope {
            // Fermer le socket est le seul moyen d'interrompre une lecture bloquante.
            launch(Dispatchers.Unconfined) {
                try { awaitCancellation() } finally { session.close() }
            }
            synchronized(pending) { pending.clear() }
            session.open(target.ip, target.port)
            val answered = AtomicBoolean(false)
            // L'ampoule peut ignorer une demande tout en gardant la connexion ouverte.
            launch {
                repeat(MAX_ASKS) {
                    if (answered.get()) return@launch
                    session.query()
                    delay(askEveryMs)
                }
                if (!answered.get()) throw IOException("aucun état reçu")
            }
            launch {
                while (isActive) {
                    delay(10_000)
                    session.heartbeat()
                }
            }
            launch {
                for (signal in wake) {
                    val batch = synchronized(pending) { LinkedHashMap(pending).also { pending.clear() } }
                    if (batch.isNotEmpty()) session.set(batch)
                    delay(COMMAND_GAP_MS)
                }
            }
            launch {
                var synced = lastCommandAt
                while (isActive) {
                    delay(500)
                    if (lastCommandAt != synced && settled()) {
                        synced = lastCommandAt
                        session.query()
                    }
                }
            }
            while (isActive) {
                val dps = session.readDps() ?: continue
                onLink(Link.Connected)
                // Les échos d'une commande en cours feraient sauter le curseur sous le doigt.
                if (settled() && onDps(dps)) {
                    answered.set(true)
                    onReady()
                }
            }
        }
    }

    private fun settled() = lastCommandAt == 0L || System.nanoTime() - lastCommandAt > SETTLE_NS

    private companion object {
        val RETRY_MS = longArrayOf(1_000, 2_000, 5_000, 10_000)
        const val MAX_ASKS = 4
        const val COMMAND_GAP_MS = 120L
        const val SETTLE_NS = 1_500_000_000L
    }
}
