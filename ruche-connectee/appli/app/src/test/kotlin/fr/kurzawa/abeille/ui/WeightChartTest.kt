package fr.kurzawa.abeille.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WeightChartTest {

    @Test
    fun `graduations rondes sur une saison de pesees`() {
        val ticks = niceTicks(38.2, 41.7)
        println("niceTicks(38.2, 41.7) = $ticks")
        assertEquals(listOf(38.0, 39.0, 40.0, 41.0, 42.0), ticks)
    }

    @Test
    fun `poids constant - marge d un demi kilo`() {
        assertEquals(listOf(39.5, 40.0, 40.5), niceTicks(40.0, 40.0))
    }

    @Test
    fun `petits ecarts - dixiemes exacts sans bruit flottant`() {
        val ticks = niceTicks(0.0, 0.3)
        println("niceTicks(0.0, 0.3) = $ticks")
        assertEquals(listOf(0.0, 0.1, 0.2, 0.3), ticks)
    }

    @Test
    fun `les graduations encadrent toujours les pesees, en quatre intervalles au plus`() {
        val ranges = listOf(0.0 to 0.05, -0.4 to 0.3, 12.3 to 12.9, 25.0 to 61.4, 38.2 to 41.7, 80.0 to 140.0)
        for ((min, max) in ranges) {
            val ticks = niceTicks(min, max)
            println("niceTicks($min, $max) = $ticks")
            assertTrue("$ticks ne couvre pas $min", ticks.first() <= min)
            assertTrue("$ticks ne couvre pas $max", ticks.last() >= max)
            assertTrue("$ticks a trop d'intervalles", ticks.size - 1 <= 4)
        }
    }

    @Test
    fun `position proportionnelle au temps`() {
        assertEquals(listOf(0f, 25f, 100f), timeToX(listOf(0L, 10L, 40L), 0f, 100f))
    }

    @Test
    fun `pesees au meme instant - etalees regulierement`() {
        assertEquals(listOf(10f, 55f, 100f), timeToX(listOf(5L, 5L, 5L), 10f, 100f))
    }

    @Test
    fun `point touche - deux pesees de la meme minute se distinguent par la hauteur`() {
        val xs = listOf(10f, 200f, 201f)
        val ys = listOf(50f, 40f, 140f)
        assertEquals(2, nearestPoint(xs, ys, 199f, 130f))
        assertEquals(1, nearestPoint(xs, ys, 203f, 45f))
        assertEquals(0, nearestPoint(xs, ys, 0f, 0f))
    }

    @Test
    fun `hauteur - la graduation du bas est en bas, celle du haut en haut`() {
        assertEquals(100f, weightToY(38.0, 38.0, 42.0, 8f, 100f), 0.01f)
        assertEquals(8f, weightToY(42.0, 38.0, 42.0, 8f, 100f), 0.01f)
        assertEquals(54f, weightToY(40.0, 38.0, 42.0, 8f, 100f), 0.01f)
    }
}
