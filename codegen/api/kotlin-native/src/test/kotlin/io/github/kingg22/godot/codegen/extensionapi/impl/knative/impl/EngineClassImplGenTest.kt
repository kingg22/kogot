package io.github.kingg22.godot.codegen.extensionapi.impl.knative.impl

import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.FileSpec
import com.squareup.kotlinpoet.TypeSpec
import io.github.kingg22.godot.codegen.extensionapi.Context
import io.github.kingg22.godot.codegen.extensionapi.impl.noop.EmptyContext
import io.github.kingg22.godot.codegen.extensionapi.impl.noop.NoOpPackageRegistry
import io.github.kingg22.godot.codegen.models.extensionapi.EngineClass
import io.github.kingg22.godot.codegen.models.extensionapi.domain.ResolvedEngineClass
import io.github.kingg22.godot.codegen.models.extensioninterface.GDExtensionInterface
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class EngineClassImplGenTest {
    private val generator = EngineClassImplGen().apply {
        initialize(
            ImplementationPackageRegistry(
                "test.api",
                GDExtensionInterface(emptyList(), 1, "", emptyList(), emptyList()),
            ),
        )
    }
    private val testContext: Context = EmptyContext(NoOpPackageRegistry("test.api"))

    private fun engineClass(
        name: String,
        inherits: String?,
        singleton: Boolean = false,
        instantiable: Boolean = true,
    ) = ResolvedEngineClass(
        raw = EngineClass(
            name = name,
            isRefcounted = false,
            isInstantiable = instantiable,
            apiType = "core",
            inherits = inherits,
        ),
        isSingleton = singleton,
        isSingletonExtensible = false,
        enums = emptyList(),
        allMethods = emptyList(),
        allProperties = emptyList(),
        allSignals = emptyList(),
    )

    /** The class and its companion, as one single-spaced string: KotlinPoet wraps long lines wherever it likes. */
    private fun generate(cls: ResolvedEngineClass): String {
        val className = ClassName("test.api", cls.name)
        val classBuilder = TypeSpec.classBuilder(className)
        cls.raw.inherits?.let { classBuilder.superclass(ClassName("test.api", it)) }
        val companionBuilder = TypeSpec.companionObjectBuilder()
        context(testContext) { generator.configureConstructor(cls, classBuilder, companionBuilder, className) }
        classBuilder.addType(companionBuilder.build())
        return FileSpec.get("test.api", classBuilder.build()).toString().replace(Regex("\\s+"), " ")
    }

    @Test
    fun `no constructor takes the native pointer`() {
        val classes = listOf(
            engineClass("Object", null),
            engineClass("Node", "Object"),
            engineClass("Engine", "Object", singleton = true),
        )

        for (cls in classes) {
            val code = generate(cls)
            assertFalse(Regex("constructor\\([^)]*COpaquePointer").containsMatchIn(code), code)
        }
    }

    @Test
    fun `the root claims the pointer in its initializer`() {
        val code = generate(engineClass("Object", null))

        assertTrue(code.contains("internal constructor( chain: ConstructorChain, )"), code)
        assertTrue(code.contains("kogotNativePointer: COpaquePointer? = ConstructionContext.claim(this::class)"), code)
        assertTrue(code.contains("else KotlinClasses.attacherOf(this::class)"), code)
        assertTrue(code.contains("override val rawPtr: COpaquePointer get() = checkNotNull(kogotNativePointer)"), code)
    }

    @Test
    fun `a derived class chains and only creates the object when there is none`() {
        val code = generate(engineClass("Node", "Object"))

        assertTrue(code.contains(": Object(chain)"), code)
        assertTrue(code.contains("public constructor() : this(ConstructorChain)"), code)
        assertTrue(
            code.contains("if (kogotCreateNativeObject(\"Node\", Node::class)) { finishConstruction(this) }"),
            code,
        )
    }

    @Test
    fun `a class Godot cannot instantiate has no public constructor`() {
        val code = generate(engineClass("CanvasItem", "Node", instantiable = false))

        assertTrue(code.contains("internal constructor() : this(ConstructorChain)"), code)
        assertFalse(code.contains("public constructor()"), code)
    }

    @Test
    fun `a singleton wraps the existing object and has no public constructor`() {
        val code = generate(engineClass("Engine", "Object", singleton = true))

        assertTrue(code.contains("private constructor("), code)
        assertFalse(code.contains("public constructor()"), code)
        assertTrue(
            code.contains("ConstructionContext.wrapping(nativePtr, Engine::class) { Engine(ConstructorChain) }"),
            code,
        )
    }
}
