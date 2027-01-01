package io.github.kingg22.godot.codegen.extensionapi.impl.knative.impl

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
    @Test
    fun `every virtual method of the engine is dispatched`() {
        val context = Context.buildFromApi(
            api = loadExtensionApi(),
            rootPackage = "test",
            packageRegistryFactory = { _, _ -> NoOpPackageRegistry("test") },
            options = CodegenOptions(buildConfiguration = BuildConfiguration.FLOAT_64),
        )
        val generator = VirtualCallImplGen(KotlinNativeTypeResolver()).apply {
            initialize(ImplementationPackageRegistry("test", loadExtensionInterface()))
        }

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
}
