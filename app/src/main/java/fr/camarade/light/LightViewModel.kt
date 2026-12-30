package fr.camarade.light

import android.app.Application
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import fr.camarade.light.tuya.Cloud
import fr.camarade.light.tuya.CloudException
import fr.camarade.light.tuya.Credentials
import fr.camarade.light.tuya.Discovery
import fr.camarade.light.tuya.Endpoint
import fr.camarade.light.tuya.Finder
import fr.camarade.light.tuya.LampLink
import fr.camarade.light.tuya.Link
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.Inet4Address
import java.net.InetAddress
import java.net.Socket
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class Lamp(
    val id: String,
    val name: String,
    val link: Link = Link.Searching,
    val state: LampState = LampState(),
    val schema: Schema? = null,
    /** Dernière coupure, gardée après le retour de l'ampoule pour pouvoir la comprendre. */
    val trouble: String? = null,
) {
    val ready get() = link == Link.Connected && schema != null
}

data class UiState(
    val loading: Boolean = true,
    val lamps: List<Lamp> = emptyList(),
    val credentials: Credentials? = null,
    val onWifi: Boolean = true,
    val syncing: Boolean = false,
    val syncError: String? = null,
    val scenes: List<Scene> = emptyList(),
    val activeScene: String? = null,
    val linked: Boolean = true,
    val selected: String? = null,
) {
    /** Les ampoules que les commandes pilotent : toutes si elles sont reliées, sinon celle choisie. */
    val targets: List<Lamp>
        get() = if (linked) lamps else listOfNotNull(lamps.find { it.id == selected } ?: lamps.firstOrNull())
}

class LightViewModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    private val connectivity = app.getSystemService(ConnectivityManager::class.java)
    private val wifi = app.getSystemService(WifiManager::class.java)

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui

    private var saved = Saved()
    private val saving = Mutex()
    private val endpoints = HashMap<String, MutableStateFlow<Endpoint?>>()
    private val heardAt = ConcurrentHashMap<String, Long>()
    private val links = ConcurrentHashMap<String, LampLink>()
    private var session: Job? = null
    private var blinking: Job? = null
    private var leaving: Job? = null
    private var visible = false

    private val wifiNetwork = MutableStateFlow<Network?>(null)
    private val network get() = wifiNetwork.value

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            wifiNetwork.value = network
            links.values.toList().forEach { it.nudge() }
            _ui.update { it.copy(onWifi = true) }
        }

        override fun onLost(network: Network) {
            wifiNetwork.compareAndSet(network, null)
            _ui.update { it.copy(onWifi = this@LightViewModel.network != null) }
        }
    }

    init {
        // Le Wi-Fi reste utilisé même sans Internet, quand Android préfère la 4G/5G.
        val request = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build()
        connectivity.registerNetworkCallback(request, networkCallback)
        viewModelScope.launch {
            saved = withContext(Dispatchers.IO) { store.load() }
            showSaved()
            if (visible) connect()
        }
    }

    fun onVisible() {
        visible = true
        leaving?.cancel()
        viewModelScope.launch {
            delay(1_500)
            _ui.update { it.copy(onWifi = network != null) }
        }
        if (!_ui.value.loading && session?.isActive != true) connect()
    }

    fun onHidden() {
        visible = false
        // Le temps que le dernier réglage arrive ; un aller-retour rapide garde la même connexion.
        leaving = viewModelScope.launch {
            delay(1_000)
            session?.cancel()
        }
    }

    private fun showSaved() = _ui.update { ui ->
        ui.copy(
            loading = false,
            credentials = saved.credentials,
            scenes = saved.scenes,
            linked = saved.linked,
            lamps = saved.lamps.map { s -> ui.lamps.find { it.id == s.id }?.copy(name = s.name) ?: Lamp(s.id, s.name) },
        )
    }

    private fun connect() {
        val previous = session
        previous?.cancel()
        links.clear()
        if (saved.lamps.isEmpty()) return
        _ui.update { ui -> ui.copy(lamps = ui.lamps.map { it.copy(link = Link.Searching) }) }
        session = viewModelScope.launch {
            // Certaines ampoules n'acceptent qu'une connexion : l'ancienne doit être fermée avant d'ouvrir la suivante.
            previous?.join()
            // Sans le Wi-Fi, la première tentative partirait par la 4G/5G et échouerait.
            withTimeoutOrNull(2_000) { wifiNetwork.filterNotNull().first() }
            saved.lamps.forEach { lamp ->
                val endpoint = endpoints.getOrPut(lamp.id) { MutableStateFlow(lamp.endpoint) }
                val link = LampLink(
                    id = lamp.id,
                    localKey = lamp.localKey,
                    endpoint = endpoint,
                    newSocket = { Socket().also { s -> network?.let { runCatching { it.bindSocket(s) } } } },
                    onLink = { status -> edit(lamp.id) { if (it.link == status) it else it.copy(link = status) } },
                    onTrouble = { reason -> edit(lamp.id) { it.copy(trouble = "$reason, à ${LocalTime.now().format(CLOCK)}. ${heard(lamp.id)}") } },
                    onDps = { dps ->
                        edit(lamp.id) {
                            val schema = it.schema ?: Schema.detect(dps) ?: return@edit it
                            it.copy(schema = schema, state = schema.decode(it.state, dps, full = it.schema == null))
                        }
                        _ui.value.lamps.any { it.id == lamp.id && it.schema != null }
                    },
                )
                links[lamp.id] = link
                launch { link.run() }
            }
            launch { discover() }
            launch { searchLost() }
        }
    }

    private suspend fun discover() {
        val lock = wifi.createMulticastLock("light").apply { setReferenceCounted(false) }
        try {
            lock.acquire()
            Discovery(
                prepare = { socket -> network?.let { runCatching { it.bindSocket(socket) } } },
                localAddress = ::localAddress,
                onFound = { id, endpoint -> viewModelScope.launch { remember(id, endpoint) } },
            ).run()
        } finally {
            lock.release()
        }
    }

    private suspend fun remember(id: String, endpoint: Endpoint) {
        val lamp = saved.lamps.find { it.id == id } ?: return
        heardAt[id] = System.nanoTime()
        endpoints[id]?.value = endpoint
        links[id]?.nudge()
        if (lamp.endpoint != endpoint) editSaved(id) { it.copy(endpoint = endpoint) }
    }

    private fun heard(id: String) = heardAt[id]
        ?.let { "Dernier signe de vie il y a ${(System.nanoTime() - it) / 1_000_000_000} s." } ?: "Aucun signe de vie reçu."

    /** Une ampoule muette a peut-être changé d'adresse : on la cherche sur tout le réseau. */
    private suspend fun searchLost() {
        val finder = Finder({ Socket().also { s -> network?.let { runCatching { it.bindSocket(s) } } } })
        delay(5_000)
        while (true) {
            val lamps = _ui.value.lamps
            val busy = lamps.filter { it.link == Link.Connected && it.trouble == null }.mapNotNull { endpoints[it.id]?.value?.ip }
            val lost = lamps.filter { it.link == Link.Searching || it.link == Link.Unreachable }
            for (lamp in lost) {
                val known = saved.lamps.find { it.id == lamp.id } ?: continue
                val mine = localAddress()?.ip ?: break
                val prefix = mine.substringBeforeLast('.')
                val hosts = (1..254).map { "$prefix.$it" } - mine - busy.toSet()
                val versions = known.endpoint?.let { listOf(it.version) } ?: listOf("3.3", "3.5", "3.4")
                finder.find(known.id, known.localKey, versions, hosts)?.let { remember(known.id, it) }
            }
            delay(if (lost.isEmpty()) 5_000 else 20_000)
        }
    }

    private suspend fun persist(next: Saved) {
        saved = next
        showSaved()
        saving.withLock { withContext(Dispatchers.IO) { store.save(saved) } }
    }

    private suspend fun editSaved(id: String, change: (SavedLamp) -> SavedLamp) =
        persist(saved.copy(lamps = saved.lamps.map { if (it.id == id) change(it) else it }))

    private fun localAddress(): Discovery.LocalAddress? {
        val link = connectivity.getLinkProperties(network ?: return null) ?: return null
        val address = link.linkAddresses.firstOrNull { it.address is Inet4Address } ?: return null
        val bytes = address.address.address
        for (bit in address.prefixLength until 32) {
            bytes[bit / 8] = (bytes[bit / 8].toInt() or (0x80 shr (bit % 8))).toByte()
        }
        return Discovery.LocalAddress(address.address.hostAddress ?: return null, InetAddress.getByAddress(bytes))
    }

    private fun edit(id: String, change: (Lamp) -> Lamp) =
        _ui.update { ui -> ui.copy(lamps = ui.lamps.map { if (it.id == id) change(it) else it }) }

    /** Applique un réglage aux ampoules pilotées, affiché sans attendre leur réponse. */
    fun change(transform: (LampState) -> LampState) {
        _ui.update { it.copy(activeScene = null) }
        _ui.value.targets.forEach { apply(it, transform(it.state)) }
    }

    private fun apply(lamp: Lamp, next: LampState) {
        if (!lamp.ready) return
        links[lamp.id]?.set(lamp.schema!!.changes(lamp.state, next))
        edit(lamp.id) { it.copy(state = next) }
    }

    fun play(scene: Scene) {
        _ui.value.lamps.forEachIndexed { i, lamp -> apply(lamp, scene.lookFor(i).applyTo(lamp.state)) }
        _ui.update { it.copy(activeScene = scene.id) }
    }

    /** Crée une ambiance avec les couleurs actuelles, ou remplace celles de [id]. */
    fun saveScene(id: String?, name: String, recapture: Boolean) {
        val looks = _ui.value.lamps.map { Look(it.state) }
        val scene = saved.scenes.find { it.id == id }
        val next = when {
            scene == null -> Scene(UUID.randomUUID().toString(), name, looks)
            recapture -> scene.copy(name = name, looks = looks)
            else -> scene.copy(name = name)
        }
        val scenes = if (scene == null) saved.scenes + next else saved.scenes.map { if (it.id == id) next else it }
        viewModelScope.launch { persist(saved.copy(scenes = scenes)) }
        if (scene == null || recapture) _ui.update { it.copy(activeScene = next.id) }
    }

    fun deleteScene(id: String) {
        viewModelScope.launch { persist(saved.copy(scenes = saved.scenes.filter { it.id != id })) }
    }

    fun link(linked: Boolean, selected: String? = _ui.value.selected) {
        _ui.update { it.copy(selected = selected) }
        if (saved.linked != linked) viewModelScope.launch { persist(saved.copy(linked = linked)) }
    }

    fun rename(id: String, name: String) {
        viewModelScope.launch { editSaved(id) { it.copy(name = name, renamed = true) } }
    }

    /** Fait clignoter l'ampoule pour la repérer, puis lui rend son état. */
    fun identify(id: String) {
        if (blinking?.isActive == true) return
        val lamp = _ui.value.lamps.find { it.id == id && it.ready } ?: return
        blinking = viewModelScope.launch {
            val before = lamp.state.on
            repeat(3) {
                setPower(id, !before)
                delay(600)
                setPower(id, before)
                delay(600)
            }
        }
    }

    private fun setPower(id: String, on: Boolean) {
        _ui.value.lamps.find { it.id == id }?.let { apply(it, it.state.copy(on = on)) }
    }

    fun sync(credentials: Credentials, onDone: () -> Unit) {
        if (_ui.value.syncing) return
        _ui.update { it.copy(syncing = true, syncError = null) }
        viewModelScope.launch {
            try {
                // L'ordre connu est gardé : les numéros et les ambiances en dépendent.
                val order = saved.lamps.map { it.id }
                val found = Cloud(credentials).lamps()
                    .sortedBy { c -> order.indexOf(c.id).let { if (it < 0) order.size else it } }
                persist(saved.copy(credentials = credentials, lamps = found.map { c ->
                    val known = saved.lamps.find { it.id == c.id }
                    SavedLamp(
                        c.id, if (known?.renamed == true) known.name else c.name, c.localKey,
                        known?.endpoint, known?.renamed == true,
                    )
                }))
                if (visible) connect()
                onDone()
            } catch (e: CloudException) {
                _ui.update { it.copy(syncError = e.message) }
            } finally {
                _ui.update { it.copy(syncing = false) }
            }
        }
    }

    override fun onCleared() = connectivity.unregisterNetworkCallback(networkCallback)

    private companion object {
        val CLOCK: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    }
}
