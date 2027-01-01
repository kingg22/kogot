@file:Suppress("NOTHING_TO_INLINE")

package io.github.kingg22.godot.api

import kotlinx.cinterop.CPointed
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.FloatVar
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.LongVar
import kotlinx.cinterop.UByteVar
import kotlinx.cinterop.get
import kotlinx.cinterop.interpretCPointer
import kotlinx.cinterop.nativeNullPtr
import kotlinx.cinterop.pointed
import kotlinx.cinterop.set
import kotlinx.cinterop.value

// Not `Long.toCPointer()`: it is not inline, and made reading a byte in a loop four times slower.
@PublishedApi
internal inline fun <T : CPointed> NativePointer<*>.cPointer(): CPointer<T> =
    checkNotNull(interpretCPointer<T>(nativeNullPtr + address)) { "NULL NativePointer" }

public actual inline var NativePointer<Int32>.value: Int
    get() = get(0)
    set(value) = set(0, value)

public actual inline operator fun NativePointer<Int32>.get(index: Int): Int = cPointer<IntVar>()[index]

public actual inline operator fun NativePointer<Int32>.set(index: Int, value: Int) {
    cPointer<IntVar>()[index] = value
}

public actual inline var NativePointer<UInt8>.value: UByte
    get() = get(0)
    set(value) = set(0, value)

public actual inline operator fun NativePointer<UInt8>.get(index: Int): UByte = cPointer<UByteVar>()[index]

public actual inline operator fun NativePointer<UInt8>.set(index: Int, value: UByte) {
    cPointer<UByteVar>()[index] = value
}

public actual inline var NativePointer<Float32>.value: Float
    get() = get(0)
    set(value) = set(0, value)

public actual inline operator fun NativePointer<Float32>.get(index: Int): Float = cPointer<FloatVar>()[index]

public actual inline operator fun NativePointer<Float32>.set(index: Int, value: Float) {
    cPointer<FloatVar>()[index] = value
}

// A 64-bit pointer, which is every target Godot's extension API is generated for here.
public actual inline var <T : NativeType> NativePointer<NativePointer<T>>.value: NativePointer<T>
    get() = NativePointer(cPointer<LongVar>().pointed.value)
    set(value) {
        cPointer<LongVar>().pointed.value = value.address
    }
