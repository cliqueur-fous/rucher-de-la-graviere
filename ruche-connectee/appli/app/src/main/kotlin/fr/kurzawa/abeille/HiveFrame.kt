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
 * Lit la ligne envoyée par le boîtier (`ruche_connect_e.ino`, fonction `envoyerMesure`) :
 * `41.20kg/58.45%/20.11°C` suivie de `\r\n`. Chaque valeur est reconnue à son unité, pas à sa place.
 *
 * Une ligne sans unités vient d'un ancien programme : `poids/température/humidité/`, où la
 * température vaut toujours `0.00`. Un 0 exact y est lu comme « pas de température ».
 *
 * Renvoie null si la ligne n'a pas trois champs ou si aucun n'est un nombre.
 */
fun parseHiveFrame(frame: String): HiveReading? {
    val fields = frame.trim().split('/').map { it.trim() }.dropLastWhile { it.isEmpty() }
    if (fields.size != 3) return null
    val withUnits = fields[0].endsWith("kg")
    val reading = if (withUnits) {
        HiveReading(
            weight = fields[0].removeSuffix("kg").toValue(),
            temperature = fields.firstOrNull { it.endsWith("C") }?.trimEnd { !it.isDigit() }?.toValue(),
            humidity = fields.firstOrNull { it.endsWith("%") }?.removeSuffix("%")?.toValue(),
        )
    } else {
        HiveReading(
            weight = fields[0].toValue(),
            temperature = fields[1].toValue()?.takeUnless { it == 0.0 },
            humidity = fields[2].toValue(),
        )
    }
    return reading.takeUnless { it.weight == null && it.temperature == null && it.humidity == null }
}

private fun String.toValue(): Double? = trim().replace(',', '.').toDoubleOrNull()?.takeIf(Double::isFinite)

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
