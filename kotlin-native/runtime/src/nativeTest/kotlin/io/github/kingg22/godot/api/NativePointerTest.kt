package io.github.kingg22.godot.api

import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.LongVar
import kotlinx.cinterop.UByteVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.value
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NativePointerTest {
    @Test
    fun aCinteropPointerRoundTripsThroughItsAddress() = memScoped {
        val number = alloc<IntVar> { value = 42 }

        val pointer = number.ptr.toNativePointer()

        assertEquals(42, pointer.toCPointer()!!.reinterpret<IntVar>().pointed.value)
        assertEquals(pointer, pointer.toCPointer().toNativePointer())
    }

    @Test
    fun aTypedPointerReadsAndWritesTheBuffer() = memScoped {
        val buffer = allocArray<UByteVar>(2)
        val pointer: NativePointer<UInt8> = buffer.toNativePointer()

        pointer.value = 7u
        pointer[1] = 200u

        assertEquals(7u, pointer[0])
        assertEquals(200u, pointer[1])
    }

    @Test
    fun aDoublePointerStoresAPointer() = memScoped {
        val slot = alloc<LongVar>()
        val number = alloc<IntVar> { value = 5 }
        val outer = NativePointer<NativePointer<Int32>>(slot.ptr.toNativePointer().address)

        outer.value = number.ptr.toNativePointer()

        assertEquals(5, outer.value.value)
    }

    @Test
    fun nullIsTheZeroAddress() {
        val pointer = (null as COpaquePointer?).toNativePointer()

        assertTrue(pointer.isNull)
        assertNull(pointer.toCPointer())
    }
}
