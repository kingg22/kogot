@file:OptIn(ExperimentalForeignApi::class)

package io.github.kingg22.godot.test.builtin

import io.github.kingg22.godot.api.builtin.Variant
import io.github.kingg22.godot.api.builtin.Vector2
import io.github.kingg22.godot.api.builtin.toStringName
import kotlinx.cinterop.ExperimentalForeignApi
import kotlin.math.abs
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * The `Vector2` math runs in Kotlin. Every method and operator is compared with the engine's own implementation,
 * reached through `Variant`, over a set of awkward values. A relative tolerance allows for the last bit: the engine is
 * C++ and may fuse a multiply and an add.
 */
class Vector2ParityTest {
    private val vectors = listOf(
        Vector2(0.0, 0.0),
        Vector2(1.0, 0.0),
        Vector2(0.0, -1.0),
        Vector2(3.5, -7.25),
        Vector2(-0.3, 0.9),
        Vector2(1234.5678, 0.001),
        Vector2(-2.5, -2.5),
        Vector2(0.6, 0.8),
    )
    private val scalars = listOf(0.0, 0.25, 0.5, 1.0, -1.5, 3.0, 100.0)

    private val failures = mutableListOf<String>()
    private var comparisons = 0

    private fun close(expected: Double, actual: Double): Boolean {
        if (expected.isNaN()) return actual.isNaN()
        if (expected == actual) return true
        return abs(expected - actual) <= 2e-6 * max(1.0, abs(expected))
    }

    private fun report(same: Boolean, name: () -> String) {
        comparisons++
        if (!same) failures += name()
    }

    private fun engine(self: Vector2, method: String, vararg args: Variant): Variant =
        method.toStringName().use { name -> Variant(self).use { it.call(name, *args) } }

    private fun vector(name: String, self: Vector2, kotlin: Vector2, vararg args: Variant) {
        engine(self, name, *args).use { result ->
            val expected = result.toVector2()
            report(
                close(expected.x.toDouble(), kotlin.x.toDouble()) && close(expected.y.toDouble(), kotlin.y.toDouble()),
            ) {
                "$name of $self: engine $expected, Kotlin $kotlin"
            }
        }
        args.forEach { it.close() }
    }

    private fun scalar(name: String, self: Vector2, kotlin: Double, vararg args: Variant) {
        engine(self, name, *args).use { result ->
            val expected = result.toFloat()
            report(close(expected, kotlin)) { "$name of $self: engine $expected, Kotlin $kotlin" }
        }
        args.forEach { it.close() }
    }

    private fun flag(name: String, self: Vector2, kotlin: Boolean, vararg args: Variant) {
        engine(self, name, *args).use { result ->
            report(result.toBool() == kotlin) { "$name of $self: Kotlin $kotlin" }
        }
        args.forEach { it.close() }
    }

    private fun integer(name: String, self: Vector2, kotlin: Long) {
        engine(self, name).use { result -> report(result.toInt() == kotlin) { "$name of $self: Kotlin $kotlin" } }
    }

    private fun operator(op: Variant.Operator, left: Vector2, right: Variant, kotlin: Vector2) {
        Variant(left).use { variant ->
            val result = checkNotNull(variant.evaluate(right, op))
            val expected = result.toVector2()
            report(
                close(expected.x.toDouble(), kotlin.x.toDouble()) && close(expected.y.toDouble(), kotlin.y.toDouble()),
            ) {
                "$op of $left: engine $expected, Kotlin $kotlin"
            }
            result.close()
        }
        right.close()
    }

    private fun verify() {
        println("[Vector2ParityTest] $comparisons comparisons, ${failures.size} differences")
        assertTrue(failures.isEmpty(), failures.take(20).joinToString("\n"))
    }

    @Test
    fun unaryMethodsMatchTheEngine() {
        for (a in vectors) {
            scalar("angle", a, a.angle())
            scalar("length", a, a.length())
            scalar("length_squared", a, a.lengthSquared())
            scalar("aspect", a, a.aspect())
            vector("normalized", a, a.normalized())
            vector("orthogonal", a, a.orthogonal())
            vector("floor", a, a.floor())
            vector("ceil", a, a.ceil())
            vector("round", a, a.round())
            vector("abs", a, a.abs())
            vector("sign", a, a.sign())
            flag("is_normalized", a, a.isNormalized())
            flag("is_zero_approx", a, a.isZeroApprox())
            flag("is_finite", a, a.isFinite())
            integer("max_axis_index", a, a.maxAxisIndex())
            integer("min_axis_index", a, a.minAxisIndex())
        }
        verify()
    }

    @Test
    fun methodsWithAVectorMatchTheEngine() {
        for (a in vectors) {
            for (b in vectors) {
                scalar("angle_to", a, a.angleTo(b), Variant(b))
                scalar("angle_to_point", a, a.angleToPoint(b), Variant(b))
                scalar("distance_to", a, a.distanceTo(b), Variant(b))
                scalar("distance_squared_to", a, a.distanceSquaredTo(b), Variant(b))
                scalar("dot", a, a.dot(b), Variant(b))
                scalar("cross", a, a.cross(b), Variant(b))
                flag("is_equal_approx", a, a.isEqualApprox(b), Variant(b))
                vector("direction_to", a, a.directionTo(b), Variant(b))
                vector("posmodv", a, a.posmodv(b), Variant(b))
                vector("project", a, a.project(b), Variant(b))
                vector("snapped", a, a.snapped(b), Variant(b))
                vector("min", a, a.min(b), Variant(b))
                vector("max", a, a.max(b), Variant(b))
            }
        }
        verify()
    }

    @Test
    fun methodsWithANormalMatchTheEngine() {
        val normals = listOf(Vector2(1.0, 0.0), Vector2(0.0, -1.0), Vector2(0.6, 0.8))
        for (a in vectors) {
            for (n in normals) {
                vector("slide", a, a.slide(n), Variant(n))
                vector("bounce", a, a.bounce(n), Variant(n))
                vector("reflect", a, a.reflect(n), Variant(n))
            }
        }
        verify()
    }

    @Test
    fun methodsWithScalarsMatchTheEngine() {
        for (a in vectors) {
            for (s in scalars) {
                vector("limit_length", a, a.limitLength(s), Variant(s))
                vector("posmod", a, a.posmod(s), Variant(s))
                vector("rotated", a, a.rotated(s), Variant(s))
                vector("snappedf", a, a.snappedf(s), Variant(s))
                vector("minf", a, a.minf(s), Variant(s))
                vector("maxf", a, a.maxf(s), Variant(s))
                vector("clampf", a, a.clampf(-1.0, s), Variant(-1.0), Variant(s))
            }
        }
        verify()
    }

    @Test
    fun interpolationsMatchTheEngine() {
        for (a in vectors) {
            for (b in vectors) {
                val low = Vector2(-1.0, -2.0)
                val high = Vector2(2.0, 1.0)
                vector("clamp", a, a.clamp(low, high), Variant(low), Variant(high))
                for (w in listOf(0.0, 0.3, 1.0)) {
                    vector("lerp", a, a.lerp(b, w), Variant(b), Variant(w))
                    vector("slerp", a, a.slerp(b, w), Variant(b), Variant(w))
                    vector("move_toward", a, a.moveToward(b, w), Variant(b), Variant(w))
                    vector(
                        "cubic_interpolate",
                        a,
                        a.cubicInterpolate(b, low, high, w),
                        Variant(b),
                        Variant(low),
                        Variant(high),
                        Variant(w),
                    )
                    vector(
                        "cubic_interpolate_in_time",
                        a,
                        a.cubicInterpolateInTime(b, low, high, w, 1.0, -0.5, 1.5),
                        Variant(b),
                        Variant(low),
                        Variant(high),
                        Variant(w),
                        Variant(1.0),
                        Variant(-0.5),
                        Variant(1.5),
                    )
                    vector(
                        "bezier_interpolate",
                        a,
                        a.bezierInterpolate(low, high, b, w),
                        Variant(low),
                        Variant(high),
                        Variant(b),
                        Variant(w),
                    )
                    vector(
                        "bezier_derivative",
                        a,
                        a.bezierDerivative(low, high, b, w),
                        Variant(low),
                        Variant(high),
                        Variant(b),
                        Variant(w),
                    )
                }
            }
        }
        verify()
    }

    @Test
    fun operatorsMatchTheEngine() {
        for (a in vectors) {
            for (b in vectors) {
                operator(Variant.Operator.ADD, a, Variant(b), a + b)
                operator(Variant.Operator.SUBTRACT, a, Variant(b), a - b)
                operator(Variant.Operator.MULTIPLY, a, Variant(b), a * b)
                operator(Variant.Operator.DIVIDE, a, Variant(b), a / b)
                Variant(a).use { left ->
                    Variant(b).use { right ->
                        val result = checkNotNull(left.evaluate(right, Variant.Operator.LESS))
                        report(result.toBool() == (a < b)) { "$a < $b" }
                        result.close()
                    }
                }
            }
            for (s in scalars) {
                operator(Variant.Operator.MULTIPLY, a, Variant(s), a * s)
                operator(Variant.Operator.DIVIDE, a, Variant(s), a / s)
            }
        }
        verify()
    }
}
