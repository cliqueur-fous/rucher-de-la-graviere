package fr.kurzawa.abeille.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingFlat
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Hive
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Scale
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.kurzawa.abeille.BluetoothStatus
import fr.kurzawa.abeille.HiveUiState
import fr.kurzawa.abeille.Link
import fr.kurzawa.abeille.Measure
import fr.kurzawa.abeille.MeasureKind
import fr.kurzawa.abeille.PairedDevice
import fr.kurzawa.abeille.lastWeightChange
import kotlinx.coroutines.delay

sealed interface HiveAction {
    data class PickDevice(val device: PairedDevice) : HiveAction
    data object Disconnect : HiveAction
    data object Weigh : HiveAction
    data object Zero : HiveAction
    data object CancelMeasure : HiveAction
    data object ClearZero : HiveAction
    data class DeleteMeasure(val measure: Measure) : HiveAction
    data object FixBluetooth : HiveAction
    data object OpenBluetoothSettings : HiveAction
    data object MessageShown : HiveAction
}

/** Pesées listées sous la courbe, puis par paquets à la demande. */
private const val ROWS_PER_PAGE = 6

@Composable
fun HiveScreen(state: HiveUiState, onAction: (HiveAction) -> Unit) {
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(1_000)
            value = System.currentTimeMillis()
        }
    }
    var showDevices by rememberSaveable { mutableStateOf(false) }
    var confirmZero by rememberSaveable { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<Measure?>(null) }
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(state.message) {
        val message = state.message ?: return@LaunchedEffect
        snackbar.showSnackbar(message)
        onAction(HiveAction.MessageShown)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = { BottomAction(state, onAction, onOpenDevices = { showDevices = true }) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Header(state, onOpenDevices = { showDevices = true })
            BluetoothNotice(state.bluetooth)
            WeightCard(state, now)
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                val reading = state.lastMeasure?.reading
                MetricCard(
                    icon = Icons.Rounded.Thermostat,
                    label = "Température",
                    value = reading?.temperature,
                    decimals = 1,
                    unit = "°C",
                    caption = if (reading != null && reading.temperature == null) "Non transmise par le boîtier" else null,
                    modifier = Modifier.weight(1f),
                )
                MetricCard(
                    icon = Icons.Rounded.WaterDrop,
                    label = "Humidité",
                    value = reading?.humidity,
                    decimals = 0,
                    unit = "%",
                    caption = null,
                    modifier = Modifier.weight(1f),
                )
            }
            HistoryCard(state.history, now, onSelect = { toDelete = it })
            ZeroCard(state, onZero = { confirmZero = true }, onClear = { onAction(HiveAction.ClearZero) })
        }
    }

    if (showDevices) {
        DeviceSheet(state, onDismiss = { showDevices = false }, onAction = onAction)
    }
    if (confirmZero) {
        AlertDialog(
            onDismissRequest = { confirmZero = false },
            icon = { Icon(Icons.Rounded.RestartAlt, contentDescription = null) },
            title = { Text("Balance vide ?") },
            text = {
                Text(
                    "Retirez tout ce qui est posé sur la balance. La pesée qui suit devient le zéro, " +
                        "retiré de toutes les pesées suivantes. Comptez jusqu'à 2 minutes.",
                )
            },
            confirmButton = {
                Button(onClick = {
                    confirmZero = false
                    onAction(HiveAction.Zero)
                }) { Text("Mettre à zéro") }
            },
            dismissButton = { TextButton(colors = linkColors(), onClick = { confirmZero = false }) { Text("Annuler") } },
        )
    }
    toDelete?.let { measure ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Supprimer cette pesée ?") },
            text = {
                Text(
                    "${formatValue(measure.reading.weight, 1)} kg, ${formatTakenAt(measure.takenAt, now)}. " +
                        "Elle disparaîtra de la courbe.",
                )
            },
            confirmButton = {
                Button(onClick = {
                    toDelete = null
                    onAction(HiveAction.DeleteMeasure(measure))
                }) { Text("Supprimer") }
            },
            dismissButton = { TextButton(colors = linkColors(), onClick = { toDelete = null }) { Text("Garder") } },
        )
    }
}

@Composable
private fun Header(state: HiveUiState, onOpenDevices: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(colors.primary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Hive, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("Ma ruche", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            LinkStatus(state.link)
        }
        FilledTonalIconButton(onClick = onOpenDevices, enabled = state.bluetooth == BluetoothStatus.Ready) {
            Icon(Icons.Rounded.Bluetooth, contentDescription = "Choisir le boîtier")
        }
    }
}

@Composable
private fun LinkStatus(link: Link) {
    val colors = MaterialTheme.colorScheme
    val (dot, text) = when (link) {
        Link.Idle -> colors.outline to "Boîtier non connecté"
        is Link.Connecting -> colors.primary to "Connexion à ${link.device.name}…"
        is Link.Connected -> successColor() to "Connecté à ${link.device.name}"
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dot),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun BluetoothNotice(status: BluetoothStatus) {
    val (title, body) = when (status) {
        BluetoothStatus.Ready -> return
        BluetoothStatus.Unsupported -> "Pas de Bluetooth" to "Ce téléphone n'a pas de Bluetooth : il ne peut pas joindre le boîtier."
        BluetoothStatus.PermissionNeeded -> "Autorisation nécessaire" to
            "Android demande l'accès aux « Appareils à proximité » pour joindre le boîtier en Bluetooth."
        BluetoothStatus.Off -> "Bluetooth désactivé" to "Activez le Bluetooth pour joindre le boîtier."
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.BluetoothDisabled, contentDescription = null)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(body, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun WeightCard(state: HiveUiState, now: Long) {
    val colors = MaterialTheme.colorScheme
    val last = state.lastMeasure
    val weight = last?.reading?.weight
    // Le dernier affichage peut être un zéro qui vient d'être fait : il n'entre pas dans l'historique.
    val isZero = last != null && last != state.history.lastOrNull()
    val change = if (isZero) null else lastWeightChange(state.history)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = colors.primaryContainer, contentColor = colors.onPrimaryContainer),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Scale, contentDescription = null, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text("Poids de la ruche", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                AnimatedContent(
                    targetState = formatValue(weight, 1),
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "poids",
                ) { text ->
                    Text(text, style = MaterialTheme.typography.displayLarge, fontWeight = FontWeight.SemiBold)
                }
                if (weight != null) {
                    Text(
                        "kg",
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.padding(start = 6.dp, bottom = 8.dp),
                    )
                }
            }
            change?.let { (delta, previous) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val trend = when {
                        formatSigned(delta, 1).startsWith("+") -> Icons.AutoMirrored.Rounded.TrendingUp
                        formatSigned(delta, 1) == formatValue(0.0, 1) -> Icons.AutoMirrored.Rounded.TrendingFlat
                        else -> Icons.AutoMirrored.Rounded.TrendingDown
                    }
                    Icon(trend, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "${formatSigned(delta, 1)} kg depuis ${formatTakenAt(previous.takenAt, now)}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            val running = state.running
            if (running != null) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.onPrimaryContainer,
                    trackColor = colors.onPrimaryContainer.copy(alpha = 0.15f),
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "${if (running.kind == MeasureKind.Zero) "Remise à zéro" else "Pesée"} en cours · " +
                        formatElapsed(now - running.startedAt),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "Le boîtier fait la moyenne de 1 000 pesées : comptez jusqu'à 2 minutes.",
                    style = MaterialTheme.typography.bodySmall,
                )
            } else {
                Text(
                    when {
                        last == null -> "Aucune pesée pour l'instant"
                        isZero -> "Remise à zéro faite ${formatTakenAt(last.takenAt, now)}"
                        else -> "Pesée ${formatTakenAt(last.takenAt, now)}"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun MetricCard(
    icon: ImageVector,
    label: String,
    value: Double?,
    decimals: Int,
    unit: String,
    caption: String?,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Card(
        modifier,
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerHigh),
    ) {
        Column(Modifier.padding(20.dp)) {
            Icon(icon, contentDescription = null, tint = colors.secondary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.height(10.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(formatValue(value, decimals), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
                if (value != null) {
                    Text(
                        unit,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, bottom = 3.dp),
                    )
                }
            }
            if (caption != null) {
                Text(caption, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun HistoryCard(history: List<Measure>, now: Long, onSelect: (Measure) -> Unit) {
    val colors = MaterialTheme.colorScheme
    var shown by rememberSaveable { mutableIntStateOf(ROWS_PER_PAGE) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerHigh),
    ) {
        Column(Modifier.padding(20.dp)) {
            Text("Évolution du poids", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(12.dp))
            WeightChart(history)
            if (history.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Text("Pesées", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                history.asReversed().take(shown).forEach { measure ->
                    HistoryRow(measure, now, onClick = { onSelect(measure) })
                }
                if (history.size > shown) {
                    TextButton(colors = linkColors(), onClick = { shown += ROWS_PER_PAGE * 3 }) {
                        Text("Afficher plus (${history.size - shown} de plus)")
                    }
                }
                Text(
                    "Touchez une pesée ratée pour la supprimer.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun HistoryRow(measure: Measure, now: Long, onClick: () -> Unit) {
    val reading = measure.reading
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            formatTakenAt(measure.takenAt, now).replaceFirstChar { it.uppercase() },
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Text(
            "${formatValue(reading.weight, 1)} kg",
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            listOfNotNull(
                reading.temperature?.let { "${formatValue(it, 1)} °C" },
                reading.humidity?.let { "${formatValue(it, 0)} %" },
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = Modifier.width(92.dp),
        )
    }
}

@Composable
private fun ZeroCard(state: HiveUiState, onZero: () -> Unit, onClear: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = colors.background),
    ) {
        Row(
            Modifier.padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.RestartAlt, contentDescription = null, tint = colors.secondary)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Remise à zéro", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    if (state.weightOffset == 0.0) {
                        "Balance vide, elle doit afficher 0. Sinon, remettez-la à zéro."
                    } else {
                        "La balance vide affichait ${formatValue(state.weightOffset, 2)} kg : retiré de chaque pesée."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            TextButton(colors = linkColors(), onClick = onZero, enabled = state.link is Link.Connected && state.running == null) {
                Text("Mettre à zéro")
            }
        }
        if (state.weightOffset != 0.0) {
            TextButton(colors = linkColors(), onClick = onClear, modifier = Modifier.padding(start = 46.dp, bottom = 8.dp)) {
                Text("Annuler la correction")
            }
        }
    }
}

@Composable
private fun BottomAction(state: HiveUiState, onAction: (HiveAction) -> Unit, onOpenDevices: () -> Unit) {
    if (state.bluetooth == BluetoothStatus.Unsupported) return
    Surface(color = MaterialTheme.colorScheme.background) {
        Box(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            val size = Modifier
                .fillMaxWidth()
                .height(58.dp)
            val label = MaterialTheme.typography.titleMedium
            when {
                state.bluetooth != BluetoothStatus.Ready -> Button(onClick = { onAction(HiveAction.FixBluetooth) }, modifier = size) {
                    Icon(Icons.Rounded.Bluetooth, contentDescription = null)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        if (state.bluetooth == BluetoothStatus.PermissionNeeded) "Autoriser le Bluetooth" else "Activer le Bluetooth",
                        style = label,
                    )
                }
                state.running != null -> OutlinedButton(onClick = { onAction(HiveAction.CancelMeasure) }, modifier = size) {
                    Text("Annuler la mesure", style = label)
                }
                state.link is Link.Connected -> Button(onClick = { onAction(HiveAction.Weigh) }, modifier = size) {
                    Icon(Icons.Rounded.Scale, contentDescription = null)
                    Spacer(Modifier.width(10.dp))
                    Text("Peser la ruche", style = label)
                }
                state.link is Link.Connecting -> Button(onClick = {}, enabled = false, modifier = size) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("Connexion…", style = label)
                }
                else -> Button(onClick = onOpenDevices, modifier = size) {
                    Icon(Icons.Rounded.Bluetooth, contentDescription = null)
                    Spacer(Modifier.width(10.dp))
                    Text("Connecter le boîtier", style = label)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeviceSheet(state: HiveUiState, onDismiss: () -> Unit, onAction: (HiveAction) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val connected = (state.link as? Link.Connected)?.device
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.surfaceContainerLow) {
        Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 24.dp)) {
            Text("Choisir le boîtier", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text(
                "Appareils appairés avec ce téléphone",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            if (state.devices.isEmpty()) {
                Text(
                    "Aucun appareil appairé.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            }
            state.devices.forEach { device ->
                val isCurrent = device.address == connected?.address
                ListItem(
                    headlineContent = { Text(device.name) },
                    supportingContent = { Text(device.address) },
                    leadingContent = {
                        Icon(
                            if (isCurrent) Icons.Rounded.BluetoothConnected else Icons.Rounded.Bluetooth,
                            contentDescription = null,
                        )
                    },
                    trailingContent = if (isCurrent) {
                        { Icon(Icons.Rounded.Check, contentDescription = "Connecté", tint = successColor()) }
                    } else {
                        null
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            if (!isCurrent) onAction(HiveAction.PickDevice(device))
                            onDismiss()
                        },
                )
            }
            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            Text(
                "Le boîtier s'appelle en général « HC-06 ». S'il n'est pas dans la liste, appairez-le d'abord " +
                    "dans les réglages Bluetooth du téléphone (code 1234).",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(colors = linkColors(), onClick = { onAction(HiveAction.OpenBluetoothSettings) }) { Text("Réglages Bluetooth") }
                Spacer(Modifier.weight(1f))
                if (connected != null) {
                    OutlinedButton(onClick = {
                        onAction(HiveAction.Disconnect)
                        onDismiss()
                    }) { Text("Déconnecter") }
                }
            }
        }
    }
}
