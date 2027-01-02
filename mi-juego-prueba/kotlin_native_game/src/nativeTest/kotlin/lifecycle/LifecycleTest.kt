@file:OptIn(ExperimentalGodotKotlin::class, ExperimentalForeignApi::class, InternalBinding::class)

package io.github.kingg22.godot.test.lifecycle

import io.github.kingg22.godot.api.ExperimentalGodotKotlin
import io.github.kingg22.godot.api.GodotError
import io.github.kingg22.godot.api.allocate
import io.github.kingg22.godot.api.allocateArray
import io.github.kingg22.godot.api.builtin.*
import io.github.kingg22.godot.api.core.Node
import io.github.kingg22.godot.api.core.refcounted.GDScript
import io.github.kingg22.godot.api.core.refcounted.Resource
import io.github.kingg22.godot.api.free
import io.github.kingg22.godot.api.native.AudioFrame
import io.github.kingg22.godot.api.native.Glyph
import io.github.kingg22.godot.api.singleton.ClassDB
import io.github.kingg22.godot.api.utils.GD
import io.github.kingg22.godot.internal.binding.InternalBinding
import io.github.kingg22.godot.internal.binding.ObjectBinding
import kotlinx.cinterop.ExperimentalForeignApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame

/** Who can build what, and how many Kotlin instances and engine references each way leaves. */
class LifecycleTest {
    // region the engine creates a @Godot class

    @Test
    fun classDbInstantiateBuildsOneInstance() {
        LifecycleCounters.nodes = 0
        val holder = Node()
        try {
            "CountedNode".toStringName().use { ClassDB.instance.instantiate(it) }.use { variant ->
                val node = variant.getValue<CountedNode>()
                assertSame(node, variant.getValue<Node>())
                holder.addChild(node = node)
                assertSame(node, holder.getChild(0))
            }
            assertEquals(1, LifecycleCounters.nodes)
        } finally {
            holder.queueFree()
        }
    }

    @Test
    fun classDbInstantiateOfARefCountedBuildsOneInstanceWithOneReference() {
        LifecycleCounters.resources = 0
        val resource = "CountedResource".toStringName().use { ClassDB.instance.instantiate(it) }
            .use { it.getValue<CountedResource>() }
        assertEquals(1, LifecycleCounters.resources)
        assertEquals(1, resource.getReferenceCount())
    }

    @Test
    fun gdScriptNewBuildsOneInstance() {
        LifecycleCounters.nodes = 0
        val script = GDScript()
        "extends Node\n\nfunc make():\n\treturn CountedNode.new()\n".toGodotString().use { script.sourceCode = it }
        assertEquals(GodotError.OK, script.reload())
        val factory = Node()
        try {
            factory.setScript(script)
            val made = "make".toStringName().use { name -> factory.call(name) }.use { it.getValue<CountedNode>() }
            assertEquals("CountedNode", made.getClass())
            assertEquals(1, LifecycleCounters.nodes)
            made.queueFree()
        } finally {
            factory.queueFree()
        }
    }

    // endregion

    // region Kotlin creates engine classes

    @Test
    fun engineRefCountedConstructorOwnsOneReference() {
        assertEquals(1, Resource().getReferenceCount())
    }

    // endregion

    // region references

    @Test
    fun everyHolderOfARefCountedGivesItsReferenceBack() {
        val resource = CountedResource()
        assertEquals(1, resource.getReferenceCount())
        GodotArray<Resource>().use { array ->
            array.add(resource)
            assertEquals(2, resource.getReferenceCount())
            Variant.from(resource).use { assertEquals(3, resource.getReferenceCount()) }
            assertEquals(2, resource.getReferenceCount())
        }
        assertEquals(1, resource.getReferenceCount())
    }

    // endregion

    // region builtins and native structures

    /** The second `close()` must not free the storage again. */
    @Test
    fun closingABuiltinTwiceIsSafe() {
        repeat(100) {
            val builtins: List<AutoCloseable> = listOf(
                "text".toGodotString(),
                "name".toStringName(),
                NodePath(),
                GodotArray<Long>(),
                VariantDictionary(),
                PackedByteArray(),
                Callable(),
                Variant(1L),
            )
            builtins.forEach { it.close() }
            builtins.forEach { it.close() }
        }
    }

    /** Closing what holds a reference twice must give that reference back only once. */
    @Test
    fun closingAContainerTwiceReleasesItsReferenceOnce() {
        val resource = Resource()
        val variant = Variant.from(resource)
        assertEquals(2, resource.getReferenceCount())
        variant.close()
        variant.close()
        assertEquals(1, resource.getReferenceCount())
    }

    @Test
    fun nativeStructuresCanBeAllocatedAndFreedRepeatedly() {
        repeat(1_000) {
            val glyph = Glyph.allocate()
            glyph.advance = it.toFloat()
            assertEquals(it.toFloat(), glyph.advance)
            glyph.pointer.free()

            val frames = AudioFrame.allocateArray(64)
            frames.free()
        }
    }

    // endregion

    // region engine objects

    @Test
    fun aDestroyedObjectIsNoLongerValid() {
        val node = CountedNode()
        val id = node.getInstanceId().toLong()
        ObjectBinding.destroyRaw(node.rawPtr)
        assertFalse(GD.isInstanceIdValid(id))
    }

    // endregion
}
