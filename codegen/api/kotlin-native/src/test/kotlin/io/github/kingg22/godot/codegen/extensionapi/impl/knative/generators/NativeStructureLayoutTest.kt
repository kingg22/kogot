@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)

package io.github.kingg22.godot.codegen.extensionapi.impl.knative.generators

import com.squareup.kotlinpoet.TypeSpec
import io.github.kingg22.godot.codegen.extensionapi.Context
import io.github.kingg22.godot.codegen.extensionapi.impl.knative.KotlinNativeTypeResolver
import io.github.kingg22.godot.codegen.extensionapi.impl.knative.impl.ImplementationPackageRegistry
import io.github.kingg22.godot.codegen.extensionapi.impl.knative.impl.KNativeImplGen
import io.github.kingg22.godot.codegen.extensionapi.impl.noop.NoOpPackageRegistry
import io.github.kingg22.godot.codegen.models.config.BuildConfiguration
import io.github.kingg22.godot.codegen.models.config.CodegenOptions
import io.github.kingg22.godot.codegen.models.extensionapi.ExtensionApi
import io.github.kingg22.godot.codegen.models.extensioninterface.GDExtensionInterface
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

/**
 * Native structures are read straight out of engine memory, so every offset has to be the one the C++ compiler uses.
 * The expected values come from `offsetof` on mirrors of the engine structs, built with `clang++` and `real_t = float`.
 */
class NativeStructureLayoutTest {
    private val json = Json { ignoreUnknownKeys = true }

    /** Expected `size`, `align` and field offsets of each structure in a `float_64` build. */
    private val expected = mapOf(
        "CaretInfo" to Layout(40, 4, 0, 16, 32, 36),
        "Glyph" to Layout(40, 8, 0, 4, 8, 9, 10, 12, 16, 20, 24, 32, 36),
        "PhysicsServer2DExtensionMotionResult" to Layout(80, 8, 0, 8, 16, 24, 32, 40, 44, 48, 52, 56, 64, 72),
        "PhysicsServer2DExtensionRayResult" to Layout(48, 8, 0, 8, 16, 24, 32, 40),
        "PhysicsServer2DExtensionShapeRestInfo" to Layout(48, 8, 0, 8, 16, 24, 32, 36),
        "PhysicsServer2DExtensionShapeResult" to Layout(32, 8, 0, 8, 16, 24),
        "PhysicsServer3DExtensionMotionCollision" to Layout(80, 8, 0, 12, 24, 36, 48, 52, 56, 64, 72),
        "PhysicsServer3DExtensionMotionResult" to Layout(2608, 8, 0, 12, 24, 28, 32, 40, 2600),
        "PhysicsServer3DExtensionRayResult" to Layout(56, 8, 0, 12, 24, 32, 40, 48, 52),
        "PhysicsServer3DExtensionShapeRestInfo" to Layout(56, 8, 0, 12, 24, 32, 40, 44),
        "PhysicsServer3DExtensionShapeResult" to Layout(32, 8, 0, 8, 16, 24),
        "ScriptLanguageExtensionProfilingInfo" to Layout(32, 8, 0, 8, 16, 24),
    )

    private class Layout(val size: Int, val align: Int, vararg val offsets: Int)

    private val generated: Map<String, TypeSpec> by lazy {
        val root = File("../../../godot-version/v4_7_2")
        val api = root.resolve("extension_api.json").inputStream().use { json.decodeFromStream<ExtensionApi>(it) }
        val gdInterface = root.resolve("gdextension_interface.json").inputStream()
            .use { json.decodeFromStream<GDExtensionInterface>(it) }
        val context = Context.buildFromApi(
            api = api,
            rootPackage = "test",
            packageRegistryFactory = { _, _ -> NoOpPackageRegistry("test") },
            options = CodegenOptions(buildConfiguration = BuildConfiguration.FLOAT_64),
        )
        val body = KNativeImplGen().apply { initialize(ImplementationPackageRegistry("test", gdInterface)) }
        val generator = KNativeStructureGenerator(KotlinNativeTypeResolver(), body)

        context(context, gdInterface as GDExtensionInterface?) {
            context.model.nativeStructures
                .filter { it.name in expected }
                .associate { it.name to checkNotNull(generator.generateSpec(it)) }
        }
    }

    @Test
    fun `every structure has the size, alignment and offsets of the engine struct`() {
        assertEquals(expected.keys, generated.keys)

        val wrong = expected.mapNotNull { (name, layout) ->
            val code = generated.getValue(name).toString()

            // KotlinPoet writes big numbers with `_` separators.
            fun numbers(regex: String) = Regex(regex).findAll(code).map { it.groupValues[1].replace("_", "").toInt() }
            val actual = numbers("""size = ([\d_]+)""").first() to numbers("""align = ([\d_]+)\)""").first()
            val offsets = numbers("""offset=([\d_]+)""").toList()
            "$name: size/align=$actual offsets=$offsets"
                .takeIf { actual != layout.size to layout.align || offsets != layout.offsets.toList() }
        }

        assertEquals(emptyList<String>(), wrong)
    }

    @Test
    fun `every getter and setter reads and writes at the offset of its field`() {
        val storageOffset = Regex("""storage,\s*([\d_]+)""")

        val wrong = expected.flatMap { (name, layout) ->
            val fields = generated.getValue(name).propertySpecs.filter { it.name != "storage" }
            assertEquals(layout.offsets.size, fields.size, name)

            fields.zip(layout.offsets.asList()).flatMap { (field, offset) ->
                listOf("get" to field.getter, "set" to field.setter).mapNotNull { (kind, accessor) ->
                    val used = storageOffset.findAll(accessor.toString())
                        .map { it.groupValues[1].replace("_", "").toInt() }
                        .toList()
                    "$name.${field.name} $kind: uses $used, expected $offset".takeIf { used != listOf(offset) }
                }
            }
        }

        assertEquals(emptyList<String>(), wrong)
    }

    @Test
    fun `an enum field is read and written as a C int`() {
        val code = generated.getValue("CaretInfo").toString()

        assertTrue(code.contains("getInt(storage, 32)"), code)
        assertTrue(code.contains("setInt(storage, 36, value.value.toInt())"), code)
    }
}
