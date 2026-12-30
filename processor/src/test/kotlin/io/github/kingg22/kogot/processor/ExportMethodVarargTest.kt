package io.github.kingg22.kogot.processor

import io.github.kingg22.kogot.processor.ksp.hasNoKogotDiagnostics
import io.github.kingg22.kogot.processor.ksp.runKogotProcessor
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

/**
 * **Current behavior, not the wanted one:** `@ExportMethod` does not support `vararg`. The processor ignores the
 * modifier and treats the parameter as a single argument of the element type, without any diagnostic. These tests
 * document it; whoever adds `vararg` support replaces them.
 */
class ExportMethodVarargTest {
    private fun player(members: String) = """
        package game

        import io.github.kingg22.godot.api.annotations.ExportMethod
        import io.github.kingg22.godot.api.annotations.Godot
        import io.github.kingg22.godot.api.builtin.*
        import io.github.kingg22.godot.api.core.Node

        @Godot
        class Player : Node() {
            $members
        }
    """

    @ParameterizedTest
    @CsvSource(
        "Int,INT",
        "Long,INT",
        "Float,FLOAT",
        "Boolean,BOOL",
        "String,STRING",
        "StringName,STRING_NAME",
        "Vector2,VECTOR2",
        "Variant,NIL",
    )
    fun `a vararg parameter is registered and read as one argument of its element type`(
        type: String,
        variantType: String,
    ) = runKogotProcessor(player("@ExportMethod fun take(vararg values: $type) {}")) {
        hasNoKogotDiagnostics()
        generatedSourceFileWithPath("game/Player_Binding.kt").apply {
            contains("MethodArgument(Variant.Type.$variantType, \"values\")")
            contains("readArgumentOrNull<$type>(rawArg0)")
            contains("obj.take(arg0)")
            contains("argCount != 1L")
            doesNotContain("VARARG")
        }
    }

    @Test
    fun `fixed parameters before a vararg add one argument for the whole vararg`() = runKogotProcessor(
        player("@ExportMethod fun log(prefix: String, vararg values: Int) {}"),
    ) {
        hasNoKogotDiagnostics()
        generatedSourceFileWithPath("game/Player_Binding.kt").apply {
            contains("MethodArgument(Variant.Type.STRING, \"prefix\")")
            contains("MethodArgument(Variant.Type.INT, \"values\")")
            contains("argCount != 2L")
            contains("obj.log(arg0, arg1)")
        }
    }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = [
            "vararg values: Int, suffix: Int",
            "vararg values: Int, suffix: String = \"\"",
            "prefix: String, vararg values: Int, suffix: Int",
        ],
    )
    fun `parameters after a vararg are an error, Godot cannot express them`(parameters: String) = runKogotProcessor(
        player("@ExportMethod fun log($parameters) {}"),
    ) {
        hasErrorContaining("KOGOT-105")
    }

    @Test
    fun `a vararg of objects takes a single object`() = runKogotProcessor(
        player("@ExportMethod fun adopt(vararg nodes: Node) {}"),
    ) {
        hasNoKogotDiagnostics()
        generatedSourceFileWithPath("game/Player_Binding.kt").apply {
            contains("MethodArgument(Variant.Type.OBJECT, \"nodes\", className = \"Node\")")
            contains("readObjectArgumentOrNull<Node>(rawArg0)")
            contains("obj.adopt(arg0)")
        }
    }

    @Test
    fun `a vararg of an unsupported element type is rejected like a single parameter`() = runKogotProcessor(
        player("@ExportMethod fun take(vararg values: Byte) {}"),
    ) {
        hasErrorContaining("KOGOT-102")
    }
}
