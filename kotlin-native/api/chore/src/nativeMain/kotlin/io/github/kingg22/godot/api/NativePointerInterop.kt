package io.github.kingg22.godot.api

import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.FloatVar
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.UByteVar
import kotlinx.cinterop.toCPointer
import kotlinx.cinterop.toLong

/** This address as a `kotlinx.cinterop` pointer, `null` for `NULL`. */
public fun NativePointer<*>.toCPointer(): COpaquePointer? = address.toCPointer()

/** The address of this `kotlinx.cinterop` pointer, `NULL` when it is `null`. */
public fun CPointer<*>?.toNativePointer(): OpaquePointer = NativePointer(toLong())

/** The address of this buffer, `NULL` when it is `null`. */
public fun CPointer<IntVar>?.toNativePointer(): NativePointer<Int32> = NativePointer(toLong())

/** The address of this buffer, `NULL` when it is `null`. */
public fun CPointer<UByteVar>?.toNativePointer(): NativePointer<UInt8> = NativePointer(toLong())

/** The address of this buffer, `NULL` when it is `null`. */
public fun CPointer<FloatVar>?.toNativePointer(): NativePointer<Float32> = NativePointer(toLong())
