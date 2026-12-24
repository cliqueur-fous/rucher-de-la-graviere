package fr.kurzawa.abeille

/** Au-delà, les plus anciennes pesées sont oubliées : une par heure pendant un an. */
const val HISTORY_LIMIT = 9_000

/** Une mesure par ligne : `instant;poids;température;humidité`, champ vide pour une valeur absente, `;tare` pour une tare. */
fun encodeMeasure(measure: Measure): String = listOfNotNull(
    measure.takenAt.toString(),
    measure.reading.weight?.toString().orEmpty(),
    measure.reading.temperature?.toString().orEmpty(),
    measure.reading.humidity?.toString().orEmpty(),
    "tare".takeIf { measure.tare },
).joinToString(";")

/** Null si la ligne est abîmée. */
fun decodeMeasure(line: String): Measure? {
    val fields = line.split(';')
    if (fields.size !in 4..5) return null
    val takenAt = fields[0].toLongOrNull() ?: return null
    return Measure(
        HiveReading(
            weight = fields[1].toDoubleOrNull(),
            temperature = fields[2].toDoubleOrNull(),
            humidity = fields[3].toDoubleOrNull(),
        ),
        takenAt,
        tare = fields.getOrNull(4) == "tare",
    )
}

fun encodeHistory(history: List<Measure>): String = history.joinToString("\n", transform = ::encodeMeasure)

fun decodeHistory(text: String): List<Measure> =
    text.lineSequence().filter { it.isNotBlank() }.mapNotNull(::decodeMeasure).toList()

/**
 * Les pesées d'après la dernière tare : avant elle, le zéro était autre. Sans la tare elle-même :
 * faite balance vide, son 0 kg écraserait l'évolution d'une ruche de 40 kg.
 */
fun sinceLastTare(history: List<Measure>): List<Measure> = history.drop(history.indexOfLast { it.tare } + 1)

/** Ajoute des pesées en gardant l'ordre chronologique et la limite de taille. */
fun addToHistory(history: List<Measure>, measures: List<Measure>): List<Measure> =
    (history + measures).sortedBy { it.takenAt }.takeLast(HISTORY_LIMIT)

private const val DAY_MS = 24 * 60 * 60_000L

/** Écart de poids sur les dernières 24 heures (ou depuis la première pesée), et la pesée de comparaison. */
fun dailyWeightChange(history: List<Measure>): Pair<Double, Measure>? {
    val weighed = history.filter { it.reading.weight != null }
    if (weighed.size < 2) return null
    val last = weighed.last()
    val previous = weighed.lastOrNull { it.takenAt <= last.takenAt - DAY_MS } ?: weighed.first()
    return (last.reading.weight!! - previous.reading.weight!!) to previous
}
