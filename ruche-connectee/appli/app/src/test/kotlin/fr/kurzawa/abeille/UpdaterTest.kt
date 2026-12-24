package fr.kurzawa.abeille

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Le fichier `abeille.txt` écrit par `publier.sh`. */
class UpdaterTest {
    @Test
    fun `version plus recente proposee avec ses nouveautes`() {
        assertEquals(AppUpdate(5, "2.3", "Bouton Tare\nCourbe"), parseUpdate("5\n2.3\nBouton Tare\nCourbe\n", installed = 4))
        assertEquals(AppUpdate(5, "2.3", ""), parseUpdate("5\r\n2.3\r\n", installed = 4))
    }

    @Test
    fun `meme version ou plus ancienne ignoree`() {
        assertNull(parseUpdate("4\n2.2\n", installed = 4))
        assertNull(parseUpdate("3\n2.1\n", installed = 4))
    }

    @Test
    fun `fichier illisible ignore`() {
        assertNull(parseUpdate("", installed = 4))
        assertNull(parseUpdate("<html>Connexion au Wi-Fi</html>", installed = 4))
        assertNull(parseUpdate("5", installed = 4))
    }
}
