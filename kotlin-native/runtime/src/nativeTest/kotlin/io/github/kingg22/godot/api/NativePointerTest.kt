package io.github.kingg22.godot.api

import kotlinx.cinterop.IntVar
import kotlinx.cinterop.alloc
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
    fun nullIsTheZeroAddress() {
        val pointer = null.toNativePointer()

        assertTrue(pointer.isNull)
        assertNull(pointer.toCPointer())
    }
}
