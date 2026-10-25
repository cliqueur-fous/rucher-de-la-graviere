package fr.kurzawa.abeille

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Les vraies SharedPreferences de l'appli, relues par une nouvelle instance comme après un redémarrage. */
@RunWith(AndroidJUnit4::class)
class HiveStoreTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val ruche1 = "98:D3:31:F5:2A:10"
    private val ruche2 = "98:D3:31:F5:2A:11"

    @Before
    fun clear() {
        context.getSharedPreferences("abeille", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun dernierBoitierRetenu() {
        assertNull(HiveStore(context).deviceAddress)
        HiveStore(context).deviceAddress = ruche1
        assertEquals(ruche1, HiveStore(context).deviceAddress)
    }

    @Test
    fun correctionDuZeroParBoitier() {
        val store = HiveStore(context)
        store.setWeightOffset(ruche1, 0.32)
        store.setWeightOffset(ruche2, -0.1)
        val reread = HiveStore(context)
        println("offsets relus : ${reread.weightOffset(ruche1)} / ${reread.weightOffset(ruche2)}")
        assertEquals(0.32, reread.weightOffset(ruche1), 0.0)
        assertEquals(-0.1, reread.weightOffset(ruche2), 0.0)
        assertEquals(0.0, reread.weightOffset("00:00:00:00:00:00"), 0.0)
    }

    @Test
    fun historiqueParBoitierSansPerte() {
        val history1 = listOf(
            Measure(HiveReading(38.42, null, 61.3), 1_792_000_000_000),
            Measure(HiveReading(39.07, 21.5, null), 1_792_086_400_000),
        )
        val history2 = listOf(Measure(HiveReading(12.0, null, 70.0), 1_792_000_000_000))
        HiveStore(context).setHistory(ruche1, history1)
        HiveStore(context).setHistory(ruche2, history2)
        val reread = HiveStore(context)
        println("historique relu : ${reread.history(ruche1)}")
        assertEquals(history1, reread.history(ruche1))
        assertEquals(history2, reread.history(ruche2))
        assertEquals(emptyList<Measure>(), reread.history("00:00:00:00:00:00"))
    }

    @Test
    fun derniereMesureEcriteEtEffacee() {
        val measure = Measure(HiveReading(0.0, null, 55.0), 1_792_000_000_000)
        HiveStore(context).setLastMeasure(ruche1, measure)
        assertEquals(measure, HiveStore(context).lastMeasure(ruche1))
        HiveStore(context).clearLastMeasure(ruche1)
        assertNull(HiveStore(context).lastMeasure(ruche1))
    }
}
