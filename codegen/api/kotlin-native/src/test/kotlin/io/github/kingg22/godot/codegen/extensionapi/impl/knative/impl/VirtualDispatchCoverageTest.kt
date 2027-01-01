package io.github.kingg22.godot.codegen.extensionapi.impl.knative.impl

import com.squareup.kotlinpoet.ClassName
import io.github.kingg22.godot.codegen.extensionapi.Context
import io.github.kingg22.godot.codegen.extensionapi.impl.knative.KotlinNativeTypeResolver
import io.github.kingg22.godot.codegen.extensionapi.impl.noop.NoOpPackageRegistry
import io.github.kingg22.godot.codegen.impl.extensionapi.loadExtensionApi
import io.github.kingg22.godot.codegen.impl.extensionapi.loadExtensionInterface
import io.github.kingg22.godot.codegen.models.config.BuildConfiguration
import io.github.kingg22.godot.codegen.models.config.CodegenOptions
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** A virtual is generated as `open`, so one without a trampoline would compile as an override never called (#249). */
class VirtualDispatchCoverageTest {
    private val context = Context.buildFromApi(
        api = loadExtensionApi(),
        rootPackage = "test",
        packageRegistryFactory = { _, _ -> NoOpPackageRegistry("test") },
        options = CodegenOptions(buildConfiguration = BuildConfiguration.FLOAT_64),
    )
    private val generator = VirtualCallImplGen(KotlinNativeTypeResolver()).apply {
        initialize(ImplementationPackageRegistry("test", loadExtensionInterface()))
    }

    @Test
    fun `every virtual method of the engine is dispatched`() {
        context(context) {
            val virtuals = context.model.engineClasses.flatMap { cls ->
                cls.raw.methods.filter { it.isVirtual }.map { cls.name to it }
            }
            assertTrue(virtuals.isNotEmpty())

            val undispatched = virtuals
                .filterNot { (_, method) -> generator.isSupported(method) }
                .map { (cls, method) -> "$cls.${method.name}" }

            assertEquals(emptyList<String>(), undispatched)
        }
    }

    // A `Ref<T>` return slot has to take a reference: writing the pointer alone lets the object be freed early.
    @Test
    fun `a returned RefCounted is assigned with ref_set_object`() {
        context(context) {
            val cls = context.model.engineClasses.single { it.name == "GLTFDocumentExtension" }
            val method = cls.raw.methods.single { it.name == "_import_object_model_property" }

            val code = generator.buildTrampoline(method, ClassName("test", cls.name)).toString()

            assertTrue(code.contains("ReferenceBinding.setObjectRaw(ret, result?.rawPtr)"), code)
        }
    }
}
