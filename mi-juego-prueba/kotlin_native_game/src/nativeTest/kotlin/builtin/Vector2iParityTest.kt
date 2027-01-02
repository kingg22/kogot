@file:OptIn(ExperimentalForeignApi::class, InternalBinding::class)

package io.github.kingg22.godot.test.builtin

import io.github.kingg22.godot.api.builtin.Variant
import io.github.kingg22.godot.api.builtin.Vector2
import io.github.kingg22.godot.api.builtin.Vector2i
import io.github.kingg22.godot.api.builtin.toStringName
import io.github.kingg22.godot.api.core.node.SubViewport
import io.github.kingg22.godot.internal.binding.InternalBinding
import io.github.kingg22.godot.internal.binding.ObjectBinding
import kotlinx.cinterop.ExperimentalForeignApi
import kotlin.math.abs
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The `Vector2i` math runs in Kotlin. Every method and operator is compared with the engine's own implementation,
 * reached through `Variant`. Integer results must be identical, including the `int32_t` wrap around.
 */
class Vector2iParityTest {
    // Small enough that no method converts a value out of the `int32_t` range.
    private val vectors = listOf(
        Vector2i(0, 0),
        Vector2i(1, 0),
        Vector2i(0, -1),
        Vector2i(7, -3),
        Vector2i(-7, 3),
        Vector2i(-25, -25),
        Vector2i(100_000, -99_999),
    )

    // The engine and Kotlin both wrap these; division is left out, it faults on some hosts for `MIN_VALUE / -1`.
    private val extremes = listOf(
        Vector2i(Int.MAX_VALUE, Int.MAX_VALUE),
        Vector2i(Int.MIN_VALUE, Int.MIN_VALUE + 1),
        Vector2i(1, -1),
    )
    private val scalars = listOf(-7L, -1L, 1L, 2L, 10L)
    private val floats = listOf(0.25, -1.5, 3.0)

    private val failures = mutableListOf<String>()
    private var comparisons = 0

    private fun report(same: Boolean, name: () -> String) {
        comparisons++
        if (!same) failures += name()
    }

    private fun close(expected: Double, actual: Double): Boolean = when {
        expected.isNaN() -> actual.isNaN()

        // an infinity only matches itself: any tolerance around it would also be infinite
        expected.isInfinite() || actual.isInfinite() -> expected == actual

        else -> abs(expected - actual) <= 2e-6 * max(1.0, abs(expected))
    }

    private fun <T> engine(self: Vector2i, method: String, args: Array<out Variant>, read: (Variant) -> T): T {
        val result = method.toStringName().use { name -> Variant(self).use { it.call(name, *args) } }
        args.forEach { it.close() }
        return result.use(read)
    }

    private fun vector(name: String, self: Vector2i, kotlin: Vector2i, vararg args: Variant) {
        val expected = engine(self, name, args) { it.toVector2i() }
        report(expected == kotlin) { "$name of $self: engine $expected, Kotlin $kotlin" }
    }

    private fun integer(name: String, self: Vector2i, kotlin: Long, vararg args: Variant) {
        val expected = engine(self, name, args) { it.toInt() }
        report(expected == kotlin) { "$name of $self: engine $expected, Kotlin $kotlin" }
    }

    private fun scalar(name: String, self: Vector2i, kotlin: Double, vararg args: Variant) {
        val expected = engine(self, name, args) { it.toFloat() }
        report(close(expected, kotlin)) { "$name of $self: engine $expected, Kotlin $kotlin" }
    }

    private fun <T> operator(op: Variant.Operator, left: Vector2i, right: Variant, kotlin: T, read: (Variant) -> T) {
        val expected = Variant(left).use { variant -> checkNotNull(variant.evaluate(right, op)).use(read) }
        report(expected == kotlin) { "$op of $left: engine $expected, Kotlin $kotlin" }
        right.close()
    }

    private fun verify() {
        println("[Vector2iParityTest] $comparisons comparisons, ${failures.size} differences")
        assertTrue(failures.isEmpty(), failures.take(20).joinToString("\n"))
    }

    @Test
    fun methodsMatchTheEngine() {
        for (a in vectors) {
            vector("sign", a, a.sign())
            vector("abs", a, a.abs())
            integer("max_axis_index", a, a.maxAxisIndex())
            integer("min_axis_index", a, a.minAxisIndex())
            integer("length_squared", a, a.lengthSquared())
            scalar("length", a, a.length())
            scalar("aspect", a, a.aspect())
            for (b in vectors) {
                integer("distance_squared_to", a, a.distanceSquaredTo(b), Variant(b))
                scalar("distance_to", a, a.distanceTo(b), Variant(b))
                vector("min", a, a.min(b), Variant(b))
                vector("max", a, a.max(b), Variant(b))
                vector("snapped", a, a.snapped(b), Variant(b))
                vector("clamp", a, a.clamp(b, Vector2i(5, 5)), Variant(b), Variant(Vector2i(5, 5)))
            }
            for (s in scalars) {
                vector("mini", a, a.mini(s), Variant(s))
                vector("maxi", a, a.maxi(s), Variant(s))
                vector("snappedi", a, a.snappedi(s), Variant(s))
                vector("clampi", a, a.clampi(-2, s), Variant(-2L), Variant(s))
            }
        }
        verify()
    }

    @Test
    fun operatorsMatchTheEngine() {
        for (a in vectors + extremes) {
            operator(Variant.Operator.NEGATE, a, Variant(), -a) { it.toVector2i() }
            for (b in vectors + extremes) {
                operator(Variant.Operator.ADD, a, Variant(b), a + b) { it.toVector2i() }
                operator(Variant.Operator.SUBTRACT, a, Variant(b), a - b) { it.toVector2i() }
                operator(Variant.Operator.MULTIPLY, a, Variant(b), a * b) { it.toVector2i() }
                operator(Variant.Operator.LESS, a, Variant(b), a < b) { it.toBool() }
            }
            for (s in scalars) {
                operator(Variant.Operator.MULTIPLY, a, Variant(s), a * s) { it.toVector2i() }
            }
        }
        for (a in vectors) {
            for (b in vectors.filter { it.x != 0 && it.y != 0 }) {
                operator(Variant.Operator.DIVIDE, a, Variant(b), a / b) { it.toVector2i() }
                operator(Variant.Operator.MODULE, a, Variant(b), a % b) { it.toVector2i() }
            }
            for (s in scalars) {
                operator(Variant.Operator.DIVIDE, a, Variant(s), a / s) { it.toVector2i() }
                operator(Variant.Operator.MODULE, a, Variant(s), a % s) { it.toVector2i() }
            }
            for (f in floats) {
                operator(Variant.Operator.MULTIPLY, a, Variant(f), a * f) { it.toVector2() }
                operator(Variant.Operator.DIVIDE, a, Variant(f), a / f) { it.toVector2() }
            }
        }
        verify()
    }

    @Test
    fun theLengthOfAnExtremeVectorMatchesTheEngine() {
        // The squares overflow `int64_t` in the engine too, so both report NaN.
        // The sum of squares of `(MIN_VALUE, MIN_VALUE)` overflows `Long`, yet its length is finite.
        for (a in extremes + Vector2i(Int.MIN_VALUE, Int.MIN_VALUE)) {
            integer("length_squared", a, a.lengthSquared())
            scalar("length", a, a.length())
        }
        verify()
    }

    @Test
    fun convertingFromAVector2TruncatesAsTheEngineDoes() {
        for (x in listOf(-2.7f, -1.5f, -0.5f, 0.0f, 0.5f, 1.5f, 2.7f)) {
            val source = Vector2(x, -x)
            // A `Vector2` argument makes the engine convert it; the minimum with the largest vector is the result.
            val largest = Vector2i(Int.MAX_VALUE, Int.MAX_VALUE)
            val expected = engine(largest, "min", arrayOf(Variant(source))) { it.toVector2i() }
            report(expected == Vector2i(source)) { "Vector2i($source): engine $expected, Kotlin ${Vector2i(source)}" }
        }
        verify()
    }

    @Test
    fun aVectorCrossesIntoTheEngineAndBack() {
        val viewport = SubViewport()
        try {
            viewport.size = Vector2i(640, 360)

            assertEquals(Vector2i(640, 360), viewport.size, "ptrcall argument and return")
            Variant(Vector2i(-3, 9)).use { assertEquals(Vector2i(-3, 9), it.toVector2i(), "Variant round trip") }
        } finally {
            ObjectBinding.destroyRaw(viewport.rawPtr)
        }
    }
}
