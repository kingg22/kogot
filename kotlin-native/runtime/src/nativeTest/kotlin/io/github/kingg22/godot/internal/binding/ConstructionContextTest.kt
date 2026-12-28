package io.github.kingg22.godot.internal.binding

import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.toCPointer
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.newSingleThreadContext
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

@OptIn(InternalBinding::class)
class ConstructionContextTest {
    private open class Root {
        val pointer: COpaquePointer? = ConstructionContext.claim(this::class)
    }

    private open class Middle(val argument: Root? = null) : Root()

    private class Leaf : Middle() {
        val seenByInitializer: COpaquePointer? = pointer
    }

    private class Other : Root()

    private class BuildsAnotherClassFirst : Middle(Other())

    private class BuildsAWrapperFirst : Middle(ConstructionContext.wrapping(pointerAt(2), Other::class, ::Other))

    @Test
    fun `the root initializer claims the pointer before the subclass initializers run`() {
        val leaf = ConstructionContext.wrapping(pointerAt(1), Leaf::class, ::Leaf)

        assertEquals(pointerAt(1), leaf.pointer)
        assertEquals(pointerAt(1), leaf.seenByInitializer)
    }

    @Test
    fun `an instance built outside wrapping has no pointer even right after one that had it`() {
        assertNull(Leaf().pointer)
        val _ = ConstructionContext.wrapping(pointerAt(1), Leaf::class, ::Leaf)
        assertNull(Leaf().pointer)
    }

    @Test
    fun `an object of another class built by a superclass argument does not take the pointer`() {
        val instance = ConstructionContext.wrapping(pointerAt(1), BuildsAnotherClassFirst::class) {
            BuildsAnotherClassFirst()
        }

        assertEquals(pointerAt(1), instance.pointer)
        assertNull(instance.argument?.pointer)
    }

    @Test
    fun `a nested wrapping gives back the outer pointer`() {
        val instance = ConstructionContext.wrapping(pointerAt(1), BuildsAWrapperFirst::class) { BuildsAWrapperFirst() }

        assertEquals(pointerAt(1), instance.pointer)
        assertEquals(pointerAt(2), instance.argument?.pointer)
    }

    @Test
    fun `a factory that builds another class fails and leaves nothing pending`() {
        assertFailsWith<IllegalStateException> {
            val _ = ConstructionContext.wrapping<Root>(pointerAt(1), Root::class) { Other() }
        }
        assertNull(Root().pointer)
    }

    @Test
    fun `a constructor that throws leaves nothing pending`() {
        assertFailsWith<IllegalArgumentException> {
            val _ = ConstructionContext.wrapping<Leaf>(pointerAt(1), Leaf::class) {
                throw IllegalArgumentException("boom")
            }
        }
        assertNull(Leaf().pointer)
    }

    @Test
    fun `two constructions of the same class can be in progress at once`() {
        var nested: Leaf? = null
        val enclosing = ConstructionContext.wrapping(pointerAt(1), Leaf::class) {
            nested = ConstructionContext.wrapping(pointerAt(2), Leaf::class, ::Leaf)
            Leaf()
        }

        assertEquals(pointerAt(1), enclosing.pointer)
        assertEquals(pointerAt(2), nested?.pointer)
    }

    @OptIn(DelicateCoroutinesApi::class, ExperimentalCoroutinesApi::class)
    @Test
    fun `each thread has its own constructions in progress`() {
        newSingleThreadContext("other").use { otherThread ->
            val instance = ConstructionContext.wrapping(pointerAt(1), Leaf::class) {
                // This thread is in the middle of a construction: the other one sees none of it, and runs its own.
                runBlocking(otherThread) {
                    assertNull(Leaf().pointer)
                    val other = ConstructionContext.wrapping(pointerAt(2), Leaf::class, ::Leaf)
                    assertEquals(pointerAt(2), other.pointer)
                }
                Leaf()
            }

            assertEquals(pointerAt(1), instance.pointer)
        }
    }
}

private fun pointerAt(address: Long): COpaquePointer = checkNotNull(address.toCPointer<ByteVar>())
