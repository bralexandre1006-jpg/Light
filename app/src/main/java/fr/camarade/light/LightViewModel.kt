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
import fr.camarade.light.tuya.LampLink
import fr.camarade.light.tuya.Link
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.InetAddress
import java.net.Socket

data class Lamp(
    val id: String,
    val name: String,
    val link: Link = Link.Searching,
    val state: LampState = LampState(),
    val schema: Schema? = null,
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
)

class LightViewModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    private val connectivity = app.getSystemService(ConnectivityManager::class.java)
    private val wifi = app.getSystemService(WifiManager::class.java)

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui

    private var saved = Saved()
    private val endpoints = HashMap<String, MutableStateFlow<Endpoint?>>()
    private val links = HashMap<String, LampLink>()
    private var session: Job? = null
    private var visible = false

    @Volatile
    private var network: Network? = null

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            this@LightViewModel.network = network
            _ui.update { it.copy(onWifi = true) }
        }

        override fun onLost(network: Network) {
            if (this@LightViewModel.network == network) this@LightViewModel.network = null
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
        viewModelScope.launch {
            delay(1_500)
            _ui.update { it.copy(onWifi = network != null) }
        }
        if (!_ui.value.loading) connect()
    }

    fun onHidden() {
        visible = false
        session?.cancel()
        session = null
    }

    private fun showSaved() = _ui.update { ui ->
        ui.copy(
            loading = false,
            credentials = saved.credentials,
            lamps = saved.lamps.map { s -> ui.lamps.find { it.id == s.id }?.copy(name = s.name) ?: Lamp(s.id, s.name) },
        )
    }

    private fun connect() {
        session?.cancel()
        links.clear()
        if (saved.lamps.isEmpty()) return
        _ui.update { ui -> ui.copy(lamps = ui.lamps.map { it.copy(link = Link.Searching) }) }
        session = viewModelScope.launch {
            saved.lamps.forEach { lamp ->
                val endpoint = endpoints.getOrPut(lamp.id) { MutableStateFlow(lamp.endpoint) }
                val link = LampLink(
                    id = lamp.id,
                    localKey = lamp.localKey,
                    endpoint = endpoint,
                    newSocket = { Socket().also { s -> network?.let { runCatching { it.bindSocket(s) } } } },
                    onLink = { status -> edit(lamp.id) { if (it.link == status) it else it.copy(link = status) } },
                    onDps = { dps ->
                        edit(lamp.id) {
                            val schema = it.schema ?: Schema.detect(dps) ?: return@edit it
                            it.copy(schema = schema, state = schema.decode(it.state, dps, full = it.schema == null))
                        }
                    },
                )
                links[lamp.id] = link
                launch { link.run() }
            }
            launch { discover() }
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
        endpoints[id]?.value = endpoint
        if (lamp.endpoint == endpoint) return
        saved = saved.copy(lamps = saved.lamps.map { if (it.id == id) it.copy(endpoint = endpoint) else it })
        val snapshot = saved
        withContext(Dispatchers.IO) { store.save(snapshot) }
    }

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

    /** Applique un réglage aux ampoules joignables parmi [ids], affiché sans attendre leur réponse. */
    fun change(ids: Collection<String>, transform: (LampState) -> LampState) {
        _ui.value.lamps.filter { it.id in ids && it.ready }.forEach { lamp ->
            val next = transform(lamp.state)
            links[lamp.id]?.set(lamp.schema!!.changes(lamp.state, next))
            edit(lamp.id) { it.copy(state = next) }
        }
    }

    fun sync(credentials: Credentials, onDone: () -> Unit) {
        if (_ui.value.syncing) return
        _ui.update { it.copy(syncing = true, syncError = null) }
        viewModelScope.launch {
            try {
                val found = Cloud(credentials).lamps()
                saved = Saved(
                    credentials,
                    found.map { c -> SavedLamp(c.id, c.name, c.localKey, saved.lamps.find { it.id == c.id }?.endpoint) },
                )
                val snapshot = saved
                withContext(Dispatchers.IO) { store.save(snapshot) }
                showSaved()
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
}
