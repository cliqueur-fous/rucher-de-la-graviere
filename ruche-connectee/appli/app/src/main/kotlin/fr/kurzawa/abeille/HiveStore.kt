package fr.kurzawa.abeille

import android.content.Context
import androidx.core.content.edit

private const val KEY_DEVICE = "device_address"

/**
 * Ce que l'appli retient entre deux lancements. Tout est rangé par boîtier (adresse Bluetooth) :
 * changer de boîtier n'efface ni sa correction du zéro ni son historique.
 */
class HiveStore(context: Context) {
    private val prefs = context.getSharedPreferences("abeille", Context.MODE_PRIVATE)

    /** Le dernier boîtier utilisé, reconnecté au lancement. */
    var deviceAddress: String?
        get() = prefs.getString(KEY_DEVICE, null)
        set(value) = prefs.edit { putString(KEY_DEVICE, value) }

    /** Poids lu balance vide, retiré de chaque pesée. Stocké en texte, sans perte. */
    fun weightOffset(address: String): Double =
        prefs.getString("offset_$address", null)?.toDoubleOrNull() ?: 0.0

    fun setWeightOffset(address: String, offset: Double) =
        prefs.edit { putString("offset_$address", offset.toString()) }

    /** La dernière valeur affichée : une pesée, ou le zéro qui vient d'être fait. */
    fun lastMeasure(address: String): Measure? =
        prefs.getString("last_$address", null)?.let(::decodeMeasure)

    fun setLastMeasure(address: String, measure: Measure) =
        prefs.edit { putString("last_$address", encodeMeasure(measure)) }

    fun clearLastMeasure(address: String) = prefs.edit { remove("last_$address") }

    fun history(address: String): List<Measure> =
        decodeHistory(prefs.getString("history_$address", null).orEmpty())

    fun setHistory(address: String, history: List<Measure>) =
        prefs.edit { putString("history_$address", encodeHistory(history)) }
}
