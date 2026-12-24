package fr.kurzawa.abeille

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Lignes relevées sur le boîtier le 24/12/2026 par la commande `journal`. */
class HiveJournalTest {
    private val now = 1_798_126_800_000L
    private val minute = 60_000L
    private val day = 24 * 60L

    @Test
    fun `en-tete du boitier`() {
        assertEquals(JournalHeader(1, 0, 60, 0, 1, 3), parseJournalHeader("journal 1 0 60 0 1 3"))
        assertEquals(SyncMark(1, 1, 0, now), parseJournalHeader("journal 1 0 60 0 1 3")!!.markAt(now))
        assertNull(parseJournalHeader("fin"))
        assertNull(parseJournalHeader("journal 1 0 60"))
        assertNull(parseJournalHeader("journal 1 x 60 0 1 3"))
    }

    @Test
    fun `releve date par son age`() {
        assertEquals(
            Measure(HiveReading(41.2, 20.56, 58.0), now - 125 * minute),
            parseJournalEntry("125;41.20kg/58.00%/20.56°C", now, 1.0),
        )
    }

    @Test
    fun `tare reconnue, ligne abimee ignoree`() {
        assertEquals(true, parseJournalEntry("3;-0.00kg/58.00%/20.56°C;tare", now, 1.0)!!.tare)
        assertNull(parseJournalEntry("41.20kg/58.00%/20.56°C", now, 1.0))
        assertNull(parseJournalEntry("12;41.2", now, 1.0))
    }

    @Test
    fun `horloge du boitier en avance de 3 pour cent - corrigee sur dix jours`() {
        val previous = SyncMark(boot = 4, next = 100, uptime = 1_000, at = now - 10 * day * minute)
        val header = JournalHeader(4, 1_000 + (10 * day * 1.03).toLong(), 60, 100, 240, 3)
        val rate = clockRate(previous, header, now)
        println("dérive mesurée : $rate")
        val fiveDaysAgo = parseJournalEntry("${(5 * day * 1.03).toLong()};41.20kg/58.00%/20.56°C", now, rate)!!
        assertEquals((now - 5 * day * minute).toDouble(), fiveDaysAgo.takenAt.toDouble(), 2.0 * minute)
    }

    @Test
    fun `horloge non mesurable - age pris tel quel`() {
        val header = JournalHeader(4, 5_000, 60, 0, 10, 3)
        assertEquals(1.0, clockRate(null, header, now), 0.0)
        assertEquals("boîtier redémarré", 1.0, clockRate(SyncMark(3, 9, 100, now - day * minute), header, now), 0.0)
        assertEquals("trop court", 1.0, clockRate(SyncMark(4, 9, 4_990, now - 12 * minute), header, now), 0.0)
        assertEquals("téléphone remis à l'heure", 1.0, clockRate(SyncMark(4, 9, 0, now - minute), header, now), 0.0)
    }

    @Test
    fun `marque relue sans perte`() {
        val mark = SyncMark(7, 1_234, 98_765, now)
        assertEquals(mark, decodeSyncMark(encodeSyncMark(mark)))
        assertNull(decodeSyncMark("7;1234"))
        assertNull(decodeSyncMark(""))
    }
}
