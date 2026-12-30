package fr.camarade.light.tuya

import android.system.ErrnoException
import android.system.OsConstants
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
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.EOFException
import java.io.IOException
import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.NoRouteToHostException
import java.net.Socket
import java.net.SocketException
import java.net.SocketTimeoutException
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
    private val onTrouble: (String) -> Unit = {},
    private val askEveryMs: Long = 2_000,
    /** Durée d'une coupure passée sous silence : l'app se reconnecte sans rien afficher. */
    private val graceMs: Long = 12_000,
) {
    private val pending = LinkedHashMap<String, Any>()
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private val seen = Channel<Unit>(Channel.CONFLATED)

    @Volatile
    private var lastCommandAt = 0L

    fun set(dps: Map<String, Any>) {
        if (dps.isEmpty()) return
        lastCommandAt = System.nanoTime()
        synchronized(pending) { pending.putAll(dps) }
        wake.trySend(Unit)
    }

    /** L'ampoule vient de s'annoncer sur le Wi-Fi : inutile d'attendre pour réessayer. */
    fun nudge() {
        seen.trySend(Unit)
    }

    suspend fun run() {
        var lostAt = 0L
        var failures = 0
        while (true) {
            val target = endpoint.filterNotNull().first()
            seen.tryReceive()
            try {
                session(target, dial(failures)) { failures = 0; lostAt = 0L }
            } catch (e: IOException) {
                currentCoroutineContext().ensureActive()
                onTrouble("${explain(e)}, ${target.ip}, protocole ${target.version}")
                val now = System.nanoTime()
                if (lostAt == 0L) lostAt = now
                if (e is BadKeyException) onLink(Link.BadKey)
                else if (now - lostAt >= graceMs * 1_000_000) {
                    synchronized(pending) { pending.clear() }
                    onLink(Link.Unreachable)
                }
            }
            delay(RETRY_MIN_MS)
            withTimeoutOrNull(RETRY_MS[failures.coerceAtMost(RETRY_MS.lastIndex)]) { seen.receive() }
            failures++
        }
    }

    /**
     * L'ampoule n'a qu'une place. Si notre connexion précédente s'est perdue sans adieu, elle la croit encore
     * ouverte et refuse la suivante. Revenir par le même port lui fait oublier l'ancienne ; un essai sur deux
     * part d'un port libre, au cas où le téléphone garderait le port habituel occupé.
     */
    private fun dial(failures: Int) = newSocket().also {
        if (failures % 2 == 0) runCatching {
            it.reuseAddress = true
            it.bind(InetSocketAddress(homePort))
        }
    }

    private val homePort = 20_000 + (id.hashCode() and 0x1FFF)

    private suspend fun session(target: Endpoint, socket: Socket, onReady: () -> Unit): Unit = withContext(Dispatchers.IO) {
        val session = Session(socket, id, localKey, target.version)
        coroutineScope {
            // Fermer le socket est le seul moyen d'interrompre une lecture bloquante.
            launch(Dispatchers.Unconfined) {
                try { awaitCancellation() } finally { session.close() }
            }
            session.open(target.ip, target.port)
            val answered = AtomicBoolean(false)
            // L'ampoule peut ignorer une demande tout en gardant la connexion ouverte.
            launch {
                repeat(MAX_ASKS) {
                    if (answered.get()) return@launch
                    session.query(otherForm = it % 2 == 1)
                    delay(askEveryMs)
                }
                if (!answered.get()) throw SilentException()
            }
            launch {
                while (isActive) {
                    delay(10_000)
                    session.heartbeat()
                }
            }
            // Un réglage fait pendant une courte coupure est envoyé dès le retour de l'ampoule.
            if (synchronized(pending) { pending.isNotEmpty() }) {
                lastCommandAt = System.nanoTime()
                wake.trySend(Unit)
            }
            launch {
                for (signal in wake) {
                    val batch = synchronized(pending) { LinkedHashMap(pending).also { pending.clear() } }
                    try {
                        if (batch.isNotEmpty()) session.set(batch)
                    } catch (e: IOException) {
                        synchronized(pending) { batch.forEach { (dp, value) -> pending.putIfAbsent(dp, value) } }
                        throw e
                    }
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

    private fun explain(e: IOException): String {
        // Android range presque tous les échecs dans ConnectException : seul le code système dit lequel.
        val code = generateSequence<Throwable>(e) { it.cause }.filterIsInstance<ErrnoException>().firstOrNull()
            ?.let { OsConstants.errnoName(it.errno) }
        return when {
            e is BadKeyException -> "Clé refusée"
            e is SilentException -> "Connectée mais muette"
            code == "EHOSTUNREACH" || e is NoRouteToHostException -> "Introuvable sur le Wi-Fi"
            code == "ECONNREFUSED" || "refused" in e.message.orEmpty() -> "Connexion refusée"
            e is SocketTimeoutException -> "Pas de réponse"
            e is ConnectException -> "Connexion impossible"
            e is EOFException || e is SocketException -> "Connexion coupée"
            else -> e.message ?: "Erreur réseau"
        } + if (code != null) " [$code]" else ""
    }

    private class SilentException : IOException()

    private companion object {
        const val RETRY_MIN_MS = 250L
        val RETRY_MS = longArrayOf(250, 750, 1_500, 2_500)
        const val MAX_ASKS = 4
        const val COMMAND_GAP_MS = 120L
        const val SETTLE_NS = 1_500_000_000L
    }
}
