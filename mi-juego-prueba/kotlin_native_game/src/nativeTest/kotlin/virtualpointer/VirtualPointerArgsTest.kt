@file:OptIn(ExperimentalForeignApi::class)

package io.github.kingg22.godot.test.virtualpointer

import io.github.kingg22.godot.api.GodotError
import io.github.kingg22.godot.api.Int32
import io.github.kingg22.godot.api.NativePointer
import io.github.kingg22.godot.api.UInt8
import io.github.kingg22.godot.api.annotations.Godot
import io.github.kingg22.godot.api.builtin.PackedByteArray
import io.github.kingg22.godot.api.core.refcounted.PacketPeerExtension
import io.github.kingg22.godot.api.core.refcounted.StreamPeerExtension
import io.github.kingg22.godot.api.get
import io.github.kingg22.godot.api.set
import io.github.kingg22.godot.api.toNativePointer
import io.github.kingg22.godot.api.value
import io.github.kingg22.godot.binding.instantiate
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.UByteVar
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.get
import kotlinx.cinterop.nativeHeap
import kotlinx.cinterop.set
import kotlin.test.Test
import kotlin.test.assertEquals

/** Keeps what the engine writes and hands it back, through the buffers of `_put_data` and `_get_data`. */
@Godot
class EchoStream : StreamPeerExtension() {
    val stored = mutableListOf<UByte>()

    override fun _putData(data: NativePointer<UInt8>, bytes: Int, rSent: NativePointer<Int32>): GodotError {
        repeat(bytes) { stored.add(data[it]) }
        rSent.value = bytes
        return GodotError.OK
    }

    override fun _getData(rBuffer: NativePointer<UInt8>, rBytes: Int, rReceived: NativePointer<Int32>): GodotError {
        repeat(rBytes) { rBuffer[it] = stored[it] }
        rReceived.value = rBytes
        return GodotError.OK
    }
}

/** The engine reads the packet from a buffer the override owns, through a `const uint8_t **`. */
@Godot
class OnePacketPeer : PacketPeerExtension() {
    val stored = mutableListOf<UByte>()
    private val packet = nativeHeap.allocArray<UByteVar>(PACKET_SIZE)

    override fun _putPacket(buffer: NativePointer<UInt8>, bufferSize: Int): GodotError {
        repeat(bufferSize) { stored.add(buffer[it]) }
        return GodotError.OK
    }

    override fun _getPacket(
        rBuffer: NativePointer<NativePointer<UInt8>>,
        rBufferSize: NativePointer<Int32>,
    ): GodotError {
        repeat(PACKET_SIZE) { packet[it] = (it + 1).toUByte() }
        rBuffer.value = packet.toNativePointer()
        rBufferSize.value = PACKET_SIZE
        return GodotError.OK
    }

    private companion object {
        const val PACKET_SIZE = 3
    }
}

class VirtualPointerArgsTest {
    private fun bytes(vararg values: Long): PackedByteArray = PackedByteArray().also { array ->
        values.forEach { val _ = array.append(it) }
    }

    @Test
    fun theEngineWritesAndReadsThroughThePointersOfAStream() {
        val stream = instantiate<EchoStream>()
        bytes(7, 200, 9).use { assertEquals(GodotError.OK, stream.putData(it)) }

        assertEquals(listOf<UByte>(7u, 200u, 9u), stream.stored.toList())
        stream.getData(3).use { result ->
            result.get(1).use { data -> data.toPackedByteArray().use { assertEquals(200L, it.get(1)) } }
        }
    }

    @Test
    fun aPacketPeerReceivesAndReturnsPackets() {
        val peer = instantiate<OnePacketPeer>()
        bytes(4, 5).use { assertEquals(GodotError.OK, peer.putPacket(it)) }

        assertEquals(listOf<UByte>(4u, 5u), peer.stored.toList())
        peer.getPacket().use { packet ->
            assertEquals(3, packet.size())
            assertEquals(3L, packet.get(2))
        }
    }
}
