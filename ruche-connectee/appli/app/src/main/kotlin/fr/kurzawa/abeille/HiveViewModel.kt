package fr.kurzawa.abeille

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class BluetoothStatus { Unsupported, PermissionNeeded, Off, Ready }

data class PairedDevice(val address: String, val name: String)

sealed interface Link {
    data object Idle : Link
    data class Connecting(val device: PairedDevice) : Link
    data class Connected(val device: PairedDevice) : Link
}

enum class MeasureKind { Weigh, Zero }

data class RunningMeasure(val kind: MeasureKind, val startedAt: Long)

data class HiveUiState(
    val bluetooth: BluetoothStatus = BluetoothStatus.Ready,
    val devices: List<PairedDevice> = emptyList(),
    val link: Link = Link.Idle,
    val running: RunningMeasure? = null,
    val lastMeasure: Measure? = null,
    val history: List<Measure> = emptyList(),
    val update: AppUpdate? = null,
    val updating: Boolean = false,
    val message: String? = null,
)

/** Nom Bluetooth du boîtier : reconnu dès l'appairage, sans avoir à le choisir dans la liste. */
private const val HIVE_NAME = "ABEILLE"

class HiveViewModel(application: Application) : AndroidViewModel(application) {
    private val adapter: BluetoothAdapter? =
        application.getSystemService(BluetoothManager::class.java)?.adapter
    private val store = HiveStore(application)
    private val updater = Updater(application)

    private val _state = MutableStateFlow(HiveUiState())
    val state: StateFlow<HiveUiState> = _state.asStateFlow()

    private var connection: HiveConnection? = null
    private var measureJob: Job? = null
    private var updateJob: Job? = null
    private var autoConnectDone = false

    init {
        store.deviceAddress?.let(::loadDevice)
    }

    /** Relit le Bluetooth et les appareils appairés ; connecte une fois le dernier boîtier, ou « ABEILLE ». */
    fun refresh() {
        checkUpdate()
        val status = bluetoothStatus()
        val devices = if (status == BluetoothStatus.Ready) pairedDevices() else emptyList()
        _state.update { it.copy(bluetooth = status, devices = devices) }
        if (status != BluetoothStatus.Ready || autoConnectDone) return
        val saved = devices.firstOrNull { it.address == store.deviceAddress }
        (saved ?: devices.firstOrNull { it.name == HIVE_NAME })?.let(::connect)
    }

    fun connect(device: PairedDevice) {
        val bluetooth = adapter ?: return
        if (state.value.link is Link.Connecting) return
        autoConnectDone = true
        disconnect()
        if (device.address != store.deviceAddress) {
            store.deviceAddress = device.address
            loadDevice(device.address)
        }
        _state.update { it.copy(link = Link.Connecting(device)) }
        viewModelScope.launch {
            val opened = try {
                HiveConnection.open(bluetooth.getRemoteDevice(device.address), viewModelScope)
            } catch (e: HiveException) {
                _state.update { it.copy(link = Link.Idle, message = e.message) }
                return@launch
            }
            if (!isActive) {
                opened.close()
                return@launch
            }
            connection = opened
            _state.update { it.copy(link = Link.Connected(device)) }
            launch {
                opened.awaitClosed()
                onLinkClosed(opened)
            }
            measure(MeasureKind.Weigh)
        }
    }

    fun disconnect() {
        measureJob?.cancel()
        connection?.let {
            connection = null
            it.close()
        }
        _state.update { it.copy(link = Link.Idle) }
    }

    /**
     * Pesée : ajoutée à l'historique. Tare : le boîtier enregistre son zéro puis pèse (environ 0) ;
     * cette valeur s'affiche mais n'entre pas dans l'historique.
     */
    fun measure(kind: MeasureKind) {
        val current = connection ?: return
        val address = (state.value.link as? Link.Connected)?.device?.address ?: return
        if (measureJob?.isActive == true) return
        measureJob = viewModelScope.launch {
            _state.update { it.copy(running = RunningMeasure(kind, System.currentTimeMillis())) }
            try {
                val reading = current.measure(if (kind == MeasureKind.Zero) ZERO_COMMAND else WEIGH_COMMAND)
                val takenAt = System.currentTimeMillis()
                if (kind == MeasureKind.Zero && reading.weight == null) {
                    throw HiveException("Le boîtier n'a pas donné de poids : tare impossible.")
                }
                val measure = Measure(reading, takenAt)
                store.setLastMeasure(address, measure)
                _state.update { it.copy(lastMeasure = measure) }
                if (kind == MeasureKind.Weigh) {
                    val history = appendToHistory(store.history(address), measure)
                    store.setHistory(address, history)
                    _state.update { it.copy(history = history) }
                }
            } catch (e: HiveException) {
                _state.update { it.copy(message = e.message) }
            } finally {
                _state.update { it.copy(running = null) }
            }
        }
    }

    private fun checkUpdate() {
        if (updateJob?.isActive == true || state.value.update != null) return
        updateJob = viewModelScope.launch {
            val update = updater.check()
            _state.update { it.copy(update = update) }
        }
    }

    /** Android ferme l'appli pour la remplacer : elle se rouvre à jour. */
    fun installUpdate() {
        if (updateJob?.isActive == true) return
        updateJob = viewModelScope.launch {
            _state.update { it.copy(updating = true) }
            try {
                updater.install()
            } catch (e: HiveException) {
                _state.update { it.copy(message = e.message) }
            } finally {
                _state.update { it.copy(updating = false) }
            }
        }
    }

    fun cancelMeasure() {
        measureJob?.cancel()
    }

    /** Retire une pesée ratée (couvercle ouvert, quelqu'un appuyé sur la ruche…). */
    fun deleteMeasure(measure: Measure) {
        val address = store.deviceAddress ?: return
        val history = state.value.history - measure
        store.setHistory(address, history)
        val last = state.value.lastMeasure.takeUnless { it == measure } ?: history.lastOrNull()
        last?.let { store.setLastMeasure(address, it) } ?: store.clearLastMeasure(address)
        _state.update { it.copy(history = history, lastMeasure = last) }
    }

    fun messageShown() {
        _state.update { it.copy(message = null) }
    }

    private fun loadDevice(address: String) {
        _state.update {
            it.copy(
                lastMeasure = store.lastMeasure(address),
                history = store.history(address),
            )
        }
    }

    private fun onLinkClosed(closed: HiveConnection) {
        if (connection !== closed) return // Fermeture voulue : disconnect() a déjà tout remis à zéro.
        connection = null
        _state.update { it.copy(link = Link.Idle, message = "La liaison avec le boîtier a été coupée.") }
    }

    private fun bluetoothStatus(): BluetoothStatus {
        val bluetooth = adapter ?: return BluetoothStatus.Unsupported
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            ContextCompat.checkSelfPermission(getApplication(), Manifest.permission.BLUETOOTH_CONNECT) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return BluetoothStatus.PermissionNeeded
        }
        return if (bluetooth.isEnabled) BluetoothStatus.Ready else BluetoothStatus.Off
    }

    /** Le dernier boîtier utilisé en tête, puis l'ordre alphabétique. */
    @SuppressLint("MissingPermission") // Appelée seulement quand bluetoothStatus() vaut Ready.
    private fun pairedDevices(): List<PairedDevice> {
        val saved = store.deviceAddress
        return adapter?.bondedDevices.orEmpty()
            .map { PairedDevice(it.address, it.name ?: it.address) }
            .sortedWith(compareByDescending<PairedDevice> { it.address == saved }.thenBy { it.name.lowercase() })
    }

    override fun onCleared() {
        connection?.close()
    }
}
