package io.github.kingg22.godot.internal.bridge

/**
 * Maps the "instance pointer" Godot keeps for an extension object to its Kotlin instance. The pointer is a slot number,
 * so a callback reads one array element: no hashing and no boxing, like dereferencing a `StableRef` in Kotlin/Native.
 *
 * [add] and [remove] are synchronized; [get] is lock-free. The engine never calls an object before `create_instance`
 * returns nor after `free_instance`, and it orders those itself, so a reader always finds its own slot.
 */
internal class InstanceTable(initialCapacity: Int = 1024) {
    @Volatile
    private var slots = arrayOfNulls<Any>(initialCapacity.coerceAtLeast(2))
    private var freeSlots = IntArray(16)
    private var freeCount = 0
    private var next = 1 // slot 0 would be the null pointer

    @Synchronized
    fun add(instance: Any): Long {
        val slot = if (freeCount > 0) freeSlots[--freeCount] else next++
        if (slot >= slots.size) slots = slots.copyOf(slots.size * 2)
        slots[slot] = instance
        return slot.toLong()
    }

    operator fun get(pointer: Long): Any? {
        val current = slots
        return if (pointer > 0 && pointer < current.size) current[pointer.toInt()] else null
    }

    @Synchronized
    fun remove(pointer: Long): Any? {
        val instance = get(pointer) ?: return null
        slots[pointer.toInt()] = null
        if (freeCount == freeSlots.size) freeSlots = freeSlots.copyOf(freeSlots.size * 2)
        freeSlots[freeCount++] = pointer.toInt()
        return instance
    }

    @Synchronized
    fun clear() {
        slots.fill(null)
        freeCount = 0
        next = 1
    }
}
