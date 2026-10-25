package fr.kurzawa.abeille

/** Une mesure du boîtier. Null : valeur absente ou illisible. */
data class HiveReading(
    val weight: Double?,
    val temperature: Double?,
    val humidity: Double?,
)

/** Une mesure et l'heure à laquelle elle a été reçue. */
data class Measure(val reading: HiveReading, val takenAt: Long)

/**
 * Lit la ligne envoyée par le boîtier (`ruche_connect_e.ino`, fonction `Trame`) :
 * `poids/température/humidité/` suivie de `\r\n`. Le `/` final est toléré.
 *
 * Le boîtier actuel envoie toujours `0.00` en température : `Get_Temp_humi` reçoit
 * la température par copie et ne la renvoie jamais. Un 0 exact est donc lu comme
 * « pas de température » plutôt qu'affiché comme 0 °C.
 *
 * Renvoie null si la ligne n'a pas trois champs ou si aucun n'est un nombre.
 */
fun parseHiveFrame(frame: String): HiveReading? {
    val fields = frame.trim().split('/').map { it.trim() }.dropLastWhile { it.isEmpty() }
    if (fields.size != 3) return null
    val values = fields.map { it.replace(',', '.').toDoubleOrNull()?.takeIf(Double::isFinite) }
    if (values.all { it == null }) return null
    return HiveReading(
        weight = values[0],
        temperature = values[1]?.takeUnless { it == 0.0 },
        humidity = values[2],
    )
}

/** Recolle les paquets Bluetooth : le boîtier peut envoyer sa ligne en plusieurs morceaux. */
class FrameAssembler {
    private val pending = StringBuilder()

    /** Ajoute un paquet ; renvoie la première ligne complète non vide, s'il y en a une. */
    fun append(packet: ByteArray): String? {
        pending.append(String(packet, Charsets.ISO_8859_1))
        while (true) {
            val end = pending.indexOf('\n')
            if (end < 0) return null
            val line = pending.substring(0, end).trim()
            pending.delete(0, end + 1)
            if (line.isNotEmpty()) return line
        }
    }

    /** Renvoie ce qui reste quand le boîtier s'est tu sans finir sa ligne. */
    fun flush(): String? {
        val rest = pending.toString().trim()
        pending.clear()
        return rest.ifEmpty { null }
    }
}
