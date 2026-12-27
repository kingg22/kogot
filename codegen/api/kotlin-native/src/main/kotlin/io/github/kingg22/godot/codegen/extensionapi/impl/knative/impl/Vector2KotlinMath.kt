package io.github.kingg22.godot.codegen.extensionapi.impl.knative.impl

/**
 * Kotlin bodies of the `Vector2` API, ported from Godot's `core/math/vector2.{h,cpp}` and `math_funcs.h` so that no
 * call crosses into the engine. Arithmetic is done in `Float`, the engine's `real_t` in single precision; the `Double`
 * parameters and returns of the API are converted at the edges, as the engine does for a ptrcall.
 *
 * The keys are the Godot names of `extension_api.json`; a method or operator without a body here fails the generation
 * (methods) or goes to the engine (operators).
 */
internal object Vector2KotlinMath {
    private const val SQRT = "kotlin.math.sqrt"
    private const val ABS = "kotlin.math.abs"
    private const val FLOOR = "kotlin.math.floor"
    private const val EPSILON = "0.00001f"

    /** A private function of the companion object that the bodies use. All its parameters are `Float`. */
    class Helper(val name: String, val parameters: List<String>, val body: String, val returnsBoolean: Boolean = false)

    val helpers: List<Helper> = listOf(
        Helper("signOf", listOf("value"), "return if (value > 0f) 1f else if (value < 0f) -1f else 0f"),
        Helper(
            "approx",
            listOf("left", "right"),
            """
            if (left == right) return true
            val tolerance = ($EPSILON * $ABS(left)).coerceAtLeast($EPSILON)
            return $ABS(left - right) < tolerance
            """,
            returnsBoolean = true,
        ),
        Helper(
            "clampOf",
            listOf("value", "min", "max"),
            "return if (value < min) min else if (value > max) max else value",
        ),
        Helper(
            "fposmodOf",
            listOf("x", "y"),
            """
            var value = x % y
            if ((value < 0f && y > 0f) || (value > 0f && y < 0f)) value += y
            return value + 0f
            """,
        ),
        Helper(
            "snappedOf",
            listOf("value", "step"),
            "return if (step != 0f) ($FLOOR(value.toDouble() / step.toDouble() + 0.5) * step.toDouble()).toFloat() else value",
        ),
        Helper("lerpOf", listOf("from", "to", "weight"), "return from + (to - from) * weight"),
        Helper(
            "cubicOf",
            listOf("from", "to", "pre", "post", "weight"),
            """
            val w2 = weight * weight
            val w3 = w2 * weight
            return 0.5f * ((from * 2.0f) + (-pre + to) * weight + (2.0f * pre - 5.0f * from + 4.0f * to - post) * w2 + (-pre + 3.0f * from - 3.0f * to + post) * w3)
            """,
        ),
        Helper(
            "cubicInTimeOf",
            listOf("from", "to", "pre", "post", "weight", "toT", "preT", "postT"),
            """
            val t = lerpOf(0.0f, toT, weight)
            val a1 = lerpOf(pre, from, if (preT == 0f) 0.0f else (t - preT) / -preT)
            val a2 = lerpOf(from, to, if (toT == 0f) 0.5f else t / toT)
            val a3 = lerpOf(to, post, if (postT - toT == 0f) 1.0f else (t - toT) / (postT - toT))
            val b1 = lerpOf(a1, a2, if (toT - preT == 0f) 0.0f else (t - preT) / (toT - preT))
            val b2 = lerpOf(a2, a3, if (postT == 0f) 1.0f else t / postT)
            return lerpOf(b1, b2, if (toT == 0f) 0.5f else t / toT)
            """,
        ),
        Helper(
            "bezierOf",
            listOf("start", "control1", "control2", "end", "t"),
            """
            val omt = 1.0f - t
            val omt2 = omt * omt
            val t2 = t * t
            return start * (omt2 * omt) + control1 * omt2 * t * 3.0f + control2 * omt * t2 * 3.0f + end * (t2 * t)
            """,
        ),
        Helper(
            "bezierDerivativeOf",
            listOf("start", "control1", "control2", "end", "t"),
            """
            val omt = 1.0f - t
            val a = (control1 - start) * 3.0f * (omt * omt)
            val b = (control2 - control1) * 6.0f * omt * t
            return a + b + (end - control2) * 3.0f * (t * t)
            """,
        ),
    )

    /** Method name in Godot to the body of the Kotlin function. */
    val methods: Map<String, String> = mapOf(
        "angle" to "return kotlin.math.atan2(y, x).toDouble()",
        "angle_to" to "return kotlin.math.atan2(x * to.y - y * to.x, x * to.x + y * to.y).toDouble()",
        "angle_to_point" to "return (to - this).angle()",
        "direction_to" to "return Vector2(to.x - x, to.y - y).normalized()",
        "distance_to" to "return $SQRT((x - to.x) * (x - to.x) + (y - to.y) * (y - to.y)).toDouble()",
        "distance_squared_to" to "return ((x - to.x) * (x - to.x) + (y - to.y) * (y - to.y)).toDouble()",
        "length" to "return $SQRT(x * x + y * y).toDouble()",
        "length_squared" to "return (x * x + y * y).toDouble()",
        "limit_length" to """
            val current = $SQRT(x * x + y * y)
            val limit = length.toFloat()
            return if (current > 0f && limit < current) Vector2(x / current * limit, y / current * limit) else this
        """,
        "normalized" to """
            if (!x.isFinite() || !y.isFinite()) return Vector2()
            val squared = x * x + y * y
            if (squared == 0f) return Vector2()
            val current = $SQRT(squared)
            return Vector2(x / current, y / current)
        """,
        "is_normalized" to """
            val squared = x * x + y * y
            return squared == 1f || $ABS(squared - 1f) < 0.001f
        """,
        "is_equal_approx" to "return approx(x, to.x) && approx(y, to.y)",
        "is_zero_approx" to "return $ABS(x) < $EPSILON && $ABS(y) < $EPSILON",
        "is_finite" to "return x.isFinite() && y.isFinite()",
        "posmod" to "return Vector2(fposmodOf(x, mod.toFloat()), fposmodOf(y, mod.toFloat()))",
        "posmodv" to "return Vector2(fposmodOf(x, modv.x), fposmodOf(y, modv.y))",
        "project" to "return b * ((x * b.x + y * b.y) / (b.x * b.x + b.y * b.y)).toDouble()",
        "lerp" to """
            val w = weight.toFloat()
            return Vector2(lerpOf(x, to.x, w), lerpOf(y, to.y, w))
        """,
        "slerp" to """
            val startSquared = x * x + y * y
            val endSquared = to.x * to.x + to.y * to.y
            if (startSquared == 0f || endSquared == 0f) return lerp(to, weight)
            val start = $SQRT(startSquared)
            val resultLength = lerpOf(start, $SQRT(endSquared), weight.toFloat())
            val angle = angleTo(to).toFloat()
            return rotated((angle * weight.toFloat()).toDouble()) * (resultLength / start).toDouble()
        """,
        "cubic_interpolate" to """
            val w = weight.toFloat()
            return Vector2(cubicOf(x, b.x, preA.x, postB.x, w), cubicOf(y, b.y, preA.y, postB.y, w))
        """,
        "cubic_interpolate_in_time" to """
            val w = weight.toFloat()
            val toT = bT.toFloat()
            val preT = preAT.toFloat()
            val postT = postBT.toFloat()
            return Vector2(
                cubicInTimeOf(x, b.x, preA.x, postB.x, w, toT, preT, postT),
                cubicInTimeOf(y, b.y, preA.y, postB.y, w, toT, preT, postT),
            )
        """,
        "bezier_interpolate" to """
            val at = t.toFloat()
            return Vector2(
                bezierOf(x, control1.x, control2.x, end.x, at),
                bezierOf(y, control1.y, control2.y, end.y, at),
            )
        """,
        "bezier_derivative" to """
            val at = t.toFloat()
            return Vector2(
                bezierDerivativeOf(x, control1.x, control2.x, end.x, at),
                bezierDerivativeOf(y, control1.y, control2.y, end.y, at),
            )
        """,
        "max_axis_index" to "return if (x < y) 1L else 0L",
        "min_axis_index" to "return if (x < y) 0L else 1L",
        "move_toward" to """
            val step = delta.toFloat()
            val dx = to.x - x
            val dy = to.y - y
            val distance = $SQRT(dx * dx + dy * dy)
            return if (distance <= step || distance < $EPSILON) {
                to
            } else {
                Vector2(x + dx / distance * step, y + dy / distance * step)
            }
        """,
        "rotated" to """
            val sine = kotlin.math.sin(angle.toFloat())
            val cosine = kotlin.math.cos(angle.toFloat())
            return Vector2(x * cosine - y * sine, x * sine + y * cosine)
        """,
        "orthogonal" to "return Vector2(y, -x)",
        "floor" to "return Vector2($FLOOR(x), $FLOOR(y))",
        "ceil" to "return Vector2(kotlin.math.ceil(x), kotlin.math.ceil(y))",
        "round" to "return Vector2(platform.posix.roundf(x), platform.posix.roundf(y))",
        "aspect" to "return (x / y).toDouble()",
        "dot" to "return (x * with.x + y * with.y).toDouble()",
        "slide" to """
            // The engine rejects a normal that is not normalized and returns zero.
            if (!n.isNormalized()) return Vector2()
            val d = x * n.x + y * n.y
            return Vector2(x - n.x * d, y - n.y * d)
        """,
        "bounce" to "return -reflect(n)",
        "reflect" to """
            // The engine rejects a normal that is not normalized and returns zero.
            if (!line.isNormalized()) return Vector2()
            val d = x * line.x + y * line.y
            return Vector2(2.0f * line.x * d - x, 2.0f * line.y * d - y)
        """,
        "cross" to "return (x * with.y - y * with.x).toDouble()",
        "abs" to "return Vector2($ABS(x), $ABS(y))",
        "sign" to "return Vector2(signOf(x), signOf(y))",
        "clamp" to "return Vector2(clampOf(x, min.x, max.x), clampOf(y, min.y, max.y))",
        "clampf" to """
            val low = min.toFloat()
            val high = max.toFloat()
            return Vector2(clampOf(x, low, high), clampOf(y, low, high))
        """,
        "snapped" to "return Vector2(snappedOf(x, step.x), snappedOf(y, step.y))",
        "snappedf" to "return Vector2(snappedOf(x, step.toFloat()), snappedOf(y, step.toFloat()))",
        "min" to "return Vector2(if (x < with.x) x else with.x, if (y < with.y) y else with.y)",
        "minf" to """
            val other = with.toFloat()
            return Vector2(if (x < other) x else other, if (y < other) y else other)
        """,
        "max" to "return Vector2(if (x > with.x) x else with.x, if (y > with.y) y else with.y)",
        "maxf" to """
            val other = with.toFloat()
            return Vector2(if (x > other) x else other, if (y > other) y else other)
        """,
        "from_angle" to "return Vector2(kotlin.math.cos(angle.toFloat()), kotlin.math.sin(angle.toFloat()))",
    )

    /** `operator right_type` to the body of the Kotlin operator. The rest of the operators go to the engine. */
    val operators: Map<String, String> = mapOf(
        "unary- " to "return Vector2(-x, -y)",
        "unary+ " to "return this",
        "not " to "return x == 0f && y == 0f",
        "* int" to "return Vector2(x * other.toFloat(), y * other.toFloat())",
        "/ int" to "return Vector2(x / other.toFloat(), y / other.toFloat())",
        "* float" to "return Vector2(x * other.toFloat(), y * other.toFloat())",
        "/ float" to "return Vector2(x / other.toFloat(), y / other.toFloat())",
        "+ Vector2" to "return Vector2(x + other.x, y + other.y)",
        "- Vector2" to "return Vector2(x - other.x, y - other.y)",
        "* Vector2" to "return Vector2(x * other.x, y * other.y)",
        "/ Vector2" to "return Vector2(x / other.x, y / other.y)",
        "< Vector2" to """
            val less = if (x == other.x) y < other.y else x < other.x
            if (less) return -1
            val greater = if (x == other.x) other.y < y else other.x < x
            return if (greater) 1 else 0
        """,
    )
}
