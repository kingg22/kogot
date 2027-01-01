package io.github.kingg22.godot.api

import kotlinx.cinterop.CPointer
import kotlinx.cinterop.CStructVar
import kotlinx.cinterop.interpretPointed
import kotlinx.cinterop.nativeNullPtr
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.toLong

// Native structures, such as `Glyph`, are cinterop structures, so what reads them only exists on Kotlin/Native.

/** The structure this points at: a view of that memory, not a copy. A NULL pointer throws. */
public inline val <reified T> NativePointer<T>.pointed: T where T : CStructVar, T : NativeType
    get() = interpretPointed(nativeNullPtr + address)

/** The structure [index] of the array this points at. As in C, nothing checks the bounds. */
public inline operator fun <reified T> NativePointer<T>.get(index: Int): T where T : CStructVar, T : NativeType =
    interpretPointed(nativeNullPtr + (address + index * sizeOf<T>()))

/** The address of this structure or array, `NULL` when it is `null`. */
public fun <T> CPointer<T>?.toNativePointer(): NativePointer<T> where T : CStructVar, T : NativeType =
    NativePointer(toLong())
