@file:Suppress("NOTHING_TO_INLINE")

package io.github.kingg22.godot.api

/**
 * A [NativePointer] to the first element of an array, as in C. It is the same type as a pointer to one value: the alias
 * only says which of the two a declaration means.
 */
public typealias NativeArray<T> = NativePointer<T>

/**
 * A view of a C structure that lives in native memory, such as `Glyph`: it reads and writes that memory, it is not a
 * copy. It is only valid while the memory is.
 */
public interface NativeStruct : NativeType {
    /** The memory this is a view of. */
    public val pointer: NativePointer<NativeStruct>

    /** The size of the structure in C. */
    public val sizeBytes: Int
}

/** What is known about a [NativeStruct] without having one. The companion object of each structure implements it. */
public interface NativeStructType<T : NativeStruct> {
    /** The size of the structure in C. */
    public val sizeBytes: Int

    /** A view of the structure [pointer] points at. */
    public fun wrap(pointer: NativePointer<T>): T
}

/** The address of the structure [index] of the array. As in C, nothing checks the bounds. A NULL array throws. */
public inline fun <T : NativeStruct> NativePointer<T>.elementPointer(index: Int, sizeBytes: Int): NativePointer<T> {
    check(!isNull) { "NULL NativePointer" }
    return NativePointer(address + index.toLong() * sizeBytes)
}

/** A view of the structure [index] of [array], for code that is generic over the structure. */
public inline fun <T : NativeStruct> NativeStructType<T>.at(array: NativeArray<T>, index: Int = 0): T =
    wrap(array.elementPointer(index, sizeBytes))

/**
 * Zeroed memory for [count] structures, outside the garbage collector: it lives until [free] is called on it.
 */
public fun <T : NativeStruct> NativeStructType<T>.allocateArray(count: Int): NativeArray<T> {
    require(count > 0) { "The count of structures must be positive: $count" }
    return NativePointer(allocateZeroedMemory(count.toLong() * sizeBytes))
}

/** One zeroed structure, which lives until `pointer.free()`. */
public fun <T : NativeStruct> NativeStructType<T>.allocate(): T = wrap(allocateArray(1))

/** Frees memory from [allocate] or [allocateArray]. Memory the engine owns must not be freed here. */
public expect fun NativePointer<NativeType>.free()

@PublishedApi
internal expect fun allocateZeroedMemory(sizeBytes: Long): Long
