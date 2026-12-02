package cl.pokedex.iot

import java.util.ArrayDeque
import java.util.UUID

object BleProtocol {
    val SERVICE: UUID = UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9e")
    val RX: UUID = UUID.fromString("6e400002-b5a3-f393-e0a9-e50e24dcca9e")
    val TX: UUID = UUID.fromString("6e400003-b5a3-f393-e0a9-e50e24dcca9e")
    val AUTH: UUID = UUID.fromString("6e400004-b5a3-f393-e0a9-e50e24dcca9e")
    val CCC: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    // Compatible with the default ATT MTU (23), including older Android phones.
    const val PAYLOAD = 20
}

/** One GATT write at a time. Include the in-flight chunk in the memory limit. */
class BleWriteQueue(private val maxBytes: Int = DeviceProtocol.MAX_BYTES * 2 + 2) {
    private val chunks = ArrayDeque<ByteArray>()
    private var size = 0
    fun add(bytes: ByteArray) {
        require(bytes.isNotEmpty() && size + bytes.size <= maxBytes) { "Demasiados datos pendientes de Bluetooth." }
        bytes.asList().chunked(BleProtocol.PAYLOAD).forEach { chunks.addLast(it.toByteArray()) }
        size += bytes.size
    }
    fun peek(): ByteArray? = chunks.peekFirst()
    fun acknowledge() { size -= chunks.removeFirst().size }
    fun clear() { chunks.clear(); size = 0 }
}

class BleRetryPolicy(private val maximum: Int = 5) {
    var attempts = 0; private set
    fun nextDelay(): Long? = if (attempts >= maximum) null else 2_000L * ++attempts
    fun reset() { attempts = 0 }
}
