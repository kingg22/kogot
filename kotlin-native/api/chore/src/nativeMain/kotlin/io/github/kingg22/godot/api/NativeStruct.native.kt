package io.github.kingg22.godot.api

import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.interpretCPointer
import kotlinx.cinterop.nativeNullPtr
import kotlinx.cinterop.toLong
import platform.posix.calloc
import platform.posix.free as posixFree

public actual fun NativePointer<NativeType>.free() {
    posixFree(interpretCPointer<ByteVar>(nativeNullPtr + address))
}

@PublishedApi
internal actual fun allocateZeroedMemory(sizeBytes: Long): Long =
    checkNotNull(calloc(1u, sizeBytes.toULong())) { "Out of memory allocating $sizeBytes bytes" }.toLong()
