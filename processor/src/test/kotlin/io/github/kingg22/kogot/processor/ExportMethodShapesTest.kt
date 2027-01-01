package io.github.kingg22.kogot.processor

import io.github.kingg22.kogot.processor.ksp.hasNoKogotDiagnostics
import io.github.kingg22.kogot.processor.ksp.runKogotProcessor
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

/**
 * Every shape of an `@ExportMethod` function: what is accepted, what is rejected with a diagnostic, and what is not
 * checked yet. The generated bindings cannot compile on the JVM, so the supported shapes are also run in Godot by the
 * `InteropTest` of the sample game.
 */
class ExportMethodShapesTest {
    private fun source(members: String) = """
        package game

        import io.github.kingg22.godot.api.annotations.ExportMethod
        import io.github.kingg22.godot.api.annotations.Godot
        import io.github.kingg22.godot.api.builtin.*
        import io.github.kingg22.godot.api.core.Node

        typealias Handler = (Int) -> Unit
        data class Data(val x: Int)
        enum class Kind { A }
        @JvmInline value class Id(val x: Int)
        class Plain

        @Godot
        open class Player : Node() {
            $members
        }
    """

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = [
            "fun f() {}|obj.f()",
            "fun f() = 42|obj.f()",
            "fun f(a: Int): Int = a|obj.f(arg0)",
            "fun f(a: Int?) {}|obj.f(arg0)",
            "fun f(a: String?) {}|obj.f(arg0)",
            "fun f(): Variant? = null|obj.f()",
            "fun f(): Node? = null|obj.f()",
            "fun f(a: Callable): Callable = a|obj.f(arg0)",
            "fun f(a: GodotArray<Node>) {}|obj.f(arg0)",
            "operator fun plus(a: Int): Int = a|obj.plus(arg0)",
            "infix fun f(a: Int): Int = a|obj.f(arg0)",
            "inline fun f(): Int = 1|obj.f()",
            "tailrec fun f(a: Int): Int = if (a == 0) 0 else f(a - 1)|obj.f(arg0)",
            "open fun f() {}|obj.f()",
            "internal fun f() {}|obj.f()",
            "fun `with space`() {}|obj.`with space`()",
        ],
    )
    fun `a supported function shape is registered and called`(function: String, call: String) =
        runKogotProcessor(source("@ExportMethod $function")) {
            hasNoKogotDiagnostics()
            generatedSourceFileWithPath("game/Player_Binding.kt").contains(call)
        }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = [
            // Function types: a callback from GDScript is a `Callable`.
            "fun f(a: (Int) -> Unit) {}",
            "fun f(): () -> Unit = {}",
            "fun f(a: (() -> Unit)?) {}",
            "fun f(a: Handler) {}",
            "fun f(a: suspend () -> Unit) {}",
            // Kotlin types without a Godot counterpart.
            "fun f(a: Data) {}",
            "fun f(): Data = Data(1)",
            "fun f(a: Kind) {}",
            "fun f(a: Id) {}",
            "fun f(a: Plain) {}",
            "fun f(a: List<Int>) {}",
            "fun f(a: Map<String, Int>) {}",
            "fun f(): Set<Int> = emptySet()",
            "fun f(a: Pair<Int, Int>) {}",
            "fun f(a: IntArray) {}",
            "fun f(a: ByteArray) {}",
            "fun f(a: Array<String>) {}",
            "fun f(a: Any) {}",
            "fun f(): Any? = null",
            "fun f(a: Char) {}",
            "fun f(a: CharSequence) {}",
            "fun f(a: Number) {}",
            "fun f(a: UInt) {}",
            "fun f(): ULong = 0u",
            "fun f(a: UByte) {}",
            "fun f(a: Byte) {}",
            "fun f(): Nothing = error(\"\")",
            "fun f(a: Unit) {}",
            // Type parameters have no single Variant type.
            "fun <T> f(a: T) {}",
            "fun <T : Node> f(a: T) {}",
        ],
    )
    fun `an unsupported parameter or return type is rejected`(function: String) =
        runKogotProcessor(source("@ExportMethod $function")) {
            hasErrorContaining("KOGOT-102")
        }

    @ParameterizedTest
    @CsvSource("Int", "Long", "Float", "Double", "Boolean", "String", "GodotString", "Vector2", "Callable")
    fun `a nullable value return is rejected, a typed call cannot receive its null`(type: String) =
        runKogotProcessor(source("@ExportMethod fun f(): $type? = null")) {
            hasErrorContaining("KOGOT-106")
        }

    @Test
    fun `a default argument is rejected`() = runKogotProcessor(source("@ExportMethod fun f(a: Int = 1) {}")) {
        hasErrorContaining("KOGOT-103")
    }

    // Not checked yet: the processor accepts these without a diagnostic. These tests document it.

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = [
            "private fun f() {}",
            "protected fun f() {}",
            "suspend fun f() {}",
            "fun String.f() {}",
            "inline fun <reified T> f() {}",
        ],
    )
    fun `a function the binding cannot call is still generated, so the build fails in generated code`(
        function: String,
    ) = runKogotProcessor(source("@ExportMethod $function")) {
        hasNoKogotDiagnostics()
        generatedSourceFileWithPath("game/Player_Binding.kt").contains("obj.f()")
    }

    @Test
    fun `a base class without @Godot is registered as the Godot parent, which does not exist`() = runKogotProcessor(
        source(""),
        """
        package game

        import io.github.kingg22.godot.api.annotations.Godot
        import io.github.kingg22.godot.api.core.Node

        abstract class Base : Node()

        @Godot
        class Enemy : Base()
        """,
    ) {
        // Godot refuses the class at run time: "non-existing parent class 'Base'".
        hasNoKogotDiagnostics()
        generatedSourceFileWithPath("game/Enemy_Binding.kt").contains("createInstanceFunc(\"Base\", \"Enemy\"")
    }

    @Test
    fun `a companion object function is silently ignored`() = runKogotProcessor(
        source("companion object { @ExportMethod fun f() {} }"),
    ) {
        hasNoKogotDiagnostics()
        generatedSourceFileWithPath("game/Player_Binding.kt").doesNotContain("registerMethod")
    }

    @Test
    fun `overloads are generated twice under the same names`() = runKogotProcessor(
        source("@ExportMethod fun f(a: Int) {}\n@ExportMethod fun f(a: String) {}"),
    ) {
        // Godot has no overloading, and the two `_godot_call_f` properties do not compile.
        hasNoKogotDiagnostics()
        generatedSourceFileWithPath("game/Player_Binding.kt").apply {
            contains("MethodArgument(Variant.Type.INT, \"a\")")
            contains("MethodArgument(Variant.Type.STRING, \"a\")")
            containsMatch("(?s)val _godot_call_f\\b.*val _godot_call_f\\b")
        }
    }
}
