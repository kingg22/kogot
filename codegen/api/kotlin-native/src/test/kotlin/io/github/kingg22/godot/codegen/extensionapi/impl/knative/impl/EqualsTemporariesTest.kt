package io.github.kingg22.godot.codegen.extensionapi.impl.knative.impl

import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.TypeSpec
import io.github.kingg22.godot.codegen.extensionapi.Context
import io.github.kingg22.godot.codegen.extensionapi.impl.knative.KotlinNativeTypeResolver
import io.github.kingg22.godot.codegen.extensionapi.impl.noop.EmptyContext
import io.github.kingg22.godot.codegen.extensionapi.impl.noop.NoOpPackageRegistry
import io.github.kingg22.godot.codegen.models.extensionapi.BuiltinClass
import io.github.kingg22.godot.codegen.models.extensionapi.domain.ResolvedBuiltinClass
import io.github.kingg22.godot.codegen.models.extensioninterface.GDExtensionInterface
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** The generated `equals` closes the operands it converts `other` into, and only those. */
class EqualsTemporariesTest {
    private val registry =
        ImplementationPackageRegistry("test.api", GDExtensionInterface(emptyList(), 1, "", emptyList(), emptyList()))
    private val methodGenerator = BuiltinMethodImplGen(KotlinNativeTypeResolver()).apply { initialize(registry) }

    private fun builtin(name: String, hasDestructor: Boolean, vararg rightTypes: String): ResolvedBuiltinClass {
        val operators = rightTypes.joinToString {
            """{"name": "==", "right_type": "$it", "return_type": "bool"}"""
        }
        val raw = Json.decodeFromString<BuiltinClass>(
            """{"name": "$name", "is_keyed": false, "has_destructor": $hasDestructor, "operators": [$operators]}""",
        )
        return ResolvedBuiltinClass(raw, null, emptyList(), emptyList())
    }

    private val string = builtin("String", hasDestructor = true, "Variant", "String", "StringName")
    private val stringName = builtin("StringName", hasDestructor = true, "Variant", "String", "StringName")
    private val vector2 = builtin("Vector2", hasDestructor = false, "Variant", "Vector2")

    private fun equalsBody(cls: ResolvedBuiltinClass): String {
        val context: Context =
            EmptyContext(NoOpPackageRegistry("test.api"), builtins = listOf(string, stringName, vector2))
        return context(context) { methodGenerator.buildEqualsOperatorBody(cls).toString() }
            .replace(Regex("\\s+"), " ")
    }

    @Test
    fun `the operands converted from a String or a Variant are closed after the call`() {
        val code = equalsBody(string)

        assertTrue(code.contains("var temporary: kotlin.AutoCloseable? = null"), code)
        assertTrue(code.contains("(other).also { temporary = it }.rawPtr"), code)
        assertTrue(code.contains("val tmp = other.toGodotString() temporary = tmp"), code)
        assertTrue(code.contains("val tmp = other.toStringName() temporary = tmp"), code)
        assertTrue(code.contains("temporary.use {"), code)
        // `other` itself belongs to the caller.
        assertFalse(code.contains("temporary = other"), code)
        assertFalse(code.contains("other.close()"), code)
    }

    @Test
    fun `a value type operand is left to its Cleaner`() {
        val code = equalsBody(vector2)

        assertTrue(code.contains("val tmp = other.toVector2()"), code)
        assertFalse(code.contains("temporary"), code)
    }

    @Test
    fun `Variant equals closes the Variant it converted and the result, not the argument`() {
        val generator = VariantImplGen(KotlinNativeTypeResolver()).apply { initialize(registry) }
        val classBuilder = TypeSpec.classBuilder("Variant")
        context(EmptyContext(NoOpPackageRegistry("test.api"))) {
            generator.buildVariantOperations(classBuilder, ClassName("test.api", "Variant"))
        }
        val code = classBuilder.build().toString().replace(Regex("\\s+"), " ")

        assertTrue(code.contains("?.use { it.toBoolOrNull() } ?: false"), code)
        assertTrue(code.contains("finally { if (rh !== other) rh.close() }"), code)
    }
}
