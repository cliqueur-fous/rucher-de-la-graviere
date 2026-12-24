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
import kotlin.math.abs
import kotlin.math.max

enum class BluetoothStatus { Unsupported, PermissionNeeded, Off, Ready }

data class PairedDevice(val address: String, val name: String)

sealed interface Link {
    data object Idle : Link
    data class Connecting(val device: PairedDevice) : Link
    data class Connected(val device: PairedDevice) : Link
}

enum class MeasureKind { Sync, Weigh, Zero, Calibrate }

data class RunningMeasure(val kind: MeasureKind, val startedAt: Long)

data class HiveUiState(
    val bluetooth: BluetoothStatus = BluetoothStatus.Ready,
    val devices: List<PairedDevice> = emptyList(),
    val link: Link = Link.Idle,
    val running: RunningMeasure? = null,
    val lastMeasure: Measure? = null,
    val history: List<Measure> = emptyList(),
    /** Réglages et numéro de programme du boîtier ; null tant qu'il ne les a pas donnés. */
    val box: JournalHeader? = null,
    val version: String = "",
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

    private val _state = MutableStateFlow(HiveUiState(version = updater.installed.versionName.orEmpty()))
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
            onHive { hive, address ->
                sync(hive, address)
                weigh(hive, address)
            }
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

    fun weigh() = onHive(::weigh)

    /** Le boîtier note la tare dans son journal : la récupérer la place dans l'historique, sur tous les téléphones. */
    fun tare() = onHive { hive, address ->
        val measure = measure(hive, MeasureKind.Zero, ZERO_COMMAND).copy(tare = true)
        if (measure.reading.weight == null) throw HiveException("Le boîtier n'a pas donné de poids : tare impossible.")
        show(address, measure)
        sync(hive, address)
    }

    fun calibrate(kilos: Double) = onHive { hive, address ->
        val measure = measure(hive, MeasureKind.Calibrate, calibrateCommand(kilos))
        val error = abs((measure.reading.weight ?: 0.0) - kilos)
        if (error > max(0.2, kilos * 0.02)) {
            throw HiveException("Étalonnage refusé : refaites la tare balance vide, puis posez le poids indiqué.")
        }
        show(address, measure)
        _state.update { it.copy(message = "Étalonnage enregistré dans le boîtier.") }
    }

    fun setInterval(minutes: Int) = onHive { hive, _ ->
        val kept = hive.setInterval(minutes)
        _state.update { it.copy(box = kept) }
    }

    /** Une seule demande au boîtier à la fois. */
    private fun onHive(block: suspend (HiveConnection, String) -> Unit) {
        val current = connection ?: return
        val address = (state.value.link as? Link.Connected)?.device?.address ?: return
        if (measureJob?.isActive == true) return
        measureJob = viewModelScope.launch {
            try {
                block(current, address)
            } catch (e: HiveException) {
                _state.update { it.copy(message = e.message) }
            } finally {
                _state.update { it.copy(running = null) }
            }
        }
    }

    private fun running(kind: MeasureKind) =
        _state.update { it.copy(running = RunningMeasure(kind, System.currentTimeMillis())) }

    private suspend fun measure(hive: HiveConnection, kind: MeasureKind, command: String): Measure {
        running(kind)
        return Measure(hive.measure(command), System.currentTimeMillis())
    }

    private suspend fun weigh(hive: HiveConnection, address: String) {
        val measure = measure(hive, MeasureKind.Weigh, WEIGH_COMMAND)
        show(address, measure)
        addMeasures(address, listOf(measure))
    }

    /** Récupère les pesées faites sans téléphone. La marque n'avance qu'une fois les pesées enregistrées. */
    private suspend fun sync(hive: HiveConnection, address: String) {
        running(MeasureKind.Sync)
        val mark = store.syncMark(address)
        val (header, lines) = hive.journal(mark)
        val now = System.currentTimeMillis()
        val rate = clockRate(mark, header, now)
        val measures = lines.mapNotNull { parseJournalEntry(it, now, rate) }
        addMeasures(address, measures)
        store.setSyncMark(address, header.markAt(now))
        val weighed = measures.count { !it.tare }
        _state.update {
            it.copy(
                box = header,
                message = if (weighed > 0) "Pesées automatiques récupérées : $weighed." else it.message,
            )
        }
    }

    private fun show(address: String, measure: Measure) {
        store.setLastMeasure(address, measure)
        _state.update { it.copy(lastMeasure = measure) }
    }

    private fun addMeasures(address: String, measures: List<Measure>) {
        val history = addToHistory(store.history(address), measures)
        store.setHistory(address, history)
        _state.update { it.copy(history = history) }
    }

    /** À chaque ouverture, sans un mot au rucher sans Internet ; demandée par le bouton ([asked]), elle répond toujours. */
    fun checkUpdate(asked: Boolean = false) {
        if (state.value.updating || !asked && updateJob?.isActive == true) return
        updateJob?.cancel()
        updateJob = viewModelScope.launch {
            val answer = try {
                val update = updater.check()
                _state.update { it.copy(update = update) }
                "L'appli est à jour.".takeIf { update == null }
            } catch (e: HiveException) {
                e.message
            }
            if (asked) _state.update { it.copy(message = answer) }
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
