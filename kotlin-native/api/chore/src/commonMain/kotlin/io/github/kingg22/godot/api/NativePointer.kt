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
 * On Kotlin/Native, `toCPointer()` and `toNativePointer()` convert from and to `kotlinx.cinterop` pointers.
 */
public value class NativePointer<out T : NativeType>(public val address: Long) {
    public val isNull: Boolean get() = address == 0L
}

/** C's `void*`: a pointer to memory of unknown shape, which any [NativePointer] can be passed as. */
public typealias OpaquePointer = NativePointer<NativeType>
