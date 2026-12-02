package cl.pokedex.iot

import org.junit.Assert.*
import org.junit.Test

class BleProtocolTest {
    @Test fun defaultMtuChunksPreserveUtf8AndFrameOrderUntilAcknowledged() {
        val queue = BleWriteQueue()
        val data = ("{\"nombre\":\"Pokémon Eléctrico ♀\"}\n" + "{\"v\":1}\n").toByteArray()
        queue.add(data)
        val delivered = mutableListOf<Byte>()
        while (queue.peek() != null) {
            val packet = queue.peek()!!
            assertTrue(packet.size <= 20)
            assertArrayEquals(packet, queue.peek()) // An unacknowledged packet stays in flight.
            delivered.addAll(packet.toList()); queue.acknowledge()
        }
        assertArrayEquals(data, delivered.toByteArray())
    }
    @Test fun overflowCannotPartiallyEnqueueAFrameAndCloseClearsInFlightData() {
        val queue = BleWriteQueue(30)
        queue.add(ByteArray(21) { 1 })
        try { queue.add(ByteArray(10) { 2 }); fail("Overflow accepted") } catch (_: IllegalArgumentException) {}
        queue.acknowledge(); assertEquals(1, queue.peek()!!.size)
        queue.acknowledge(); assertNull(queue.peek())
        queue.add(ByteArray(30)); queue.clear(); assertNull(queue.peek())
        queue.add(ByteArray(30)); assertEquals(20, queue.peek()!!.size)
    }
    @Test fun retryStopsAfterFiveIncreasingWaitsAndCanStartFresh() {
        val policy = BleRetryPolicy()
        assertEquals(listOf(2000L,4000L,6000L,8000L,10000L), (1..5).map { policy.nextDelay() })
        assertNull(policy.nextDelay()); assertNull(policy.nextDelay())
        policy.reset(); assertEquals(2000L, policy.nextDelay())
    }
}
