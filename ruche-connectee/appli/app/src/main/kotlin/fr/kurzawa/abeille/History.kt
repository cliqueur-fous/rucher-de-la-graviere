package fr.kurzawa.abeille

/** Au-delà, les plus anciennes pesées sont oubliées : trois pesées par jour pendant un an. */
const val HISTORY_LIMIT = 1_100

/** Une mesure par ligne : `instant;poids;température;humidité`, champ vide pour une valeur absente. */
fun encodeMeasure(measure: Measure): String = listOf(
    measure.takenAt.toString(),
    measure.reading.weight?.toString().orEmpty(),
    measure.reading.temperature?.toString().orEmpty(),
    measure.reading.humidity?.toString().orEmpty(),
).joinToString(";")

/** Null si la ligne est abîmée. */
fun decodeMeasure(line: String): Measure? {
    val fields = line.split(';')
    if (fields.size != 4) return null
    val takenAt = fields[0].toLongOrNull() ?: return null
    return Measure(
        HiveReading(
            weight = fields[1].toDoubleOrNull(),
            temperature = fields[2].toDoubleOrNull(),
            humidity = fields[3].toDoubleOrNull(),
        ),
        takenAt,
    )
}

fun encodeHistory(history: List<Measure>): String = history.joinToString("\n", transform = ::encodeMeasure)

fun decodeHistory(text: String): List<Measure> =
    text.lineSequence().filter { it.isNotBlank() }.mapNotNull(::decodeMeasure).toList()

/** Ajoute une pesée en gardant l'ordre chronologique et la limite de taille. */
fun appendToHistory(history: List<Measure>, measure: Measure): List<Measure> =
    (history + measure).sortedBy { it.takenAt }.takeLast(HISTORY_LIMIT)

/** Écart de poids entre les deux dernières pesées, et la pesée de comparaison. */
fun lastWeightChange(history: List<Measure>): Pair<Double, Measure>? {
    val weighed = history.filter { it.reading.weight != null }
    if (weighed.size < 2) return null
    val last = weighed.last()
    val previous = weighed[weighed.size - 2]
    return (last.reading.weight!! - previous.reading.weight!!) to previous
}
