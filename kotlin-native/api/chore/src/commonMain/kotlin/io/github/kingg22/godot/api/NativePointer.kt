package io.github.kingg22.godot.api

/**
 * What a [NativePointer] points at. The subtypes only type the pointer: they are never instantiated.
 */
public interface NativeType

/**
 * The address of memory that is not a Godot object, such as the `void*` the engine takes and gives.
 *
 * It is only the address: nothing says how long the memory lives, so keep it no longer than the engine documents.
 * An [address] of `0` is C's `NULL`.
 *
 * What it points at decides how it can be read: see the extensions on `NativePointer<Int32>` and the like. It is
 * itself a [NativeType], so `NativePointer<NativePointer<UInt8>>` is C's `uint8_t **`.
 *
 * On Kotlin/Native, `toCPointer()` and `toNativePointer()` convert from and to `kotlinx.cinterop` pointers.
 */
public value class NativePointer<out T : NativeType>(public val address: Long) : NativeType {
    public val isNull: Boolean get() = address == 0L
}

/** C's `void*`: a pointer to memory of unknown shape, which any [NativePointer] can be passed as. */
public typealias OpaquePointer = NativePointer<NativeType>
