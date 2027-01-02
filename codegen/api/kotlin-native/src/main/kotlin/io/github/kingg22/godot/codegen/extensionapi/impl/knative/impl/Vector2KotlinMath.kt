package io.github.kingg22.godot.codegen.extensionapi.impl.knative.impl

import com.squareup.kotlinpoet.BOOLEAN
import com.squareup.kotlinpoet.CodeBlock
import com.squareup.kotlinpoet.FLOAT
import com.squareup.kotlinpoet.FunSpec

/**
 * Kotlin bodies of the `Vector2` API, ported from Godot's `core/math/vector2.{h,cpp}` and `math_funcs.h` so that no
 * call crosses into the engine. Arithmetic is done in `Float`, the engine's `real_t` in single precision; the `Double`
 * parameters and returns of the API are converted at the edges, as the engine does for a ptrcall.
 *
 * The keys are the Godot names of `extension_api.json`; a method or operator without a body here fails the generation
 * (methods) or goes to the engine (operators).
 */
internal object Vector2KotlinMath {
    private const val EPSILON = "0.00001f"

    val helpers: List<FunSpec> = listOf(
        valueHelper("signOf", FLOAT, "value", body = "return if (value > 0f) 1f else if (value < 0f) -1f else 0f"),
        valueHelper(
            "approx",
            FLOAT,
            "left",
            "right",
            returns = BOOLEAN,
            body = """
            if (left == right) return true
            val tolerance = ($EPSILON * %abs:M(left)).coerceAtLeast($EPSILON)
            return %abs:M(left - right) < tolerance
            """,
        ),
        valueHelper(
            "clampOf",
            FLOAT,
            "value",
            "min",
            "max",
            body = "return if (value < min) min else if (value > max) max else value",
        ),
        valueHelper(
            "fposmodOf",
            FLOAT,
            "x",
            "y",
            body = """
            var value = x %% y
            if ((value < 0f && y > 0f) || (value > 0f && y < 0f)) value += y
            return value + 0f
            """,
        ),
        valueHelper(
            "snappedOf",
            FLOAT,
            "value",
            "step",
            body = """
            if (step == 0f) return value
            return (%floor:M(value.toDouble() / step.toDouble() + 0.5) * step.toDouble()).toFloat()
            """,
        ),
        valueHelper("lerpOf", FLOAT, "from", "to", "weight", body = "return from + (to - from) * weight"),
        valueHelper(
            "cubicOf",
            FLOAT,
            "from",
            "to",
            "pre",
            "post",
            "weight",
            body = """
            val w2 = weight * weight
            val w3 = w2 * weight
            return 0.5f * ((from * 2.0f) + (-pre + to) * weight + (2.0f * pre - 5.0f * from + 4.0f * to - post) * w2 +
                (-pre + 3.0f * from - 3.0f * to + post) * w3)
            """,
        ),
        valueHelper(
            "cubicInTimeOf", FLOAT, "from", "to", "pre", "post", "weight", "toT", "preT", "postT",
            body = """
            val t = lerpOf(0.0f, toT, weight)
            val a1 = lerpOf(pre, from, if (preT == 0f) 0.0f else (t - preT) / -preT)
            val a2 = lerpOf(from, to, if (toT == 0f) 0.5f else t / toT)
            val a3 = lerpOf(to, post, if (postT - toT == 0f) 1.0f else (t - toT) / (postT - toT))
            val b1 = lerpOf(a1, a2, if (toT - preT == 0f) 0.0f else (t - preT) / (toT - preT))
            val b2 = lerpOf(a2, a3, if (postT == 0f) 1.0f else t / postT)
            return lerpOf(b1, b2, if (toT == 0f) 0.5f else t / toT)
            """,
        ),
        valueHelper(
            "bezierOf",
            FLOAT,
            "start",
            "control1",
            "control2",
            "end",
            "t",
            body = """
            val omt = 1.0f - t
            val omt2 = omt * omt
            val t2 = t * t
            return start * (omt2 * omt) + control1 * omt2 * t * 3.0f + control2 * omt * t2 * 3.0f + end * (t2 * t)
            """,
        ),
        valueHelper(
            "bezierDerivativeOf",
            FLOAT,
            "start",
            "control1",
            "control2",
            "end",
            "t",
            body = """
            val omt = 1.0f - t
            val a = (control1 - start) * 3.0f * (omt * omt)
            val b = (control2 - control1) * 6.0f * omt * t
            return a + b + (end - control2) * 3.0f * (t * t)
            """,
        ),
    )

    /** Method name in Godot to the body of the Kotlin function. */
    val methods: Map<String, CodeBlock> = mapOf(
        "angle" to kotlinCode("return %atan2:M(y, x).toDouble()"),
        "angle_to" to kotlinCode("return %atan2:M(x * to.y - y * to.x, x * to.x + y * to.y).toDouble()"),
        "angle_to_point" to kotlinCode("return (to - this).angle()"),
        "direction_to" to kotlinCode("return Vector2(to.x - x, to.y - y).normalized()"),
        "distance_to" to kotlinCode("return %sqrt:M((x - to.x) * (x - to.x) + (y - to.y) * (y - to.y)).toDouble()"),
        "distance_squared_to" to kotlinCode("return ((x - to.x) * (x - to.x) + (y - to.y) * (y - to.y)).toDouble()"),
        "length" to kotlinCode("return %sqrt:M(x * x + y * y).toDouble()"),
        "length_squared" to kotlinCode("return (x * x + y * y).toDouble()"),
        "limit_length" to kotlinCode(
            """
            val current = %sqrt:M(x * x + y * y)
            val limit = length.toFloat()
            return if (current > 0f && limit < current) Vector2(x / current * limit, y / current * limit) else this
        """,
        ),
        "normalized" to kotlinCode(
            """
            if (!x.isFinite() || !y.isFinite()) return Vector2()
            val squared = x * x + y * y
            if (squared == 0f) return Vector2()
            val current = %sqrt:M(squared)
            return Vector2(x / current, y / current)
        """,
        ),
        "is_normalized" to kotlinCode(
            """
            val squared = x * x + y * y
            return squared == 1f || %abs:M(squared - 1f) < 0.001f
        """,
        ),
        "is_equal_approx" to kotlinCode("return approx(x, to.x) && approx(y, to.y)"),
        "is_zero_approx" to kotlinCode("return %abs:M(x) < $EPSILON && %abs:M(y) < $EPSILON"),
        "is_finite" to kotlinCode("return x.isFinite() && y.isFinite()"),
        "posmod" to kotlinCode("return Vector2(fposmodOf(x, mod.toFloat()), fposmodOf(y, mod.toFloat()))"),
        "posmodv" to kotlinCode("return Vector2(fposmodOf(x, modv.x), fposmodOf(y, modv.y))"),
        "project" to kotlinCode("return b * ((x * b.x + y * b.y) / (b.x * b.x + b.y * b.y)).toDouble()"),
        "lerp" to kotlinCode(
            """
            val w = weight.toFloat()
            return Vector2(lerpOf(x, to.x, w), lerpOf(y, to.y, w))
        """,
        ),
        "slerp" to kotlinCode(
            """
            val startSquared = x * x + y * y
            val endSquared = to.x * to.x + to.y * to.y
            if (startSquared == 0f || endSquared == 0f) return lerp(to, weight)
            val start = %sqrt:M(startSquared)
            val resultLength = lerpOf(start, %sqrt:M(endSquared), weight.toFloat())
            val angle = angleTo(to).toFloat()
            return rotated((angle * weight.toFloat()).toDouble()) * (resultLength / start).toDouble()
        """,
        ),
        "cubic_interpolate" to kotlinCode(
            """
            val w = weight.toFloat()
            return Vector2(cubicOf(x, b.x, preA.x, postB.x, w), cubicOf(y, b.y, preA.y, postB.y, w))
        """,
        ),
        "cubic_interpolate_in_time" to kotlinCode(
            """
            val w = weight.toFloat()
            val toT = bT.toFloat()
            val preT = preAT.toFloat()
            val postT = postBT.toFloat()
            return Vector2(
                cubicInTimeOf(x, b.x, preA.x, postB.x, w, toT, preT, postT),
                cubicInTimeOf(y, b.y, preA.y, postB.y, w, toT, preT, postT),
            )
        """,
        ),
        "bezier_interpolate" to kotlinCode(
            """
            val at = t.toFloat()
            return Vector2(
                bezierOf(x, control1.x, control2.x, end.x, at),
                bezierOf(y, control1.y, control2.y, end.y, at),
            )
        """,
        ),
        "bezier_derivative" to kotlinCode(
            """
            val at = t.toFloat()
            return Vector2(
                bezierDerivativeOf(x, control1.x, control2.x, end.x, at),
                bezierDerivativeOf(y, control1.y, control2.y, end.y, at),
            )
        """,
        ),
        "max_axis_index" to kotlinCode("return if (x < y) 1L else 0L"),
        "min_axis_index" to kotlinCode("return if (x < y) 0L else 1L"),
        "move_toward" to kotlinCode(
            """
            val step = delta.toFloat()
            val dx = to.x - x
            val dy = to.y - y
            val distance = %sqrt:M(dx * dx + dy * dy)
            return if (distance <= step || distance < $EPSILON) {
                to
            } else {
                Vector2(x + dx / distance * step, y + dy / distance * step)
            }
        """,
        ),
        "rotated" to kotlinCode(
            """
            val sine = %sin:M(angle.toFloat())
            val cosine = %cos:M(angle.toFloat())
            return Vector2(x * cosine - y * sine, x * sine + y * cosine)
        """,
        ),
        "orthogonal" to kotlinCode("return Vector2(y, -x)"),
        "floor" to kotlinCode("return Vector2(%floor:M(x), %floor:M(y))"),
        "ceil" to kotlinCode("return Vector2(%ceil:M(x), %ceil:M(y))"),
        "round" to kotlinCode("return Vector2(%roundf:M(x), %roundf:M(y))"),
        "aspect" to kotlinCode("return (x / y).toDouble()"),
        "dot" to kotlinCode("return (x * with.x + y * with.y).toDouble()"),
        "slide" to kotlinCode(
            """
            // The engine rejects a normal that is not normalized and returns zero.
            if (!n.isNormalized()) return Vector2()
            val d = x * n.x + y * n.y
            return Vector2(x - n.x * d, y - n.y * d)
        """,
        ),
        "bounce" to kotlinCode("return -reflect(n)"),
        "reflect" to kotlinCode(
            """
            // The engine rejects a normal that is not normalized and returns zero.
            if (!line.isNormalized()) return Vector2()
            val d = x * line.x + y * line.y
            return Vector2(2.0f * line.x * d - x, 2.0f * line.y * d - y)
        """,
        ),
        "cross" to kotlinCode("return (x * with.y - y * with.x).toDouble()"),
        "abs" to kotlinCode("return Vector2(%abs:M(x), %abs:M(y))"),
        "sign" to kotlinCode("return Vector2(signOf(x), signOf(y))"),
        "clamp" to kotlinCode("return Vector2(clampOf(x, min.x, max.x), clampOf(y, min.y, max.y))"),
        "clampf" to kotlinCode(
            """
            val low = min.toFloat()
            val high = max.toFloat()
            return Vector2(clampOf(x, low, high), clampOf(y, low, high))
        """,
        ),
        "snapped" to kotlinCode("return Vector2(snappedOf(x, step.x), snappedOf(y, step.y))"),
        "snappedf" to kotlinCode("return Vector2(snappedOf(x, step.toFloat()), snappedOf(y, step.toFloat()))"),
        "min" to kotlinCode("return Vector2(if (x < with.x) x else with.x, if (y < with.y) y else with.y)"),
        "minf" to kotlinCode(
            """
            val other = with.toFloat()
            return Vector2(if (x < other) x else other, if (y < other) y else other)
        """,
        ),
        "max" to kotlinCode("return Vector2(if (x > with.x) x else with.x, if (y > with.y) y else with.y)"),
        "maxf" to kotlinCode(
            """
            val other = with.toFloat()
            return Vector2(if (x > other) x else other, if (y > other) y else other)
        """,
        ),
        "from_angle" to kotlinCode("return Vector2(%cos:M(angle.toFloat()), %sin:M(angle.toFloat()))"),
    )

    /** `operator right_type` to the body of the Kotlin operator. The rest of the operators go to the engine. */
    val operators: Map<String, CodeBlock> = mapOf(
        "unary- " to kotlinCode("return Vector2(-x, -y)"),
        "unary+ " to kotlinCode("return this"),
        "not " to kotlinCode("return x == 0f && y == 0f"),
        "* int" to kotlinCode("return Vector2(x * other.toFloat(), y * other.toFloat())"),
        "/ int" to kotlinCode("return Vector2(x / other.toFloat(), y / other.toFloat())"),
        "* float" to kotlinCode("return Vector2(x * other.toFloat(), y * other.toFloat())"),
        "/ float" to kotlinCode("return Vector2(x / other.toFloat(), y / other.toFloat())"),
        "+ Vector2" to kotlinCode("return Vector2(x + other.x, y + other.y)"),
        "- Vector2" to kotlinCode("return Vector2(x - other.x, y - other.y)"),
        "* Vector2" to kotlinCode("return Vector2(x * other.x, y * other.y)"),
        "/ Vector2" to kotlinCode("return Vector2(x / other.x, y / other.y)"),
        "< Vector2" to kotlinCode(
            """
            val less = if (x == other.x) y < other.y else x < other.x
            if (less) return -1
            val greater = if (x == other.x) other.y < y else other.x < x
            return if (greater) 1 else 0
        """,
        ),
    )

    val definition = ValueClassDefinition(
        godotName = "Vector2",
        storage = PackedPair(
            component = FLOAT,
            godotComponent = "float",
            unpack = { CodeBlock.of("return Float.fromBits(%L.toInt())\n", it) },
            pack = kotlinCode("return (x.toRawBits().toLong() shl 32) or (y.toRawBits().toLong() and 0xFFFFFFFFL)"),
            convertsFrom = "Vector2i",
        ),
        methods = { methods },
        operators = { operators },
        helpers = helpers,
        // With doubles it does not fit a `Long`: it stays a pointer backed class with a codec.
        isSupported = { isDoublePrecision -> !isDoublePrecision },
    )
}
