package fr.kurzawa.abeille

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.os.Build
import android.widget.Toast
import androidx.core.content.IntentCompat
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import java.net.URL

/** Dernière version publiée par `publier.sh` : l'APK, et `abeille.txt` (numéro, nom, nouveautés). */
private const val RELEASE_URL = "https://github.com/cliqueur-fous/rucher-de-la-graviere/releases/latest/download"

data class AppUpdate(val versionCode: Long, val versionName: String, val notes: String)

/** Lit `abeille.txt` ; null s'il est illisible ou s'il n'annonce rien de plus récent que [installed]. */
fun parseUpdate(text: String, installed: Long): AppUpdate? {
    val lines = text.trim().lines().map { it.trim() }
    val versionCode = lines[0].toLongOrNull() ?: return null
    if (versionCode <= installed || lines.size < 2) return null
    return AppUpdate(versionCode, lines[1], lines.drop(2).joinToString("\n"))
}

class Updater(private val context: Context) {
    val installed: PackageInfo get() = context.packageManager.getPackageInfo(context.packageName, 0)

    /** La version à proposer, ou null si l'appli est à jour. */
    suspend fun check(): AppUpdate? = withContext(Dispatchers.IO) {
        try {
            val latest = download("abeille.txt").use { it.readBytes().decodeToString() }
            parseUpdate(latest, PackageInfoCompat.getLongVersionCode(installed))
        } catch (_: IOException) {
            throw HiveException("Vérification impossible : pas de connexion à Internet.")
        }
    }

    /**
     * Télécharge l'APK et le confie à Android, qui refuse toute signature différente de celle de l'appli.
     * Android 12 et plus : sans confirmation. Avant : une fenêtre « Mettre à jour » (voir [InstallReceiver]).
     */
    suspend fun install() = withContext(Dispatchers.IO) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                download("abeille.apk").use { apk ->
                    session.openWrite("abeille.apk", 0, -1).use { output ->
                        apk.copyTo(output)
                        session.fsync(output)
                    }
                }
                val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                val result = PendingIntent.getBroadcast(
                    context, id, Intent(context, InstallReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or mutable,
                )
                session.commit(result.intentSender)
            }
        } catch (_: IOException) {
            installer.abandonSession(id)
            throw HiveException("Téléchargement interrompu. Vérifiez la connexion à Internet.")
        }
    }

    private fun download(file: String): InputStream = URL("$RELEASE_URL/$file").openConnection().run {
        connectTimeout = 10_000
        readTimeout = 30_000
        useCaches = false
        getInputStream()
    }
}

/** Réponse d'Android à l'installation : demande la confirmation si besoin, signale un échec. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_SUCCESS -> Unit
            PackageInstaller.STATUS_PENDING_USER_ACTION ->
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                    ?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            else -> Toast.makeText(context, "La mise à jour n'a pas été installée.", Toast.LENGTH_LONG).show()
        }
    }
}
