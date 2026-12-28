@file:OptIn(ExperimentalForeignApi::class)

package io.github.kingg22.godot.test.builtin

import io.github.kingg22.godot.api.builtin.Variant
import io.github.kingg22.godot.api.builtin.toStringName
import io.github.kingg22.godot.api.core.GodotObject
import io.github.kingg22.godot.api.core.node.Node2D
import io.github.kingg22.godot.api.core.refcounted.RandomNumberGenerator
import kotlinx.cinterop.ExperimentalForeignApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A ptrcall passes every `float` as a `double` and every narrow integer as an `int64_t`. These compare the generated
 * (ptrcall) methods with the same call made through `Variant`, which does not depend on that encoding.
 */
class PtrcallPrimitiveTest {
    private fun GodotObject.variantCall(method: String, vararg args: Variant): Variant =
        method.toStringName().use { name -> Variant(this).use { it.call(name, *args) } }

    @Test
    fun floatReturnsAndArgumentsMatchTheEngine() {
        val rng = RandomNumberGenerator()

        rng.seed = 1234uL
        val direct = List(20) { rng.randf() } + List(20) { rng.randfRange(50f, 250f) }

        rng.seed = 1234uL
        val viaVariant = List(20) { rng.variantCall("randf").use { it.toFloat().toFloat() } } +
            List(20) {
                Variant(50.0).use { from ->
                    Variant(250.0).use { to -> rng.variantCall("randf_range", from, to).use { it.toFloat().toFloat() } }
                }
            }

        assertEquals(viaVariant, direct)
        assertTrue(direct.drop(20).all { it in 50f..250f })
    }

    @Test
    fun narrowIntegersMatchTheEngine() {
        val rng = RandomNumberGenerator()

        rng.seed = 99uL
        val direct = List(20) { rng.randi().toLong() } + List(20) { rng.randiRange(-100, -1).toLong() }

        rng.seed = 99uL
        val viaVariant = List(20) { rng.variantCall("randi").use { it.toInt() } } +
            List(20) {
                Variant(-100L).use { from ->
                    Variant(-1L).use { to -> rng.variantCall("randi_range", from, to).use { it.toInt() } }
                }
            }

        assertEquals(viaVariant, direct)
    }

    @Test
    fun floatAndIntegerPropertiesRoundTrip() {
        val node = Node2D()
        try {
            node.rotation = 1.25f
            node.skew = -0.5f
            node.processPriority = -7

            assertEquals(1.25f, node.rotation)
            assertEquals(-0.5f, node.skew)
            assertEquals(-7, node.processPriority)
            assertEquals(1.25, node.variantCall("get_rotation").use { it.toFloat() })
            assertEquals(-0.5, node.variantCall("get_skew").use { it.toFloat() })
            assertEquals(-7L, node.variantCall("get_process_priority").use { it.toInt() })
        } finally {
            node.queueFree()
        }
    }
}
