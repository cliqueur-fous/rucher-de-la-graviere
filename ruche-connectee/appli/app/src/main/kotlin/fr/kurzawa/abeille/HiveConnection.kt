package fr.kurzawa.abeille

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.Closeable
import java.io.IOException
import java.util.UUID

/** Port série Bluetooth standard (SPP), celui du module Bluetooth du boîtier. */
private val SERIAL_PORT_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

/** Pèse et répond. */
const val WEIGH_COMMAND = "start"

/** Tare : ce qui est posé compte pour 0. Le boîtier l'enregistre, puis pèse et répond comme pour une pesée. */
const val ZERO_COMMAND = "zero"

/** Règle l'échelle de la balance sur un poids connu, posé après la tare, puis pèse et répond. */
fun calibrateCommand(kilos: Double): String = "etalon $kilos"

/** Une pesée prend 2 s, une tare 4 s ; 4 s de plus si le boîtier s'allume ou fait un relevé. */
const val MEASURE_TIMEOUT_MS = 15_000L

private const val LINK_LOST = "La liaison avec le boîtier est coupée."
private const val JOURNAL_BROKEN = "Pesées automatiques mal reçues : elles seront redemandées à la prochaine connexion."

class HiveException(message: String) : Exception(message)

/** Liaison ouverte avec le boîtier. Un lecteur tourne en fond tant que le socket est ouvert. */
class HiveConnection private constructor(
    private val socket: BluetoothSocket,
    scope: CoroutineScope,
) : Closeable {
    private val packets = Channel<ByteArray>(Channel.UNLIMITED)
    private var assembler = FrameAssembler()

    private val reader = scope.launch(Dispatchers.IO) {
        val buffer = ByteArray(256)
        try {
            while (true) {
                val count = socket.inputStream.read(buffer)
                if (count < 0) break
                packets.send(buffer.copyOf(count))
            }
        } catch (_: IOException) {
            // Socket fermé ou boîtier hors de portée : la fin du lecteur signale la déconnexion.
        } finally {
            packets.close()
        }
    }

    /** Envoie [WEIGH_COMMAND], [ZERO_COMMAND] ou [calibrateCommand] et attend la pesée du boîtier. */
    suspend fun measure(command: String): HiveReading {
        send(command)
        val line = readLine()
        return parseHiveFrame(line) ?: throw HiveException("Réponse illisible du boîtier : « $line »")
    }

    /** Les relevés faits depuis [mark], ou tous ceux que le boîtier a gardés. */
    suspend fun journal(mark: SyncMark?): Journal {
        send("journal ${mark?.boot ?: 0} ${mark?.next ?: 0}")
        return readJournal()
    }

    /** Change l'intervalle des relevés automatiques ; l'en-tête renvoyé porte celui que le boîtier a retenu. */
    suspend fun setInterval(minutes: Int): JournalHeader {
        send("intervalle $minutes")
        return readJournal().header
    }

    private suspend fun readJournal(): Journal {
        val header = parseJournalHeader(readLine()) ?: throw HiveException(JOURNAL_BROKEN)
        val lines = List(header.count) { readLine() }
        if (readLine() != "fin") throw HiveException(JOURNAL_BROKEN)
        return Journal(header, lines)
    }

    private suspend fun send(command: String) {
        // Une mesure annulée finit quand même par arriver : on jette ce qui traîne.
        do {
            val stale = packets.tryReceive()
        } while (stale.isSuccess)
        assembler = FrameAssembler()
        withContext(Dispatchers.IO) {
            try {
                socket.outputStream.write("$command\n".toByteArray(Charsets.US_ASCII))
                socket.outputStream.flush()
            } catch (_: IOException) {
                throw HiveException(LINK_LOST)
            }
        }
    }

    private suspend fun readLine(): String {
        var packet = ByteArray(0) // D'abord les lignes déjà reçues.
        while (true) {
            assembler.append(packet)?.let { return it }
            val next = withTimeoutOrNull(MEASURE_TIMEOUT_MS) { packets.receiveCatching() }
                ?: throw HiveException("Le boîtier n'a pas répondu.")
            packet = next.getOrNull() ?: throw HiveException(LINK_LOST)
        }
    }

    /** Suspend jusqu'à la fin de la liaison, voulue ou non. */
    suspend fun awaitClosed() = reader.join()

    /** Ferme le socket, ce qui débloque le lecteur. */
    override fun close() {
        try {
            socket.close()
        } catch (_: IOException) {
            // Déjà fermé.
        }
    }

    companion object {
        /**
         * Ouvre la liaison. Le connect() Bluetooth est bloquant et non interruptible :
         * il va au bout même si l'appelant est annulé, pour que le socket ne soit jamais perdu.
         */
        @SuppressLint("MissingPermission") // Vérifiée par HiveViewModel avant tout appel.
        suspend fun open(device: BluetoothDevice, scope: CoroutineScope): HiveConnection =
            withContext(NonCancellable + Dispatchers.IO) {
                val socket = try {
                    device.createRfcommSocketToServiceRecord(SERIAL_PORT_UUID).connectOrClose()
                } catch (_: IOException) {
                    // Certains modules refusent la liaison chiffrée : second essai sans.
                    try {
                        device.createInsecureRfcommSocketToServiceRecord(SERIAL_PORT_UUID).connectOrClose()
                    } catch (_: IOException) {
                        throw HiveException("Impossible de joindre le boîtier. Est-il allumé, à portée, et libre (pas relié à un autre téléphone) ?")
                    }
                }
                HiveConnection(socket, scope)
            }

        @SuppressLint("MissingPermission")
        private fun BluetoothSocket.connectOrClose(): BluetoothSocket {
            try {
                connect()
                return this
            } catch (e: IOException) {
                try {
                    close()
                } catch (_: IOException) {
                    // Rien à libérer de plus.
                }
                throw e
            }
        }
    }
}
