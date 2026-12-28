package io.github.kingg22.godot.codegen.extensionapi.impl.knative.generators

import io.github.kingg22.godot.codegen.extensionapi.Context
import io.github.kingg22.godot.codegen.extensionapi.impl.knative.KotlinNativeTypeResolver
import io.github.kingg22.godot.codegen.extensionapi.impl.noop.NoOpPackageRegistry
import io.github.kingg22.godot.codegen.impl.extensionapi.loadExtensionApi
import io.github.kingg22.godot.codegen.models.config.BuildConfiguration
import io.github.kingg22.godot.codegen.models.config.CodegenOptions
import io.github.kingg22.godot.codegen.models.extensionapi.MethodArg
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SharedDefaultArgumentsTest {
    private val resolver = KotlinNativeTypeResolver()
    private val shared = SharedDefaultArguments(DefaultValueGenerator(resolver))
    private val testContext = Context.buildFromApi(
        api = loadExtensionApi(),
        rootPackage = "test",
        packageRegistryFactory = { _, _ -> NoOpPackageRegistry("test") },
        options = CodegenOptions(buildConfiguration = BuildConfiguration.FLOAT_64),
    )

    private fun reference(type: String, value: String): String? = context(testContext) {
        val arg = MethodArg("value", type, defaultValue = value)
        shared.reference(arg, resolver.resolve(arg))?.toString()
    }

    @Test
    fun `a value that the type declares as a constant uses the constant`() {
        assertEquals("test.Color.WHITE", reference("Color", "Color(1, 1, 1, 1)"))
        assertEquals("test.Vector2.ZERO", reference("Vector2", "Vector2(0, 0)"))
        assertEquals("test.Transform2D.IDENTITY", reference("Transform2D", "Transform2D(1, 0, 0, 1, 0, 0)"))
    }

    @Test
    fun `a value without a constant is declared once in the generated object`() {
        val first = reference("Vector2i", "Vector2i(-1, -1)")
        assertEquals("test.DefaultArgumentConstants.VECTOR2I_NEG1_NEG1", first)
        assertEquals(first, reference("Vector2i", "Vector2i(-1, -1)"))
        assertEquals("test.DefaultArgumentConstants.COLOR_0_0_0_0", reference("Color", "Color(0, 0, 0, 0)"))

        val file = context(testContext) { checkNotNull(shared.generateFile()).toString() }

        assertEquals(1, Regex("val VECTOR2I_NEG1_NEG1").findAll(file).count(), file)
        assertTrue(file.contains("val COLOR_0_0_0_0"), file)
        assertTrue(file.contains("internal object DefaultArgumentConstants"), file)
    }

    @Test
    fun `primitives and closeable builtins are left to the other default paths`() {
        assertNull(reference("int", "0"))
        assertNull(reference("Array", "[]"))
        assertNull(reference("String", "\"\""))
    }
}
