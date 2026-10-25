package fr.kurzawa.abeille

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Lignes réelles du boîtier : `Trame()` de ruche_connect_e.ino écrit `poids/température/humidité/\r\n`. */
class HiveFrameTest {

    private fun parse(frame: String): HiveReading? =
        parseHiveFrame(frame).also { println("parseHiveFrame(${frame.replace("\r", "\\r").replace("\n", "\\n")}) = $it") }

    @Test
    fun `ligne du boitier actuel - temperature toujours a 0 lue comme absente`() {
        assertEquals(HiveReading(weight = 35.42, temperature = null, humidity = 54.31), parse("35.42/0.00/54.31/\r\n"))
    }

    @Test
    fun `ligne d un boitier corrige - les trois valeurs dans l ordre poids temperature humidite`() {
        assertEquals(HiveReading(weight = 35.42, temperature = 21.8, humidity = 54.31), parse("35.42/21.80/54.31/\r\n"))
    }

    @Test
    fun `slash final et fin de ligne facultatifs`() {
        assertEquals(HiveReading(35.42, 21.8, 54.31), parse("35.42/21.80/54.31"))
        assertEquals(HiveReading(35.42, 21.8, 54.31), parse("  35.42 / 21.80 / 54.31 /  "))
    }

    @Test
    fun `virgule decimale acceptee`() {
        assertEquals(HiveReading(35.42, 21.8, 54.0), parse("35,42/21,8/54/"))
    }

    @Test
    fun `poids negatif apres derive du zero conserve`() {
        assertEquals(HiveReading(weight = -0.03, temperature = null, humidity = 50.0), parse("-0.03/0.00/50.00/"))
    }

    @Test
    fun `capteur en panne - nan ou inf donne une valeur absente sans perdre les autres`() {
        assertEquals(HiveReading(weight = 35.42, temperature = null, humidity = null), parse("35.42/0.00/nan/"))
        assertEquals(HiveReading(weight = 35.42, temperature = 12.5, humidity = null), parse("35.42/12.50/inf/"))
    }

    @Test
    fun `ligne sans aucun nombre rejetee`() {
        assertNull(parse("a/b/c/"))
        assertNull(parse("nan/nan/nan/"))
    }

    @Test
    fun `nombre de champs faux rejete`() {
        assertNull(parse("35.42/54.31/"))
        assertNull(parse("1/2/3/4/"))
        assertNull(parse(""))
    }

    @Test
    fun `morceau de ligne rejete`() {
        assertNull(parse("35.4"))
        assertNull(parse("35.42/0.0"))
    }

    @Test
    fun `assembleur - ligne coupee en trois paquets rendue au dernier`() {
        val assembler = FrameAssembler()
        assertNull(assembler.append("35.4".toByteArray()))
        assertNull(assembler.append("2/0.00/5".toByteArray()))
        assertEquals("35.42/0.00/54.31/", assembler.append("4.31/\r\n".toByteArray()))
    }

    @Test
    fun `assembleur - fin de ligne isolee ignoree`() {
        val assembler = FrameAssembler()
        assertNull(assembler.append("\r\n".toByteArray()))
        assertEquals("1/2/3/", assembler.append("1/2/3/\r\n".toByteArray()))
    }

    @Test
    fun `assembleur - deux lignes dans un paquet rendues une par une`() {
        val assembler = FrameAssembler()
        assertEquals("1/2/3/", assembler.append("1/2/3/\r\n4/5/6/\r\n".toByteArray()))
        assertEquals("4/5/6/", assembler.append(ByteArray(0)))
    }

    @Test
    fun `assembleur - flush rend la ligne sans fin de ligne puis se vide`() {
        val assembler = FrameAssembler()
        assertNull(assembler.append("35.42/0.00/54.31/".toByteArray()))
        assertEquals("35.42/0.00/54.31/", assembler.flush())
        assertNull(assembler.flush())
    }
}
