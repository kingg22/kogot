package io.github.kingg22.godot.codegen.extensionapi.impl.knative.impl

import com.squareup.kotlinpoet.CodeBlock
import com.squareup.kotlinpoet.FunSpec
import com.squareup.kotlinpoet.INT

/**
 * Kotlin bodies of the `Vector2i` API, ported from Godot's `core/math/vector2i.{h,cpp}` so that no call crosses into
 * the engine. Arithmetic is done in `Int`, which wraps like the engine's `int32_t`; the `Long` parameters and returns
 * of the API are converted at the edges, as the engine does for a ptrcall.
 *
 * The one difference: dividing by zero throws `ArithmeticException`.
 */
internal object Vector2iKotlinMath {
    private val helpers: List<FunSpec> = listOf(
        valueHelper("signOf", INT, "value", body = "return if (value > 0) 1 else if (value < 0) -1 else 0"),
        valueHelper("absOf", INT, "value", body = "return if (value < 0) -value else value"),
        valueHelper(
            "clampOf",
            INT,
            "value",
            "min",
            "max",
            body = "return if (value < min) min else if (value > max) max else value",
        ),
        valueHelper(
            "snappedOf",
            INT,
            "value",
            "step",
            body = """
            if (step == 0) return value
            return (%floor:M(value.toDouble() / step.toDouble() + 0.5) * step.toDouble()).toInt()
            """,
        ),
    )

    private val integerMethods: Map<String, CodeBlock> = mapOf(
        "max_axis_index" to kotlinCode("return if (x < y) 1L else 0L"),
        "min_axis_index" to kotlinCode("return if (x < y) 0L else 1L"),
        "distance_to" to kotlinCode("return Vector2i(to.x - x, to.y - y).length()"),
        "distance_squared_to" to kotlinCode("return Vector2i(to.x - x, to.y - y).lengthSquared()"),
        "length" to kotlinCode(
            """
            // The sum of two squares is at most 2^63: it only overflows the sign bit, and the engine reads it as positive.
            return %sqrt:M(lengthSquared().toULong().toDouble())
        """,
        ),
        "length_squared" to kotlinCode("return x.toLong() * x.toLong() + y.toLong() * y.toLong()"),
        "sign" to kotlinCode("return Vector2i(signOf(x), signOf(y))"),
        "abs" to kotlinCode("return Vector2i(absOf(x), absOf(y))"),
        "clamp" to kotlinCode("return Vector2i(clampOf(x, min.x, max.x), clampOf(y, min.y, max.y))"),
        "clampi" to kotlinCode(
            """
            val low = min.toInt()
            val high = max.toInt()
            return Vector2i(clampOf(x, low, high), clampOf(y, low, high))
        """,
        ),
        "snapped" to kotlinCode("return Vector2i(snappedOf(x, step.x), snappedOf(y, step.y))"),
        "snappedi" to kotlinCode("return Vector2i(snappedOf(x, step.toInt()), snappedOf(y, step.toInt()))"),
        "min" to kotlinCode("return Vector2i(if (x < with.x) x else with.x, if (y < with.y) y else with.y)"),
        "mini" to kotlinCode(
            """
            val other = with.toInt()
            return Vector2i(if (x < other) x else other, if (y < other) y else other)
        """,
        ),
        "max" to kotlinCode("return Vector2i(if (x > with.x) x else with.x, if (y > with.y) y else with.y)"),
        "maxi" to kotlinCode(
            """
            val other = with.toInt()
            return Vector2i(if (x > other) x else other, if (y > other) y else other)
        """,
        ),
    )

    /** `aspect` divides in the engine's `real_t`, which is `Double` in a double precision build. */
    private fun methods(isDoublePrecision: Boolean): Map<String, CodeBlock> {
        val aspect = if (isDoublePrecision) {
            kotlinCode("return x.toDouble() / y.toDouble()")
        } else {
            kotlinCode("return (x.toFloat() / y.toFloat()).toDouble()")
        }
        return integerMethods + ("aspect" to aspect)
    }

    private val integerOperators: Map<String, CodeBlock> = mapOf(
        "unary- " to kotlinCode("return Vector2i(-x, -y)"),
        "unary+ " to kotlinCode("return this"),
        "not " to kotlinCode("return x == 0 && y == 0"),
        "* int" to kotlinCode("return Vector2i(x * other.toInt(), y * other.toInt())"),
        "/ int" to kotlinCode("return Vector2i(x / other.toInt(), y / other.toInt())"),
        "% int" to kotlinCode("return Vector2i(x %% other.toInt(), y %% other.toInt())"),
        "+ Vector2i" to kotlinCode("return Vector2i(x + other.x, y + other.y)"),
        "- Vector2i" to kotlinCode("return Vector2i(x - other.x, y - other.y)"),
        "* Vector2i" to kotlinCode("return Vector2i(x * other.x, y * other.y)"),
        "/ Vector2i" to kotlinCode("return Vector2i(x / other.x, y / other.y)"),
        "% Vector2i" to kotlinCode("return Vector2i(x %% other.x, y %% other.y)"),
        "< Vector2i" to kotlinCode(
            """
            val less = if (x == other.x) y < other.y else x < other.x
            if (less) return -1
            val greater = if (x == other.x) other.y < y else other.x < x
            return if (greater) 1 else 0
        """,
        ),
    )

    /** These return a `Vector2`, which only is a Kotlin value in single precision; otherwise the engine computes them. */
    private val floatOperators: Map<String, CodeBlock> = mapOf(
        "* float" to kotlinCode("return Vector2(x.toFloat() * other.toFloat(), y.toFloat() * other.toFloat())"),
        "/ float" to kotlinCode("return Vector2(x.toFloat() / other.toFloat(), y.toFloat() / other.toFloat())"),
    )

    private fun operators(isDoublePrecision: Boolean): Map<String, CodeBlock> =
        if (isDoublePrecision) integerOperators else integerOperators + floatOperators

    val definition = ValueClassDefinition(
        godotName = "Vector2i",
        storage = PackedPair(
            component = INT,
            godotComponent = "int",
            unpack = { CodeBlock.of("return %L.toInt()\n", it) },
            pack = kotlinCode("return (x.toLong() shl 32) or (y.toLong() and 0xFFFFFFFFL)"),
            convertsFrom = "Vector2",
        ),
        methods = ::methods,
        operators = ::operators,
        helpers = helpers,
    )
}
