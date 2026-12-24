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

/** Pèse et répond. Sans fin de ligne : le premier programme du boîtier n'accepte que ces cinq lettres. */
const val WEIGH_COMMAND = "start"

/** Balance vide : le boîtier enregistre son zéro, puis pèse et répond comme pour une pesée. */
const val ZERO_COMMAND = "zero"

/** Une pesée prend 2 s, une remise à zéro 4 s ; 2 s de plus si le boîtier vient de s'allumer. */
const val MEASURE_TIMEOUT_MS = 15_000L

/** Silence après lequel une ligne sans fin de ligne est considérée comme complète. */
private const val LINE_SILENCE_MS = 500L

private const val LINK_LOST = "La liaison avec le boîtier est coupée."

class HiveException(message: String) : Exception(message)

/** Liaison ouverte avec le boîtier. Un lecteur tourne en fond tant que le socket est ouvert. */
class HiveConnection private constructor(
    private val socket: BluetoothSocket,
    scope: CoroutineScope,
) : Closeable {
    private val packets = Channel<ByteArray>(Channel.UNLIMITED)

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

    /** Envoie une commande ([WEIGH_COMMAND] ou [ZERO_COMMAND]) et attend la ligne du boîtier. */
    suspend fun measure(command: String): HiveReading {
        // Une mesure annulée finit quand même par arriver : on jette ce qui traîne.
        do {
            val stale = packets.tryReceive()
        } while (stale.isSuccess)
        withContext(Dispatchers.IO) {
            try {
                socket.outputStream.write(command.toByteArray(Charsets.US_ASCII))
                socket.outputStream.flush()
            } catch (_: IOException) {
                throw HiveException(LINK_LOST)
            }
        }
        val first = withTimeoutOrNull(MEASURE_TIMEOUT_MS) { packets.receiveCatching() }
            ?: throw HiveException("Le boîtier n'a pas répondu.")
        var packet: ByteArray? = first.getOrNull() ?: throw HiveException(LINK_LOST)
        val assembler = FrameAssembler()
        while (packet != null) {
            assembler.append(packet)?.let { return parse(it) }
            packet = withTimeoutOrNull(LINE_SILENCE_MS) { packets.receiveCatching() }?.getOrNull()
        }
        return parse(assembler.flush().orEmpty())
    }

    private fun parse(line: String): HiveReading =
        parseHiveFrame(line) ?: throw HiveException("Réponse illisible du boîtier : « $line »")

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
