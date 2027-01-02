@file:OptIn(ExperimentalForeignApi::class, InternalBinding::class)

package io.github.kingg22.godot.test.builtin

import io.github.kingg22.godot.api.builtin.Rid
import io.github.kingg22.godot.api.builtin.Variant
import io.github.kingg22.godot.api.builtin.toStringName
import io.github.kingg22.godot.api.core.node.Node2D
import io.github.kingg22.godot.api.singleton.PhysicsServer2D
import io.github.kingg22.godot.api.utils.GD
import io.github.kingg22.godot.internal.binding.InternalBinding
import io.github.kingg22.godot.internal.binding.ObjectBinding
import kotlinx.cinterop.ExperimentalForeignApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** `Rid` is a Kotlin value over the engine's 64-bit id: compared with the engine through `Variant`. */
class RidParityTest {
    // Negative numbers are ids with the high bit set: the engine orders them as unsigned.
    private val ids = listOf(0L, 1L, 2L, 1L shl 32, Long.MAX_VALUE, Long.MIN_VALUE, -1L)

    @Test
    fun methodsAndOperatorsMatchTheEngine() {
        for (a in ids.map(GD::ridFromInt64)) {
            Variant(a).use { left ->
                "is_valid".toStringName().use { name ->
                    left.call(name).use { assertEquals(it.toBool(), a.isValid(), "is_valid of $a") }
                }
                "get_id".toStringName().use { name ->
                    left.call(name).use { assertEquals(it.toInt(), a.getId(), "get_id of $a") }
                }
                assertEquals(!a.isValid(), !a, "not $a")

                for (b in ids.map(GD::ridFromInt64)) {
                    Variant(b).use { right ->
                        checkNotNull(left.evaluate(right, Variant.Operator.LESS)).use {
                            assertEquals(it.toBool(), a < b, "$a < $b")
                        }
                        checkNotNull(left.evaluate(right, Variant.Operator.EQUAL)).use {
                            assertEquals(it.toBool(), a == b, "$a == $b")
                        }
                    }
                }
            }
        }
    }

    @Test
    fun anIdCrossesIntoTheEngineAndBack() {
        val id = GD.ridFromInt64(1L shl 40 or 7L)
        assertEquals(1L shl 40 or 7L, id.getId(), "utility return")
        Variant(id).use { assertEquals(id, it.toRid(), "Variant round trip") }
        assertEquals(id, Rid(id), "copy constructor")
        assertFalse(Rid().isValid(), "the empty id")

        val server = PhysicsServer2D.instance
        val area = server.areaCreate()
        try {
            assertTrue(area.isValid(), "ptrcall return")
            server.areaAttachObjectInstanceId(area, 42uL)
            assertEquals(42uL, server.areaGetObjectInstanceId(area), "ptrcall argument")
        } finally {
            server.freeRid(area)
        }

        val node = Node2D()
        try {
            assertTrue(node.getCanvasItem().isValid(), "a node's canvas item")
        } finally {
            ObjectBinding.destroyRaw(node.rawPtr)
        }
    }
}
