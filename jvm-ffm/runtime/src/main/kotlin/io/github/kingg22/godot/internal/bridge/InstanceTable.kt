package io.github.kingg22.godot.internal.bridge

import java.util.concurrent.atomic.AtomicReferenceArray

/**
 * Maps the "instance pointer" Godot keeps for an extension object to its Kotlin instance. The pointer is a slot number,
 * so a callback reads one array element: no hashing and no boxing, like dereferencing a `StableRef` in Kotlin/Native.
 *
 * [add] and [remove] are synchronized; [get] is lock-free. The elements are atomic so that a callback running on another
 * thread sees what [add] and [remove] wrote without relying on how the engine hands the object over.
 */
internal class InstanceTable(initialCapacity: Int = 1024) {
    @Volatile
    private var slots = AtomicReferenceArray<Any?>(initialCapacity.coerceAtLeast(2))
    private var freeSlots = IntArray(16)
    private var freeCount = 0
    private var next = 1 // slot 0 would be the null pointer

    @Synchronized
    fun add(instance: Any): Long {
        val slot = if (freeCount > 0) freeSlots[--freeCount] else next++
        if (slot >= slots.length()) slots = grown()
        slots.setRelease(slot, instance)
        return slot.toLong()
    }

    operator fun get(pointer: Long): Any? {
        val current = slots
        return if (pointer > 0 && pointer < current.length()) current.getAcquire(pointer.toInt()) else null
    }

    @Synchronized
    fun remove(pointer: Long): Any? {
        val instance = get(pointer) ?: return null
        slots.setRelease(pointer.toInt(), null)
        if (freeCount == freeSlots.size) freeSlots = freeSlots.copyOf(freeSlots.size * 2)
        freeSlots[freeCount++] = pointer.toInt()
        return instance
    }

    @Synchronized
    fun clear() {
        for (slot in 0 until slots.length()) slots.setRelease(slot, null)
        freeCount = 0
        next = 1
    }

    private fun grown(): AtomicReferenceArray<Any?> {
        val current = slots
        val larger = AtomicReferenceArray<Any?>(current.length() * 2)
        for (slot in 0 until current.length()) larger.setPlain(slot, current.getPlain(slot))
        return larger
    }
}
