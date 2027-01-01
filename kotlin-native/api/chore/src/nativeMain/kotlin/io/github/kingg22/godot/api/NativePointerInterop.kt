package io.github.kingg22.godot.api

import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.toCPointer
import kotlinx.cinterop.toLong

/** This address as a `kotlinx.cinterop` pointer, `null` for `NULL`. */
public fun NativePointer<*>.toCPointer(): COpaquePointer? = address.toCPointer()

/** The address of this `kotlinx.cinterop` pointer, `NULL` when it is `null`. */
public fun CPointer<*>?.toNativePointer(): OpaquePointer = NativePointer(toLong())
