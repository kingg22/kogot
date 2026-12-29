package io.github.kingg22.godot.internal.bridge

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test

class InstanceTableTest {
    @Test
    fun `keeps every instance while it grows and never hands out the null pointer`() {
        val table = InstanceTable(initialCapacity = 2)
        val instances = List(100) { Any() }
        val pointers = instances.map(table::add)

        assertEquals(100, pointers.toSet().size)
        assertNull(table[0])
        pointers.zip(instances).forEach { (pointer, instance) ->
            assertNotEquals(0, pointer)
            assertSame(instance, table[pointer])
        }
    }

    @Test
    fun `reuses the slot of a removed instance`() {
        val table = InstanceTable()
        val first = Any()
        val pointer = table.add(first)

        assertSame(first, table.remove(pointer))
        assertNull(table[pointer])
        assertNull(table.remove(pointer))
        assertEquals(pointer, table.add(Any()))
    }

    @Test
    fun `answers nothing for a pointer it never handed out`() {
        val table = InstanceTable()

        assertNull(table[-1])
        assertNull(table[1_000_000])
    }
}
