package fr.kurzawa.abeille

import kotlin.math.roundToLong

/** Relevés que le boîtier garde en mémoire (`CAPACITE` dans ruche_connect_e.ino). */
const val JOURNAL_CAPACITY = 480

/** Intervalles proposés, en minutes. Le boîtier en accepte jusqu'à 120. */
val INTERVALS = listOf(15, 30, 60, 120)

private const val MINUTE_MS = 60_000L

/** En dessous, l'arrondi à la minute fausserait la mesure de l'horloge du boîtier. */
private const val MIN_CLOCK_SPAN = 360L

/** `journal <démarrage> <minutes depuis l'allumage> <intervalle> <premier numéro> <nombre> <programme>`. */
data class JournalHeader(
    val boot: Int,
    val uptime: Long,
    val interval: Int,
    val first: Long,
    val count: Int,
    val program: Int,
)

/** Les relevés faits sans téléphone : l'en-tête, puis une ligne par relevé. */
data class Journal(val header: JournalHeader, val lines: List<String>)

/** Dernière récupération : démarrage du boîtier, numéro du relevé suivant, minutes du boîtier, heure du téléphone. */
data class SyncMark(val boot: Int, val next: Long, val uptime: Long, val at: Long)

fun JournalHeader.markAt(now: Long) = SyncMark(boot, first + count, uptime, now)

fun parseJournalHeader(line: String): JournalHeader? {
    val fields = line.trim().split(' ')
    if (fields.size != 7 || fields[0] != "journal") return null
    val numbers = fields.drop(1).map { it.toLongOrNull() ?: return null }
    return JournalHeader(numbers[0].toInt(), numbers[1], numbers[2].toInt(), numbers[3], numbers[4].toInt(), numbers[5].toInt())
}

/**
 * Un relevé : `<âge en minutes>;<pesée>`, avec `;tare` à la fin pour une tare. Le boîtier n'a pas l'heure :
 * la date est celle du téléphone moins l'âge, corrigé de la dérive de son horloge ([clockRate]).
 */
fun parseJournalEntry(line: String, now: Long, rate: Double): Measure? {
    val fields = line.trim().split(';')
    if (fields.size < 2) return null
    val age = fields[0].toLongOrNull() ?: return null
    val reading = parseHiveFrame(fields[1]) ?: return null
    return Measure(reading, now - (age * MINUTE_MS * rate).roundToLong(), tare = fields.getOrNull(2) == "tare")
}

/**
 * Durée réelle d'une minute du boîtier, mesurée entre deux récupérations : son oscillateur dérive de
 * quelques pour cent avec la température. 1 si on ne peut pas la mesurer, ou si le téléphone a changé d'heure.
 */
fun clockRate(previous: SyncMark?, header: JournalHeader, now: Long): Double {
    if (previous == null || previous.boot != header.boot) return 1.0
    val span = header.uptime - previous.uptime
    if (span < MIN_CLOCK_SPAN) return 1.0
    return ((now - previous.at).toDouble() / (span * MINUTE_MS)).takeIf { it in 0.9..1.1 } ?: 1.0
}

fun encodeSyncMark(mark: SyncMark): String = "${mark.boot};${mark.next};${mark.uptime};${mark.at}"

fun decodeSyncMark(text: String): SyncMark? {
    val numbers = text.split(';').map { it.toLongOrNull() ?: return null }
    if (numbers.size != 4) return null
    return SyncMark(numbers[0].toInt(), numbers[1], numbers[2], numbers[3])
}
