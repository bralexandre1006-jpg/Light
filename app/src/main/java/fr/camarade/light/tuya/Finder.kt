package fr.camarade.light.tuya

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.io.IOException
import java.net.Socket
import java.net.SocketTimeoutException

/** Cherche une ampoule adresse par adresse, quand la box lui en a donné une autre et que ses annonces n'arrivent pas. */
class Finder(private val newSocket: () -> Socket, private val port: Int = 6668) {
    private val pool = Dispatchers.IO.limitedParallelism(48)

    /** Seule l'ampoule qui possède [localKey] peut répondre de façon lisible : c'est elle qu'on reconnaît ainsi. */
    suspend fun find(id: String, localKey: String, versions: List<String>, hosts: List<String>): Endpoint? = coroutineScope {
        hosts.map { ip -> async(pool) { versions.firstOrNull { answers(ip, id, localKey, it) }?.let { Endpoint(ip, it, port) } } }
            .awaitAll().firstNotNullOfOrNull { it }
    }

    private fun answers(ip: String, id: String, localKey: String, version: String): Boolean = try {
        Session(newSocket(), id, localKey, version).use { session ->
            session.open(ip, port, connectMs = 2_500, readMs = 2_000)
            listOf(false, true).any { form ->
                session.query(form)
                try {
                    (1..4).any { session.readDps() != null }
                } catch (_: SocketTimeoutException) {
                    false
                }
            }
        }
    } catch (_: IOException) {
        false
    }
}
