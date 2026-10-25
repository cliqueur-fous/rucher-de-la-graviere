package fr.kurzawa.abeille.ui

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val FRENCH: Locale = Locale.FRANCE
private val HOUR = DateTimeFormatter.ofPattern("H'h'mm", FRENCH)
private val DAY = DateTimeFormatter.ofPattern("d MMMM", FRENCH)
private val SHORT_DAY = DateTimeFormatter.ofPattern("d MMM", FRENCH)

/** « 21,8 », « — » pour une valeur absente, et jamais « -0,0 ». */
fun formatValue(value: Double?, decimals: Int): String {
    if (value == null) return "—"
    val text = String.format(FRENCH, "%.${decimals}f", value)
    val unsigned = text.trimStart('-', '−')
    return if (unsigned.all { it == '0' || it == ',' }) unsigned else text
}

/** « +1,2 », « -0,4 », « 0,0 » : le signe d'un écart, sauf quand il s'arrondit à zéro. */
fun formatSigned(value: Double, decimals: Int): String {
    val text = formatValue(value, decimals)
    return if (value > 0 && text.any { it in '1'..'9' }) "+$text" else text
}

/** « aujourd'hui à 14h32 », « hier à 9h05 », « le 3 octobre à 18h10 ». */
fun formatTakenAt(takenAt: Long, now: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    val taken = Instant.ofEpochMilli(takenAt).atZone(zone)
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val hour = taken.format(HOUR)
    return when (taken.toLocalDate()) {
        today -> "aujourd'hui à $hour"
        today.minusDays(1) -> "hier à $hour"
        else -> "le ${taken.format(DAY)} à $hour"
    }
}

/** « 12 oct. », pour les bornes de la courbe. */
fun formatShortDate(takenAt: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    Instant.ofEpochMilli(takenAt).atZone(zone).format(SHORT_DAY)

/** « 9h05 ». */
fun formatHour(takenAt: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    Instant.ofEpochMilli(takenAt).atZone(zone).format(HOUR)

/** « 37 s », « 1 min 05 s ». */
fun formatElapsed(millis: Long): String {
    val seconds = (millis / 1_000).coerceAtLeast(0)
    return if (seconds < 60) "$seconds s" else "${seconds / 60} min ${"%02d".format(seconds % 60)} s"
}
