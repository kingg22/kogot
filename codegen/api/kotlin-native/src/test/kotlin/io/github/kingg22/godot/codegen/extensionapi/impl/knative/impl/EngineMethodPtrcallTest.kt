package io.github.kingg22.godot.codegen.extensionapi.impl.knative.impl

import io.github.kingg22.godot.codegen.extensionapi.Context
import io.github.kingg22.godot.codegen.extensionapi.impl.knative.KotlinNativeTypeResolver
import io.github.kingg22.godot.codegen.extensionapi.impl.noop.EmptyContext
import io.github.kingg22.godot.codegen.extensionapi.impl.noop.NoOpPackageRegistry
import io.github.kingg22.godot.codegen.models.config.BuildConfiguration
import io.github.kingg22.godot.codegen.models.extensionapi.BuiltinClass
import io.github.kingg22.godot.codegen.models.extensionapi.EngineClass
import io.github.kingg22.godot.codegen.models.extensionapi.domain.ResolvedBuiltinClass
import io.github.kingg22.godot.codegen.models.extensionapi.domain.ResolvedBuiltinLayout
import io.github.kingg22.godot.codegen.models.extensioninterface.GDExtensionInterface
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** An engine method passes its values to a `kogot_ptrcall_*` C function, and allocates nothing for them. */
class EngineMethodPtrcallTest {
    private val generator = EngineMethodImplGen(KotlinNativeTypeResolver()).apply {
        initialize(
            ImplementationPackageRegistry(
                "test.api",
                GDExtensionInterface(emptyList(), 1, "", emptyList(), emptyList()),
            ),
        )
    }
    private val testContext: Context = EmptyContext(NoOpPackageRegistry("test.api"))

    /** The body of a method, as one single-spaced string: KotlinPoet wraps long lines wherever it likes. */
    private fun body(
        returnValue: String?,
        vararg argumentTypes: String,
        static: Boolean = false,
        context: Context = testContext,
    ): String {
        val arguments = argumentTypes.withIndex().joinToString { (i, type) -> """{"name": "a$i", $type}""" }
        val returns = returnValue?.let { """, "return_value": {$it}""" }.orEmpty()
        val method = Json.decodeFromString<EngineClass.ClassMethod>(
            """{"name": "m", "is_const": false, "is_vararg": false, "is_static": $static, "is_virtual": false,
                "hash": 1, "arguments": [$arguments]$returns}""",
        )
        return context(context) { generator.buildMethodBody(method, "Node") }
            .toString()
            .replace(Regex("\\s+"), " ")
    }

    private fun type(name: String, meta: String? = null) =
        """"type": "$name"""" + meta?.let { """, "meta": "$it"""" }.orEmpty()

    @Test
    fun `scalar arguments travel in int64 slots and the return comes back in one`() {
        val code = body(
            type("int", "int32"),
            type("bool"),
            type("int", "int32"),
            type("int"),
            type("float"),
        )

        assertTrue(code.contains("val retSlot = test.`internal`.ffi.kogot_ptrcall_r4("), code)
        assertTrue(code.contains("if (a0) 1L else 0L, a1.toLong(), a2, a3.toRawBits(), )"), code)
        assertTrue(code.contains("0u,"), code)
        assertTrue(code.contains("return retSlot.toInt()"), code)
        assertFalse(code.contains("memScoped"), code)
        assertFalse(code.contains("alloc"), code)
    }

    @Test
    fun `bool, float and unsigned returns are decoded from the slot`() {
        assertTrue(body(type("bool")).contains("return retSlot.toByte() != 0.toByte()"))
        assertTrue(body(type("float")).contains("return kotlin.Double.fromBits(retSlot)"))
        assertTrue(body(type("int", "uint64")).contains("return retSlot.toULong()"))
    }

    @Test
    fun `a void method passes a null return and a static one a null object`() {
        val code = body(null, type("bool"), static = true)

        assertTrue(code.contains("kogot_ptrcall_v1("), code)
        assertTrue(code.contains("methodNodeM_Bind, null, null, 0u,"), code)
        assertFalse(code.contains("return"), code)
    }

    @Test
    fun `a method without arguments has no mask`() {
        val code = body(null)

        assertTrue(code.contains("kogot_ptrcall_v0("), code)
        assertFalse(code.contains("0u"), code)
    }

    @Test
    fun `more arguments than the C header declares fail at generation`() {
        assertThrows(IllegalStateException::class.java) {
            val _ = body(null, *Array(17) { type("bool") })
        }
    }

    @Test
    fun `with double precision a Vector2 goes by pointer and is read out of a buffer`() {
        val vector2 = ResolvedBuiltinClass(
            raw = Json.decodeFromString<BuiltinClass>(
                """{"name": "Vector2", "indexing_return_type": null, "is_keyed": false, "has_destructor": false,
                    "operators": [], "constructors": [], "members": [], "methods": []}""",
            ),
            layout = ResolvedBuiltinLayout("Vector2", BuildConfiguration.DOUBLE_64, 16, 8, emptyMap(), emptyMap()),
            constructors = emptyList(),
            enums = emptyList(),
        )
        val double = EmptyContext(NoOpPackageRegistry("test.api"), "double", listOf(vector2))

        val code = body(type("Vector2"), type("Vector2"), context = double)

        assertFalse("PtrcallSlot" in code, code)
        assertTrue(code.contains("kogot_ptrcall_v1("), code)
        assertTrue(code.contains("a0.rawPtr"), code)
        assertTrue(code.contains("retPtr, 1u,"), code)
        assertTrue(code.contains("Vector2.readFrom(retPtr)"), code)
    }

    @Test
    fun `a vararg method closes each temporary it creates, also when reading an argument pointer throws`() {
        val method = Json.decodeFromString<EngineClass.ClassMethod>(
            """{"name": "m", "is_const": false, "is_vararg": true, "is_static": false, "is_virtual": false,
                "hash": 1, "arguments": [{"name": "a0", "type": "StringName"}]}""",
        )
        val code = context(testContext) { generator.buildMethodBody(method, "Node") }.toString()

        assertTrue(code.contains("().use { retPtr ->"), code)
        assertTrue(code.contains(".use { fixedArg0Variant ->"), code)
        assertFalse(code.contains("close()"), code)
    }
}
