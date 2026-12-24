package fr.kurzawa.abeille

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import fr.kurzawa.abeille.ui.AbeilleTheme
import fr.kurzawa.abeille.ui.HiveAction
import fr.kurzawa.abeille.ui.HiveScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AbeilleTheme {
                HiveRoute()
            }
        }
    }
}

/** « Appareils à proximité » n'existe qu'à partir d'Android 12, seul cas où HiveViewModel signale PermissionNeeded. */
@SuppressLint("InlinedApi")
private const val CONNECT_PERMISSION = Manifest.permission.BLUETOOTH_CONNECT

/** Relie l'écran au ViewModel et aux écrans système (autorisation, Bluetooth, réglages). */
@Composable
private fun HiveRoute(viewModel: HiveViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = LocalActivity.current
    var permissionBlocked by rememberSaveable { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // Après un refus définitif, Android ne montre plus la demande : il faut passer par les réglages de l'appli.
        permissionBlocked = !granted &&
            activity?.shouldShowRequestPermissionRationale(CONNECT_PERMISSION) == false
        viewModel.refresh()
    }
    val enableLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        viewModel.refresh()
    }

    val installPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (context.packageManager.canRequestPackageInstalls()) viewModel.installUpdate()
    }

    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose { }
    }

    HiveScreen(state) { action ->
        when (action) {
            is HiveAction.PickDevice -> viewModel.connect(action.device)
            HiveAction.Disconnect -> viewModel.disconnect()
            HiveAction.Weigh -> viewModel.weigh()
            HiveAction.Zero -> viewModel.tare()
            is HiveAction.Calibrate -> viewModel.calibrate(action.kilos)
            is HiveAction.SetInterval -> viewModel.setInterval(action.minutes)
            HiveAction.CancelMeasure -> viewModel.cancelMeasure()
            is HiveAction.DeleteMeasure -> viewModel.deleteMeasure(action.measure)
            HiveAction.MessageShown -> viewModel.messageShown()
            HiveAction.CheckUpdate -> viewModel.checkUpdate(asked = true)
            HiveAction.InstallUpdate -> if (context.packageManager.canRequestPackageInstalls()) {
                viewModel.installUpdate()
            } else {
                installPermissionLauncher.launch(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.fromParts("package", context.packageName, null)),
                )
            }
            HiveAction.OpenBluetoothSettings -> context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            HiveAction.FixBluetooth -> when (state.bluetooth) {
                BluetoothStatus.PermissionNeeded -> if (permissionBlocked) {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                    )
                } else {
                    permissionLauncher.launch(CONNECT_PERMISSION)
                }
                BluetoothStatus.Off -> enableLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                BluetoothStatus.Ready, BluetoothStatus.Unsupported -> Unit
            }
        }
    }
}
