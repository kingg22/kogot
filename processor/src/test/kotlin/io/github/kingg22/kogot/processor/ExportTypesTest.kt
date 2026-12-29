package io.github.kingg22.kogot.processor

import io.github.kingg22.kogot.processor.ksp.hasNoKogotDiagnostics
import io.github.kingg22.kogot.processor.ksp.runKogotProcessor
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

/** The Kotlin types `@ExportMethod` and `@Export` trampolines read and write (#247). */
class ExportTypesTest {
    private fun player(members: String) = """
        package game

        import io.github.kingg22.godot.api.annotations.Export
        import io.github.kingg22.godot.api.annotations.ExportMethod
        import io.github.kingg22.godot.api.annotations.Godot
        import io.github.kingg22.godot.api.builtin.*
        import io.github.kingg22.godot.api.core.Node

        typealias Items = GodotArray<Variant>

        @Godot
        class Player : Node() {
            $members
        }
    """

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = [
            "Int|Int|INT",
            "Long|Long|INT",
            "Short|Short|INT",
            "Float|Float|FLOAT",
            "Double|Double|FLOAT",
            "Boolean|Boolean|BOOL",
            "String|String|STRING",
            "GodotString|GodotString|STRING",
            "StringName|StringName|STRING_NAME",
            "NodePath|NodePath|NODE_PATH",
            "Vector2|Vector2|VECTOR2",
            "Vector2i|Vector2i|VECTOR2I",
            "Vector3|Vector3|VECTOR3",
            "Vector3i|Vector3i|VECTOR3I",
            "Vector4|Vector4|VECTOR4",
            "Vector4i|Vector4i|VECTOR4I",
            "Rect2|Rect2|RECT2",
            "Rect2i|Rect2i|RECT2I",
            "Transform2D|Transform2D|TRANSFORM2D",
            "Transform3D|Transform3D|TRANSFORM3D",
            "Plane|Plane|PLANE",
            "Quaternion|Quaternion|QUATERNION",
            "AABB|Aabb|AABB",
            "Basis|Basis|BASIS",
            "Projection|Projection|PROJECTION",
            "Color|Color|COLOR",
            "RID|Rid|RID",
            "Callable|Callable|CALLABLE",
            "Signal|Signal|SIGNAL",
            "Items|GodotArray<Variant>|ARRAY",
            "GodotArray<Long>|GodotArray<Long>|ARRAY",
            "GodotArray<Node?>|GodotArray<Node?>|ARRAY",
            "GodotArray<GodotArray<Int>>|GodotArray<GodotArray<Int>>|ARRAY",
            "Dictionary<String, Long>|Dictionary<String, Long>|DICTIONARY",
            "PackedByteArray|PackedByteArray|PACKED_BYTE_ARRAY",
            "PackedInt32Array|PackedInt32Array|PACKED_INT32_ARRAY",
            "PackedInt64Array|PackedInt64Array|PACKED_INT64_ARRAY",
            "PackedFloat32Array|PackedFloat32Array|PACKED_FLOAT32_ARRAY",
            "PackedFloat64Array|PackedFloat64Array|PACKED_FLOAT64_ARRAY",
            "PackedStringArray|PackedStringArray|PACKED_STRING_ARRAY",
            "PackedVector2Array|PackedVector2Array|PACKED_VECTOR2_ARRAY",
            "PackedVector3Array|PackedVector3Array|PACKED_VECTOR3_ARRAY",
            "PackedVector4Array|PackedVector4Array|PACKED_VECTOR4_ARRAY",
            "PackedColorArray|PackedColorArray|PACKED_COLOR_ARRAY",
        ],
    )
    fun `a parameter is read with its own Kotlin type`(declared: String, read: String, variantType: String) =
        runKogotProcessor(player("@ExportMethod fun take(value: $declared) {}")) {
            hasNoKogotDiagnostics()
            generatedSourceFileWithPath("game/Player_Binding.kt").apply {
                contains("readArgumentOrNull<$read>(rawArg0)")
                contains("MethodArgument(Variant.Type.$variantType, \"value\")")
            }
        }

    @Test
    fun `a Variant parameter, return or property is registered as NIL, not as OBJECT`() = runKogotProcessor(
        player(
            """
            @Export var raw: Variant = Variant()
            @ExportMethod fun echo(value: Variant): Variant = value
            """,
        ),
    ) {
        hasNoKogotDiagnostics()
        generatedSourceFileWithPath("game/Player_Binding.kt").apply {
            contains("returnType = Variant.Type.NIL")
            contains("MethodArgument(Variant.Type.NIL, \"value\")")
            contains("registerProperty(\"Player\", \"raw\", Variant.Type.NIL")
            doesNotContain("Variant.Type.OBJECT")
        }
    }

    @Test
    fun `a Variant return is copied without converting it`() = runKogotProcessor(
        player(
            """
            @ExportMethod fun echo(value: Variant): Variant = value
            @ExportMethod fun maybe(): Variant? = null
            """,
        ),
    ) {
        hasNoKogotDiagnostics()
        generatedSourceFileWithPath("game/Player_Binding.kt").apply {
            contains("copyReturnVariant(returnValue, result, result)")
            contains("copyReturnVariant(returnValue, result ?: Variant(), result)")
            doesNotContain("result.toVariant()")
        }
    }

    @Test
    fun `a Short return is widened before converting it`() = runKogotProcessor(
        player(
            """
            @ExportMethod fun small(): Short = 1
            @ExportMethod fun maybe(): Short? = null
            """,
        ),
    ) {
        hasNoKogotDiagnostics()
        generatedSourceFileWithPath("game/Player_Binding.kt").apply {
            contains("result.toLong().toVariant()")
            contains("result?.toLong().toVariant()")
        }
    }

    @Test
    fun `an exported property is read and written with its own Kotlin type`() = runKogotProcessor(
        player(
            """
            @Export var score: Long = 0L
            @Export var tint: Color = Color()
            @Export var scores: GodotArray<Long> = GodotArray()
            @Export var raw: Variant = Variant()
            """,
        ),
    ) {
        hasNoKogotDiagnostics()
        generatedSourceFileWithPath("game/Player_Binding.kt").apply {
            contains("obj.score = readArgumentOrNull<Long>(value)")
            contains("obj.tint = readArgumentOrNull<Color>(value)")
            contains("obj.scores = readArgumentOrNull<GodotArray<Long>>(value)")
            contains("obj.raw = readArgumentOrNull<Variant>(value)")
            contains("copyReturnVariant(returnValue, value, value)")
        }
    }

    @Test
    fun `a nullable parameter or property takes null, except a Variant`() = runKogotProcessor(
        player(
            """
            @ExportMethod fun take(tint: Color?, raw: Variant?) {}
            @Export var score: Long? = null
            """,
        ),
    ) {
        hasNoKogotDiagnostics()
        generatedSourceFileWithPath("game/Player_Binding.kt").apply {
            contains("if (isNullObjectArgument(rawArg0)) null else readArgumentOrNull<Color>(rawArg0)")
            contains("val arg1 = readArgumentOrNull<Variant>(rawArg1)")
            contains("obj.score = if (isNullObjectArgument(value)) null else readArgumentOrNull<Long>(value)")
        }
    }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = [
            "Values<Long>|GodotArray<Long>",
            "Values<Node?>|GodotArray<Node?>",
            "ByName<Int>|Dictionary<String, Int>",
            "Nested<Int>|GodotArray<GodotArray<Int>>",
            "Same<Color>|Color",
        ],
    )
    fun `a generic type alias keeps its type arguments`(declared: String, read: String) = runKogotProcessor(
        """
        package game

        import io.github.kingg22.godot.api.annotations.ExportMethod
        import io.github.kingg22.godot.api.annotations.Godot
        import io.github.kingg22.godot.api.builtin.*
        import io.github.kingg22.godot.api.core.Node

        typealias Values<T> = GodotArray<T>
        typealias ByName<V> = Dictionary<String, V>
        typealias Nested<E> = Values<Values<E>>
        typealias Same<T> = T

        @Godot
        class Player : Node() {
            @ExportMethod fun take(value: $declared) {}
        }
        """,
    ) {
        hasNoKogotDiagnostics()
        generatedSourceFileWithPath("game/Player_Binding.kt").contains("readArgumentOrNull<$read>(rawArg0)")
    }

    @Test
    fun `a Byte method signature is rejected`() = runKogotProcessor(
        player("@ExportMethod fun take(value: Byte) {}"),
    ) {
        hasErrorContaining("unsupported parameter type 'kotlin.Byte'")
    }
}
