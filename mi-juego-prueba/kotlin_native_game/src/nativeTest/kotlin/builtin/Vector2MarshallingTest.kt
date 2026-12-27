@file:OptIn(ExperimentalForeignApi::class, InternalBinding::class)

package io.github.kingg22.godot.test.builtin

import io.github.kingg22.godot.api.builtin.Vector2
import io.github.kingg22.godot.api.core.node.Node2D
import io.github.kingg22.godot.internal.binding.InternalBinding
import io.github.kingg22.godot.internal.binding.ObjectBinding
import kotlinx.cinterop.ExperimentalForeignApi
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * `Vector2` crosses into the engine through its own codec instead of its pointer. Both components differ in every value,
 * so a swapped or half written vector cannot pass.
 */
class Vector2MarshallingTest {
    private fun assertVector(x: Float, y: Float, actual: Vector2, name: String) {
        assertEquals(x to y, actual.x to actual.y, name)
    }

    @Test
    fun engineMethodsReadAndWriteAVector() {
        val node = Node2D()
        try {
            node.position = Vector2(1.5, -2.25)

            assertVector(1.5f, -2.25f, node.position, "property round trip")
            assertVector(2.5f, 1.75f, node.toGlobal(Vector2(1.0, 4.0)), "argument and return of one call")
        } finally {
            ObjectBinding.destroyRaw(node.rawPtr)
        }
    }

    @Test
    fun builtinMethodsReadAndWriteAVector() {
        val from = Vector2(2.0, 10.0)

        assertVector(4.0f, 8.0f, from.lerp(Vector2(6.0, 6.0), 0.5), "vector argument and return")
        assertEquals(34.0, from.dot(Vector2(2.0, 3.0)), "vector argument, scalar return")
    }
}
