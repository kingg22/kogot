@file:OptIn(ExperimentalForeignApi::class, ExperimentalGodotKotlin::class, NativeRuntimeApi::class)

package io.github.kingg22.godot.test.ptrcall

import io.github.kingg22.godot.api.ExperimentalGodotKotlin
import io.github.kingg22.godot.api.annotations.Godot
import io.github.kingg22.godot.api.builtin.Vector2
import io.github.kingg22.godot.api.builtin.toGodotString
import io.github.kingg22.godot.api.builtin.toStringName
import io.github.kingg22.godot.api.core.Node
import io.github.kingg22.godot.api.core.SceneTree
import io.github.kingg22.godot.api.core.node.Node2D
import io.github.kingg22.godot.api.core.node.Timer
import io.github.kingg22.godot.api.singleton.Engine
import io.github.kingg22.godot.binding.instantiate
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlin.native.runtime.GC
import kotlin.native.runtime.NativeRuntimeApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/**
 * Calls engine methods from inside another engine call: `addChild` runs `_enterTree`, which adds the next level and
 * reads its own values back afterwards.
 */
@Godot
class ReentrantNode : Node() {
    var depth = 0
    var childrenSeenByNext = -1
    var priorityAfterNestedCall = 0

    override fun _enterTree() {
        if (depth == 0) return
        processPriority = depth
        val next = instantiate<ReentrantNode>()
        next.depth = depth - 1
        addChild(node = next)
        childrenSeenByNext = getChildCount()
        priorityAfterNestedCall = processPriority
    }
}

/** Calls engine methods while `duplicate` is still inside the engine, constructing the copy. */
@Godot
class ConstructedDuringCall : Node() {
    var childrenAtConstruction = -1

    init {
        // An internal child is not copied by `duplicate`, so the copy only counts the one its own constructor adds.
        addChild(node = Node(), internal = Node.InternalMode.FRONT)
        childrenAtConstruction = getChildCount(includeInternal = true)
        processPriority = 21
    }
}

/**
 * The generated engine methods pass their arguments and return value through `kogot_ptrcall_*`: every kind of value
 * crosses intact, also when the engine calls back into Kotlin during a call and on worker threads.
 */
class PtrcallTest {
    private val tree: SceneTree get() = Engine.instance.getMainLoop() as SceneTree

    @Test
    fun everyKindOfArgumentAndReturnValueCrossesIntact() {
        val node = Node2D()
        node.processPriority = -5
        assertEquals(-5, node.processPriority)

        node.position = Vector2(1.5, -2.25)
        assertEquals(1.5f, node.position.x)
        assertEquals(-2.25f, node.position.y)

        node.rotation = 0.5f
        assertEquals(0.5f, node.rotation)

        node.uniqueNameInOwner = true
        assertEquals(true, node.uniqueNameInOwner)
        node.uniqueNameInOwner = false
        assertEquals(false, node.uniqueNameInOwner)

        node.processMode = Node.ProcessMode.DISABLED
        assertEquals(Node.ProcessMode.DISABLED, node.processMode)

        val timer = Timer()
        timer.waitTime = 123.456789
        assertEquals(123.456789, timer.waitTime)

        "parent".toStringName().use { node.name = it }
        assertEquals("parent", node.name.toString())

        // An object, a bool and an enum in the same call, then a builtin pointer mixed with bools.
        val child = Node()
        "needle".toStringName().use { child.name = it }
        node.addChild(node = child, forceReadableName = true, internal = Node.InternalMode.DISABLED)
        assertEquals(1, node.getChildCount())
        assertEquals(child, node.getChild(0))
        "need*".toGodotString().use { pattern ->
            assertEquals(child, assertNotNull(node.findChild(pattern, recursive = false, owned = false)))
        }

        timer.queueFree()
        node.queueFree()
    }

    @Test
    fun engineCallsNestedInsideEngineCallsKeepTheirOwnValues() {
        val levels = 32
        val first = instantiate<ReentrantNode>()
        first.depth = levels
        tree.root.let { it.getChild(it.getChildCount() - 1) }.addChild(node = first)

        var current = first
        for (depth in levels downTo 1) {
            assertEquals(1, current.childrenSeenByNext, "depth=$depth")
            assertEquals(depth, current.priorityAfterNestedCall, "depth=$depth")
            current = current.getChild(0) as ReentrantNode
        }
        first.queueFree()
    }

    @Test
    fun anObjectConstructedInsideACallCanCallTheEngine() {
        val original = instantiate<ConstructedDuringCall>()
        val copy = original.duplicate() as ConstructedDuringCall

        assertEquals(1, copy.childrenAtConstruction)
        assertEquals(original.processPriority, copy.processPriority)
        copy.queueFree()
        original.queueFree()
    }

    /** Each worker owns its node, which is out of the tree, so Godot allows calling it from that thread. */
    @Test
    fun workerThreadsCallingTheEngineAtTheSameTimeDoNotShareValues() {
        val nodes = List(8) { Node2D() }
        runBlocking {
            nodes.mapIndexed { worker, node ->
                async(Dispatchers.Default) {
                    repeat(20_000) { i ->
                        val value = worker * 100_000 + i
                        node.processPriority = value
                        node.position = Vector2(value.toDouble(), -value.toDouble())
                        assertEquals(value, node.processPriority)
                        assertEquals(-value.toFloat(), node.position.y)
                        assertEquals(0, node.getChildCount(includeInternal = true))
                        if (i % 5_000 == 0) GC.collect()
                    }
                }
            }.awaitAll()
        }
        nodes.forEach { it.queueFree() }
    }
}
