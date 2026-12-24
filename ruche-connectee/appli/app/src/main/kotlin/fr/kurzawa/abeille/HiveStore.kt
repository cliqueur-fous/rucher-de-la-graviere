package fr.kurzawa.abeille

import android.content.Context
import androidx.core.content.edit

private const val KEY_DEVICE = "device_address"

/**
 * Ce que l'appli retient entre deux lancements. Tout est rangé par boîtier (adresse Bluetooth) :
 * changer de boîtier n'efface pas son historique.
 */
class HiveStore(context: Context) {
    private val prefs = context.getSharedPreferences("abeille", Context.MODE_PRIVATE)

    /** Le dernier boîtier utilisé, reconnecté au lancement. */
    var deviceAddress: String?
        get() = prefs.getString(KEY_DEVICE, null)
        set(value) = prefs.edit { putString(KEY_DEVICE, value) }

    /** La dernière valeur affichée : une pesée, ou la tare qui vient d'être faite. */
    fun lastMeasure(address: String): Measure? =
        prefs.getString("last_$address", null)?.let(::decodeMeasure)

    fun setLastMeasure(address: String, measure: Measure) =
        prefs.edit { putString("last_$address", encodeMeasure(measure)) }

    fun clearLastMeasure(address: String) = prefs.edit { remove("last_$address") }

    /** Où reprendre le journal du boîtier à la prochaine connexion. */
    fun syncMark(address: String): SyncMark? =
        prefs.getString("sync_$address", null)?.let(::decodeSyncMark)

    fun setSyncMark(address: String, mark: SyncMark) =
        prefs.edit { putString("sync_$address", encodeSyncMark(mark)) }

    fun history(address: String): List<Measure> =
        decodeHistory(prefs.getString("history_$address", null).orEmpty())

    fun setHistory(address: String, history: List<Measure>) =
        prefs.edit { putString("history_$address", encodeHistory(history)) }
}
