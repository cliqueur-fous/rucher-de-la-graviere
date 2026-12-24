package fr.kurzawa.abeille.ui

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fr.kurzawa.abeille.BluetoothStatus
import fr.kurzawa.abeille.AppUpdate
import fr.kurzawa.abeille.HiveReading
import fr.kurzawa.abeille.HiveUiState
import fr.kurzawa.abeille.Link
import fr.kurzawa.abeille.Measure
import fr.kurzawa.abeille.MeasureKind
import fr.kurzawa.abeille.PairedDevice
import fr.kurzawa.abeille.RunningMeasure
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * L'écran réel, nourri d'états réels, actions relevées. Chaque scénario enregistre une capture
 * de l'écran entier dans les fichiers de l'appli (dossier « captures »).
 */
@RunWith(AndroidJUnit4::class)
class HiveScreenTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val actions = mutableListOf<HiveAction>()
    private val hc06 = PairedDevice("98:D3:31:F5:2A:10", "HC-06")
    private val earbuds = PairedDevice("4C:87:5D:12:9E:01", "Écouteurs")
    private val now = System.currentTimeMillis()
    private val hour = 3_600_000L
    private val day = 24 * hour

    /** Neuf jours de miellée : la ruche prend un peu moins de 3 kg. Température absente, comme le boîtier actuel. */
    private val history = listOf(
        38.4 to 9 * day, 38.9 to 8 * day, 39.6 to 7 * day, 39.4 to 6 * day, 40.1 to 4 * day,
        40.0 to 3 * day, 40.6 to day + 3 * hour, 41.2 to 2 * hour,
    ).mapIndexed { i, (weight, ago) -> Measure(HiveReading(weight, null, 58.0 + i % 4), now - ago) }

    private val connected = HiveUiState(
        devices = listOf(hc06, earbuds),
        link = Link.Connected(hc06),
        lastMeasure = history.last(),
        history = history,
    )

    private fun show(state: HiveUiState) {
        rule.runOnUiThread { rule.activity.enableEdgeToEdge() }
        rule.setContent { AbeilleTheme { HiveScreen(state) { actions += it } } }
        rule.waitForIdle()
    }

    private fun capture(name: String) {
        rule.waitForIdle()
        SystemClock.sleep(400) // Laisse le dernier cadre arriver à l'écran.
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val bitmap = instrumentation.uiAutomation.takeScreenshot()
        val dir = File(instrumentation.targetContext.getExternalFilesDir(null), "captures").apply { mkdirs() }
        val file = File(dir, "$name.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("capture : ${file.absolutePath}")
    }

    @Test
    fun nonConnecte_proposeDeConnecterPuisChoisirLeBoitier() {
        show(connected.copy(link = Link.Idle))
        rule.onNodeWithText("Boîtier non connecté").assertIsDisplayed()
        capture("1-accueil-non-connecte")
        rule.onNodeWithText("Connecter le boîtier").performClick()
        rule.onNodeWithText("Choisir le boîtier").assertIsDisplayed()
        capture("2-choix-du-boitier")
        rule.onNodeWithText("HC-06").performClick()
        println("actions : $actions")
        assertEquals(listOf(HiveAction.PickDevice(hc06)), actions)
    }

    @Test
    fun connecte_affichePoidsEcartEtPermetDePeser() {
        show(connected)
        rule.onNodeWithText("Connecté à HC-06").assertIsDisplayed()
        rule.onNodeWithText("41,2").assertIsDisplayed()
        rule.onNodeWithText("+0,6 kg depuis", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Non transmise par le boîtier").assertIsDisplayed()
        capture("3-connecte")
        rule.onNodeWithText("Peser la ruche").performClick()
        assertEquals(listOf(HiveAction.Weigh), actions)
    }

    @Test
    fun courbeEtListeDesPesees() {
        show(connected)
        rule.onNodeWithText("Évolution du poids").assertIsDisplayed()
        rule.onNodeWithText("Touchez une pesée ratée pour la supprimer, ici ou sur la courbe.").performScrollTo().assertIsDisplayed()
        capture("4-evolution")
    }

    @Test
    fun peseeEnCours_afficheLaDureeEtPermetDAnnuler() {
        show(connected.copy(running = RunningMeasure(MeasureKind.Weigh, now - 37_000)))
        rule.onNodeWithText("Pesée en cours", substring = true).assertIsDisplayed()
        capture("5-pesee-en-cours")
        rule.onNodeWithText("Annuler la mesure").performClick()
        assertEquals(listOf(HiveAction.CancelMeasure), actions)
    }

    @Test
    fun nouvelleVersion_proposeeEtInstallableEnUnAppui() {
        show(connected.copy(update = AppUpdate(99, "9.9", "Bouton Tare à côté de Peser.")))
        rule.onNodeWithText("Nouvelle version 9.9").assertIsDisplayed()
        capture("9-mise-a-jour")
        rule.onNodeWithText("Mettre à jour").performClick()
        assertEquals(listOf(HiveAction.InstallUpdate), actions)
    }

    @Test
    fun tare_aCoteDePeser_apresConfirmation() {
        show(connected)
        rule.onNodeWithText("Tare").assertIsDisplayed()
        rule.onNodeWithText("Peser la ruche").assertIsDisplayed()
        rule.onNodeWithText("Tare").performClick()
        rule.onNodeWithText("Faire la tare ?").assertIsDisplayed()
        capture("6-tare")
        assertEquals(emptyList<HiveAction>(), actions)
        rule.onNodeWithText("Faire la tare").performClick()
        assertEquals(listOf(HiveAction.Zero), actions)
    }

    @Test
    fun tareFaite_afficheeSansEntrerDansLHistorique() {
        show(connected.copy(lastMeasure = Measure(HiveReading(0.0, 20.3, 58.0), now)))
        rule.onNodeWithText("Tare faite", substring = true).assertIsDisplayed()
        capture("7-tare-faite")
    }

    @Test
    fun pointDeLaCourbe_toucheEtSupprimeApresConfirmation() {
        show(connected)
        val chart = rule.onNodeWithContentDescription("Courbe du poids", substring = true)
        chart.performScrollTo()
        rule.onNodeWithText("Supprimer").assertDoesNotExist()
        chart.performTouchInput { click(topRight + Offset(-12.dp.toPx(), 24.dp.toPx())) }
        capture("8-point-touche")
        rule.onNodeWithText("Supprimer").performClick()
        rule.onNodeWithText("Supprimer cette pesée ?").assertIsDisplayed()
        assertEquals(emptyList<HiveAction>(), actions)
        rule.onAllNodesWithText("Supprimer").onLast().performClick()
        assertEquals(listOf(HiveAction.DeleteMeasure(history.last())), actions)
    }

    @Test
    fun peseeRatee_supprimeeApresConfirmation() {
        show(connected)
        val wrong = history[3]
        rule.onNodeWithText(formatTakenAt(wrong.takenAt, now).replaceFirstChar { it.uppercase() })
            .performScrollTo()
            .performClick()
        rule.onNodeWithText("Supprimer cette pesée ?").assertIsDisplayed()
        capture("7-suppression")
        rule.onNodeWithText("Supprimer").performClick()
        assertEquals(listOf(HiveAction.DeleteMeasure(wrong)), actions)
    }

    @Test
    fun bluetoothNonAutorise_expliqueEtDemande() {
        show(HiveUiState(bluetooth = BluetoothStatus.PermissionNeeded))
        rule.onNodeWithText("Autorisation nécessaire").assertIsDisplayed()
        rule.onNodeWithText("Aucune pesée pour l'instant").assertIsDisplayed()
        capture("8-autorisation")
        rule.onNodeWithText("Autoriser le Bluetooth").performClick()
        assertEquals(listOf(HiveAction.FixBluetooth), actions)
    }
}
