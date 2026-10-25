package fr.kurzawa.abeille.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class FormatTest {
    private val paris = ZoneId.of("Europe/Paris")
    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int) =
        ZonedDateTime.of(year, month, day, hour, minute, 0, 0, paris).toInstant().toEpochMilli()

    @Test
    fun `valeurs a la francaise`() {
        assertEquals("21,8", formatValue(21.8, 1))
        assertEquals("35", formatValue(35.0, 0))
        assertEquals("54", formatValue(54.31, 0))
        assertEquals("0,32", formatValue(0.32, 2))
        assertEquals("—", formatValue(null, 1))
    }

    @Test
    fun `jamais de moins zero`() {
        println("formatValue(-0.04, 1) = ${formatValue(-0.04, 1)}")
        assertEquals("0,0", formatValue(-0.04, 1))
        assertEquals("0", formatValue(-0.3, 0))
    }

    @Test
    fun `valeur negative gardee`() {
        val text = formatValue(-3.25, 1)
        println("formatValue(-3.25, 1) = $text")
        assertTrue(text.endsWith("3,3") || text.endsWith("3,2"))
        assertFalse(text.first().isDigit())
    }

    @Test
    fun `ecart signe`() {
        assertEquals("+1,2", formatSigned(1.24, 1))
        assertEquals("0,0", formatSigned(0.04, 1))
        assertEquals("0,0", formatSigned(-0.04, 1))
        assertFalse(formatSigned(-0.5, 1).startsWith("+"))
    }

    @Test
    fun `heure de pesee relative au jour`() {
        val now = at(2026, 10, 25, 15, 0)
        assertEquals("aujourd'hui à 14h32", formatTakenAt(at(2026, 10, 25, 14, 32), now, paris))
        assertEquals("hier à 9h05", formatTakenAt(at(2026, 10, 24, 9, 5), now, paris))
        assertEquals("le 3 octobre à 18h10", formatTakenAt(at(2026, 10, 3, 18, 10), now, paris))
    }

    @Test
    fun `date courte et heure`() {
        val text = formatShortDate(at(2026, 10, 3, 18, 10), paris)
        println("formatShortDate = $text")
        assertEquals("3 oct.", text)
        assertEquals("18h10", formatHour(at(2026, 10, 3, 18, 10), paris))
    }

    @Test
    fun `duree ecoulee`() {
        assertEquals("37 s", formatElapsed(37_400))
        assertEquals("1 min 05 s", formatElapsed(65_000))
        assertEquals("0 s", formatElapsed(-500))
    }
}
