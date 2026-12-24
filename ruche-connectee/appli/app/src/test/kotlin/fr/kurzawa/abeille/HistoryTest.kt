package fr.kurzawa.abeille

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HistoryTest {

    private fun measure(takenAt: Long, weight: Double?, temperature: Double? = null, humidity: Double? = null) =
        Measure(HiveReading(weight, temperature, humidity), takenAt)

    @Test
    fun `aller-retour texte sans perte, valeurs absentes et negatives comprises`() {
        val original = listOf(
            measure(1_792_900_000_000, 35.42, 21.8, 54.31),
            measure(1_792_950_000_000, -0.03, null, 50.0),
            measure(1_793_000_000_000, null, null, null),
        )
        val text = encodeHistory(original)
        println("encodeHistory =\n$text")
        assertEquals(original, decodeHistory(text))
    }

    @Test
    fun `ligne abimee ignoree`() {
        assertNull(decodeMeasure("1792900000000;35.42;21.8"))
        assertNull(decodeMeasure("hier;35.42;21.8;54"))
        val decoded = decodeHistory("\n1792900000000;35.42;;54.3\nnimporte quoi\n\n1792950000000;36;;55\n")
        println("decodeHistory = $decoded")
        assertEquals(listOf(measure(1_792_900_000_000, 35.42, null, 54.3), measure(1_792_950_000_000, 36.0, null, 55.0)), decoded)
    }

    @Test
    fun `ajout garde l ordre chronologique`() {
        val history = listOf(measure(100, 30.0), measure(300, 32.0))
        val result = addToHistory(history, listOf(measure(200, 31.0)))
        assertEquals(listOf(100L, 200L, 300L), result.map { it.takenAt })
    }

    @Test
    fun `ajout au-dela de la limite oublie les plus anciennes`() {
        val full = (1..HISTORY_LIMIT).map { measure(it.toLong(), it.toDouble()) }
        val result = addToHistory(full, listOf(measure(HISTORY_LIMIT + 1L, 0.0)))
        println("taille = ${result.size}, première = ${result.first().takenAt}, dernière = ${result.last().takenAt}")
        assertEquals(HISTORY_LIMIT, result.size)
        assertEquals(2L, result.first().takenAt)
        assertEquals(HISTORY_LIMIT + 1L, result.last().takenAt)
    }

    @Test
    fun `ecart sur les dernieres 24 heures, pesees automatiques comprises`() {
        val hour = 3_600_000L
        val history = List(73) { measure(it * hour, 38.0 + it * 0.125) }
        val (delta, previous) = dailyWeightChange(history)!!
        println("écart = $delta depuis l'heure ${previous.takenAt / hour}")
        assertEquals(3.0, delta, 1e-9)
        assertEquals(48 * hour, previous.takenAt)
    }

    @Test
    fun `ecart depuis la premiere pesee avant 24 heures`() {
        val history = listOf(measure(100, 39.0), measure(200, 39.5), measure(300, 40.25))
        val (delta, previous) = dailyWeightChange(history)!!
        println("écart = $delta depuis ${previous.takenAt}")
        assertEquals(1.25, delta, 1e-9)
        assertEquals(100L, previous.takenAt)
    }

    @Test
    fun `ecart ignore les pesees sans poids`() {
        val history = listOf(measure(100, 38.0), measure(200, null), measure(300, 37.5))
        val (delta, previous) = dailyWeightChange(history)!!
        assertEquals(-0.5, delta, 1e-9)
        assertEquals(100L, previous.takenAt)
    }

    @Test
    fun `pas d ecart avec moins de deux pesees`() {
        assertNull(dailyWeightChange(emptyList()))
        assertNull(dailyWeightChange(listOf(measure(100, 38.0))))
        assertNull(dailyWeightChange(listOf(measure(100, 38.0), measure(200, null))))
    }

    @Test
    fun `tare gardee par l aller-retour texte`() {
        val tare = Measure(HiveReading(0.0, 20.5, 58.0), 1_792_900_000_000, tare = true)
        assertEquals(listOf(tare, tare.copy(tare = false)), decodeHistory(encodeHistory(listOf(tare, tare.copy(tare = false)))))
    }

    @Test
    fun `courbe reprise a la derniere tare`() {
        val before = listOf(measure(100, 40.0), Measure(HiveReading(0.0, null, null), 200, tare = true), measure(300, 0.4))
        val tare = Measure(HiveReading(0.0, null, null), 400, tare = true)
        val after = listOf(measure(500, 40.2), measure(600, 40.5))
        assertEquals(after, sinceLastTare(before + tare + after))
        assertEquals("tare tout juste faite", emptyList<Measure>(), sinceLastTare(before + tare))
        assertEquals("sans tare, tout l'historique", listOf(measure(100, 40.0)), sinceLastTare(listOf(measure(100, 40.0))))
        assertEquals(emptyList<Measure>(), sinceLastTare(emptyList()))
    }
}
