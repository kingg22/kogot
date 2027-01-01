package io.github.kingg22.godot.api

// Reading and writing through a typed NativePointer. As in C, nothing checks the bounds: the index has to be inside
// the buffer the engine documents. A NULL pointer throws.

/** The `int32_t` this points at. */
public expect var NativePointer<Int32>.value: Int

public expect operator fun NativePointer<Int32>.get(index: Int): Int

public expect operator fun NativePointer<Int32>.set(index: Int, value: Int)

/** The `uint8_t` this points at. */
public expect var NativePointer<UInt8>.value: UByte

public expect operator fun NativePointer<UInt8>.get(index: Int): UByte

public expect operator fun NativePointer<UInt8>.set(index: Int, value: UByte)

/** The `float` this points at. */
public expect var NativePointer<Float32>.value: Float

public expect operator fun NativePointer<Float32>.get(index: Int): Float

public expect operator fun NativePointer<Float32>.set(index: Int, value: Float)

/** The pointer stored where this one points: C's `*pp`. */
public expect var <T : NativeType> NativePointer<NativePointer<T>>.value: NativePointer<T>
