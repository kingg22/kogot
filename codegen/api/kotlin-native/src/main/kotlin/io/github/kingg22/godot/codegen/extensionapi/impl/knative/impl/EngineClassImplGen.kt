package io.github.kingg22.godot.codegen.extensionapi.impl.knative.impl

import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.CodeBlock
import com.squareup.kotlinpoet.FunSpec
import com.squareup.kotlinpoet.KModifier
import com.squareup.kotlinpoet.ParameterSpec
import com.squareup.kotlinpoet.ParameterizedTypeName.Companion.parameterizedBy
import com.squareup.kotlinpoet.PropertySpec
import com.squareup.kotlinpoet.STAR
import com.squareup.kotlinpoet.STRING
import com.squareup.kotlinpoet.TypeSpec
import com.squareup.kotlinpoet.withIndent
import io.github.kingg22.godot.codegen.extensionapi.Context
import io.github.kingg22.godot.codegen.impl.buildLazyBlock
import io.github.kingg22.godot.codegen.models.extensionapi.domain.ResolvedEngineClass
import io.github.kingg22.godot.codegen.types.ADOPT_CONSTRUCTED_REFERENCE
import io.github.kingg22.godot.codegen.types.CONSTRUCTION_CONTEXT
import io.github.kingg22.godot.codegen.types.CONSTRUCTOR_CHAIN
import io.github.kingg22.godot.codegen.types.CONSTRUCT_ENGINE_OBJECT
import io.github.kingg22.godot.codegen.types.COPAQUE_POINTER
import io.github.kingg22.godot.codegen.types.FINISH_CONSTRUCTION
import io.github.kingg22.godot.codegen.types.INTERNAL_BINDING
import io.github.kingg22.godot.codegen.types.KOTLIN_CLASSES
import io.github.kingg22.godot.codegen.types.KOTLIN_NATIVE_CLEANER

/**
 * Generates the constructors of Godot engine classes and the native pointer of their root.
 *
 * ## No pointer in any signature (issue #269)
 *
 * No constructor takes the `GDExtensionObjectPtr`: a `@Godot` class is just `class Player : Node()`. The root
 * claims the pointer from `ConstructionContext` in its own initializer, before any subclass initializer runs.
 *
 * | Constructor                          | Who calls it                                  | What it does          |
 * |--------------------------------------|-----------------------------------------------|-----------------------|
 * | `internal (chain: ConstructorChain)` | generated subclasses, wrappers and singletons | nothing but chaining  |
 * | `public ()`                          | user code and `@Godot` subclasses             | creates the object if there is none to claim |
 *
 * A class Godot cannot instantiate has its no-arg constructor `internal`, so extending or constructing it from user
 * code does not compile.
 *
 * Singletons only get the first one (`private` unless they can be extended), used by their companion `instance`.
 *
 * To wrap an existing object, the constructor runs inside `ConstructionContext.wrapping(ptr, Class::class)`.
 *
 * ## RefCounted
 *
 * `RefCounted` and its subclasses are `isRefcounted == true` in the JSON. Godot has no GC, so a
 * Kotlin wrapper that holds an engine reference must give it back itself (issue #114). The rule is:
 * **a live wrapper owns exactly one engine reference and gives it back when it is collected.**
 * `RefCounted` alone (the anchor of the refcounted branch, see [configureConstructor]) gets one extra
 * property for this: `kogotReleaseCleaner: kotlin.native.ref.Cleaner?`, set by
 * `io.github.kingg22.godot.internal.binding.attachRefCountedRelease` (or `adoptConstructedReference` for
 * constructors). A method or property getter returning a `Ref<T>` transfers one owned reference, wrapped with
 * `adoptReturnedReference(...)` (see [Context.isRefCounted] and `buildReturnRead`). A wrapper built by `castTo`
 * (a borrowed pointer) takes its own reference in `io.github.kingg22.godot.internal.binding.materialize`.
 *
 * The cleaner's block never touches the engine directly from the finalizer thread — that was tried once
 * and reproducibly crashed ("The caller thread can't call the function `propagate_notification()`...")
 * because Godot's engine calls are not generally safe off the main thread. Instead it only builds a
 * `Callable` around the release and calls `Callable.callDeferred()`, which pushes onto Godot's
 * `MessageQueue` — documented and empirically confirmed thread-safe to call from any thread — and the
 * actual `unreference()`/`object_destroy()` then runs on the main thread at the next idle frame.
 */
class EngineClassImplGen {
    private lateinit var implPackageRegistry: ImplementationPackageRegistry

    fun initialize(implRegistry: ImplementationPackageRegistry) {
        implPackageRegistry = implRegistry
    }

    // ── Public entry point ────────────────────────────────────────────────────

    /**
     * Configures the constructors (and, on the root, the native pointer) on [classBuilder],
     * and fills [companionBuilder] if the class is a singleton.
     *
     * Must be called after
     * [io.github.kingg22.godot.codegen.impl.extensionapi.knative.generators.NativeEngineClassGenerator.buildBaseClass]
     * has already set the class modifiers and superclass type.
     *
     * @param cls             The resolved engine class being generated.
     * @param classBuilder    The class [TypeSpec.Builder] to configure.
     * @param className       The [ClassName] of the class under generation.
     * @param companionBuilder The companion object builder, populated only for singletons.
     */
    context(ctx: Context)
    fun configureConstructor(
        cls: ResolvedEngineClass,
        classBuilder: TypeSpec.Builder,
        companionBuilder: TypeSpec.Builder,
        className: ClassName,
    ) {
        val isRoot = cls.raw.inherits == null
        when {
            cls.isSingleton -> configureSingleton(cls, classBuilder, className, companionBuilder)
            isRoot -> configureRoot(classBuilder)
            else -> configureDerived(classBuilder)
        }

        // Anchor of the refcounted branch — every RefCounted subclass inherits this, same pattern as
        // the native pointer being declared once on the root. See the "RefCounted" section above.
        if (cls.name == "RefCounted") {
            classBuilder.addProperty(
                PropertySpec
                    .builder("kogotReleaseCleaner", KOTLIN_NATIVE_CLEANER.copy(nullable = true))
                    .addAnnotation(implPackageRegistry.classNameForOrDefault("InternalBinding"))
                    .mutable(true)
                    .initializer("null")
                    .build(),
            )
        }

        if (!cls.isSingleton || isRoot) {
            classBuilder.addFunction(publicConstructor(cls, className))
        }
    }

    /**
     * `public constructor()`: nothing to do when the root claimed a pointer (a wrapper or a `@Godot` instance),
     * otherwise builds the object with `classdb_construct_object3` (issue #214), with no `Variant` in between.
     */
    context(ctx: Context)
    private fun publicConstructor(cls: ResolvedEngineClass, className: ClassName): FunSpec {
        val constructor = FunSpec
            .constructorBuilder()
            .apply { if (!cls.raw.isInstantiable && cls.raw.inherits != null) addModifiers(KModifier.INTERNAL) }
            .callThisConstructor(CodeBlock.of("%T", CONSTRUCTOR_CHAIN))
            .beginControlFlow("if (%N(%S, %T::class))", CREATE_NATIVE_OBJECT, cls.shortName, className)
        // A RefCounted comes back with a refcount of 1 that the caller owns: the wrapper adopts it.
        if (ctx.isRefCounted(cls.name)) constructor.addStatement("%M(this)", ADOPT_CONSTRUCTED_REFERENCE)
        // `this` is the one wrapper of the object it just created (issue #206), then the construction is completed
        // like `ClassDB.instantiate` does: NOTIFICATION_POSTINITIALIZE, which the interface leaves to the caller of
        // `classdb_construct_object3`.
        return constructor
            .addStatement("%M(this)", FINISH_CONSTRUCTION)
            .endControlFlow()
            .build()
    }

    // ── Singleton ─────────────────────────────────────────────────────────────

    /**
     * Singletons use a private constructor and expose a single lazy `instance`.
     *
     * The pointer is obtained via `GlobalBinding.getSingletonRaw` — this retrieves an
     * **already-existing** Godot singleton object, it does not create anything new.
     *
     * Generated output for e.g. `Engine`:
     * ```kotlin
     * private constructor(chain: ConstructorChain) : super(chain)
     *
     * // inside companion object (filled via companionBuilder):
     * val instance: Engine by lazy(PUBLICATION) {
     *     StringName("Engine").use { sn ->
     *         val nativePtr = GlobalBinding.getSingletonRaw(sn.rawPtr) ?: error("...")
     *         ConstructionContext.wrapping(nativePtr, Engine::class) { Engine(ConstructorChain) }
     *     }
     * }
     * ```
     */
    context(_: Context)
    private fun configureSingleton(
        cls: ResolvedEngineClass,
        classBuilder: TypeSpec.Builder,
        className: ClassName,
        companionBuilder: TypeSpec.Builder,
    ) {
        // Special case: EditorInterface is a singleton that is retrieved in Editor
        val extensible = cls.isSingletonExtensible || cls.name == "EditorInterface"
        chainConstructor(classBuilder, if (extensible) KModifier.INTERNAL else KModifier.PRIVATE)
        classBuilder.addSuperclassConstructorParameter("%N", CHAIN_PARAMETER)
        companionBuilder.addProperty(buildSingletonInstanceProp(cls, className))
    }

    context(context: Context)
    private fun buildSingletonInstanceProp(cls: ResolvedEngineClass, className: ClassName): PropertySpec {
        val stringNameClass = context.classNameForOrDefault("StringName")
        val globalBinding = implPackageRegistry.classNameForOrDefault("GlobalBinding")

        return PropertySpec
            .builder("instance", className)
            .delegate(
                buildLazyBlock {
                    beginControlFlow("%T(%S).use { sn ->", stringNameClass, cls.name)
                    addStatement("val nativePtr = %T.getSingletonRaw(sn.rawPtr)", globalBinding)
                    withIndent {
                        addStatement("?: error(%S)", "Singleton '${cls.name}' not found in Godot")
                    }
                    addStatement(
                        "%T.wrapping(nativePtr, %T::class) { %T(%T) }",
                        CONSTRUCTION_CONTEXT,
                        className,
                        className,
                        CONSTRUCTOR_CHAIN,
                    )
                    endControlFlow()
                },
            )
            .build()
    }

    // ── Root (no inherits) ────────────────────────────────────────────────────

    /**
     * Root engine class — no Godot parent (currently only `Object`). Owns the native pointer.
     *
     * Generated output:
     * ```kotlin
     * internal constructor(chain: ConstructorChain)
     *
     * private var kogotNativePointer: COpaquePointer? = ConstructionContext.claim(this::class)
     * override val rawPtr: COpaquePointer get() = checkNotNull(kogotNativePointer) { ... }
     * internal fun kogotCreateNativeObject(godotName: String, type: KClass<*>): Boolean
     * ```
     */
    context(ctx: Context)
    private fun configureRoot(classBuilder: TypeSpec.Builder) {
        chainConstructor(classBuilder, KModifier.INTERNAL)
        classBuilder
            .addSuperinterface(ctx.classNameForOrDefault("GodotNative"))
            // Must stay the first initializer of the hierarchy: everything after it may call the engine.
            .addProperty(
                PropertySpec
                    .builder(NATIVE_POINTER, COPAQUE_POINTER.copy(nullable = true), KModifier.PRIVATE)
                    .mutable(true)
                    .initializer("%T.claim(this::class)", CONSTRUCTION_CONTEXT)
                    .build(),
            )
            .addProperty(
                PropertySpec
                    .builder("rawPtr", COPAQUE_POINTER, KModifier.OVERRIDE)
                    .addAnnotation(INTERNAL_BINDING)
                    .getter(
                        FunSpec
                            .getterBuilder()
                            .addStatement(
                                "return checkNotNull(%N) { %S }",
                                NATIVE_POINTER,
                                "This Godot object has no native object yet",
                            )
                            .build(),
                    )
                    .build(),
            )
            .addFunction(createNativeObjectFunction())
    }

    /**
     * Returns `true` when it created the object. A `@Godot` class built from Kotlin is refused: creating only the
     * engine object would give a plain `Node` that Godot does not know as that class.
     */
    private fun createNativeObjectFunction(): FunSpec = FunSpec
        .builder(CREATE_NATIVE_OBJECT)
        .addModifiers(KModifier.INTERNAL)
        .addParameter("godotName", STRING)
        .addParameter("type", ClassName("kotlin.reflect", "KClass").parameterizedBy(STAR))
        .returns(Boolean::class)
        .addStatement("if (%N != null) return false", NATIVE_POINTER)
        // A registered @Godot class builds its engine base here too; anything else is refused before creating it.
        .addStatement("val attach = if (this::class == type) null else %T.attacherOf(this::class)", KOTLIN_CLASSES)
        .addStatement("%N = %M(godotName)", NATIVE_POINTER, CONSTRUCT_ENGINE_OBJECT)
        .addStatement("if (attach == null) return true")
        // The attacher completes the registered instance: the engine class steps must not run on it.
        .addStatement("attach(this)")
        .addStatement("return false")
        .build()

    // ── Derived (has inherits) ────────────────────────────────────────────────

    /**
     * Derived engine class: the chaining constructor forwards to the superclass.
     *
     * Generated output for `Node`:
     * ```kotlin
     * internal constructor(chain: ConstructorChain) : super(chain)
     * ```
     */
    private fun configureDerived(classBuilder: TypeSpec.Builder) {
        chainConstructor(classBuilder, KModifier.INTERNAL)
        classBuilder.addSuperclassConstructorParameter("%N", CHAIN_PARAMETER)
    }

    // ── Shared helpers ────────────────────────────────────────────────────────

    private fun chainConstructor(classBuilder: TypeSpec.Builder, visibility: KModifier) {
        classBuilder.primaryConstructor(
            FunSpec
                .constructorBuilder()
                .addModifiers(visibility)
                .addParameter(ParameterSpec.builder(CHAIN_PARAMETER, CONSTRUCTOR_CHAIN).build())
                .build(),
        )
    }

    private companion object {
        const val CHAIN_PARAMETER = "chain"
        const val NATIVE_POINTER = "kogotNativePointer"
        const val CREATE_NATIVE_OBJECT = "kogotCreateNativeObject"
    }
}
