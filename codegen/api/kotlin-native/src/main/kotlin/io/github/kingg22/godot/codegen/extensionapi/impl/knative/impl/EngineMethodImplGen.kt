package io.github.kingg22.godot.codegen.extensionapi.impl.knative.impl

import com.squareup.kotlinpoet.BOOLEAN
import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.CodeBlock
import com.squareup.kotlinpoet.DOUBLE
import com.squareup.kotlinpoet.FLOAT
import com.squareup.kotlinpoet.KModifier
import com.squareup.kotlinpoet.LONG
import com.squareup.kotlinpoet.ParameterizedTypeName
import com.squareup.kotlinpoet.PropertySpec
import com.squareup.kotlinpoet.TypeName
import com.squareup.kotlinpoet.U_LONG
import com.squareup.kotlinpoet.buildCodeBlock
import com.squareup.kotlinpoet.withIndent
import io.github.kingg22.godot.codegen.extensionapi.Context
import io.github.kingg22.godot.codegen.extensionapi.TypeResolver
import io.github.kingg22.godot.codegen.extensionapi.impl.knative.generators.NULLABLE_RETURNS
import io.github.kingg22.godot.codegen.impl.buildLazyBlock
import io.github.kingg22.godot.codegen.impl.ofStatement
import io.github.kingg22.godot.codegen.impl.safeIdentifier
import io.github.kingg22.godot.codegen.models.extensionapi.EngineClass
import io.github.kingg22.godot.codegen.models.extensionapi.MethodArg
import io.github.kingg22.godot.codegen.models.extensionapi.domain.ResolvedEngineClass
import io.github.kingg22.godot.codegen.types.COPAQUE_POINTER
import io.github.kingg22.godot.codegen.types.C_POINTER
import io.github.kingg22.godot.codegen.types.K_TODO
import io.github.kingg22.godot.codegen.types.cinteropCPointed
import io.github.kingg22.godot.codegen.types.cinteropPointerToLong
import io.github.kingg22.godot.codegen.types.cinteropPtr
import io.github.kingg22.godot.codegen.types.cinteropToCPointer
import io.github.kingg22.godot.codegen.types.cinteropValue
import io.github.kingg22.godot.codegen.types.isNativePointer
import io.github.kingg22.godot.codegen.types.memScoped
import io.github.kingg22.godot.codegen.utils.logger
import io.github.kingg22.godot.codegen.utils.warning

/**
 * Generates lazy-loaded method bind properties and ptrcall bodies for engine class methods/properties.
 *
 * ## Calling convention
 *
 * Engine methods use `GDExtensionMethodBindPtr` retrieved via
 * `ClassDBBinding.getMethodBindRaw(className, methodName, hash)`.
 * Invocation: `kogot_ptrcall_r<n>` / `kogot_ptrcall_v<n>` of the `ffi` module, see `kogot_ptrcall.h`.
 *
 * ## Type resolution
 *
 * Always delegate to [typeResolver] — it carries full meta-aware logic. Never dispatch on
 * raw type strings for CVar selection; use [primitiveKotlinToCVar] on the resolved [TypeName].
 *
 * Examples:
 * - `type=int, meta=uint64` → resolver returns `ULong` → `ULongVar` (no `.toLong()`)
 * - `type=int, meta=int32`  → resolver returns `Int`   → `IntVar`
 * - `type=float` (no meta)  → resolver returns `Double`→ `DoubleVar`
 * - `type=float, meta=float`→ resolver returns `Float` → `FloatVar`
 *
 * ## Vararg methods
 *
 * Fixed args are collected together with the trailing `vararg args: Variant` into a single
 * list, mapped to `.rawPtr`, and passed via `methodBindCall` (varcall path), because
 * ptrcall is only safe for statically-known arg counts.
 *
 * ## Enum return values
 *
 * When the resolved return type is an enum, `the read emits `TheEnum.fromValue(retSlot)`.
 *
 * ## Abstract / non-instantiable return types
 *
 * Cannot do `AbstractClass(ptr)` — emits `TODO()`. Follow-up: Godot runtime-type cast helper.
 *
 * ## Nullable vs non-null engine class return
 *
 * The slot may hold a null pointer: for non-null declared returns we emit
 * `requireNotNull(retSlot.toCPointer<CPointed>()) { "…" }`.
 */
class EngineMethodImplGen(private val typeResolver: TypeResolver) {
    private val logger = logger()
    private lateinit var implPackageRegistry: ImplementationPackageRegistry

    fun initialize(implRegistry: ImplementationPackageRegistry) {
        implPackageRegistry = implRegistry
    }

    // ── Top-level lazy fptr properties ────────────────────────────────────────

    /**
     * One top-level `private val` lazy property per engine method that has a method bind.
     *
     * Virtual methods without a hash have no bind on the Godot side and are skipped.
     */
    context(ctx: Context)
    fun buildTopLevelFptrProperties(cls: ResolvedEngineClass): List<PropertySpec> {
        val classDBBinding = implPackageRegistry.classNameForOrDefault("ClassDBBinding")
        val stringNameClass = ctx.classNameForOrDefault("StringName")
        return cls.raw.methods.mapNotNull { buildMethodBindProperty(it, cls.name, classDBBinding, stringNameClass) }
    }

    private fun buildMethodBindProperty(
        method: EngineClass.ClassMethod,
        className: String,
        classDBBinding: ClassName,
        stringNameClass: ClassName,
    ): PropertySpec? {
        if (method.isVirtual) return null
        val bindType = implPackageRegistry.classNameForOrDefault("GDExtensionMethodBindPtr")
        val body = buildLazyBlock {
            beginControlFlow("%T(%S).use { cn ->", stringNameClass, className)
                .beginControlFlow("%T(%S).use { mn ->", stringNameClass, method.name)
                .addStatement(
                    "%T.getMethodBindRaw(cn.rawPtr, mn.rawPtr, %LL)",
                    classDBBinding,
                    method.hash,
                )
                .withIndent {
                    addStatement(
                        "?: error(\"Missing method bind '%L', hash: %L\")",
                        "$className.${method.name}",
                        method.hash,
                    )
                }
                .endControlFlow()
            endControlFlow()
        }
        return PropertySpec
            .builder(methodBindName(className, method), bindType, KModifier.PRIVATE)
            .delegate(body)
            .build()
    }

    // ── Method bodies ─────────────────────────────────────────────────────────

    /**
     * The body of [method]. [arguments] are the names the body reads the arguments under: [method]'s own, or with a
     * defaulted argument renamed to the local that holds its real value (see `NativeMethodGenerator`, #232).
     */
    context(_: Context)
    fun buildMethodBody(
        method: EngineClass.ClassMethod,
        className: String,
        arguments: List<MethodArg> = method.arguments,
    ): CodeBlock {
        if (method.isVirtual) {
            val rv = method.returnValue
            val returnType = rv?.type ?: rv?.meta
            val hasReturn = returnType != null && returnType != "void"
            return if (hasReturn) {
                CodeBlock.of(
                    "%M(%P)",
                    K_TODO,
                    $$"Virtual method '$${method.name}' of '$$className' requires override in ${this::class.simpleName}",
                )
            } else {
                CodeBlock.of("")
            }
        }
        if (method.isVararg) {
            return buildVarargBody(method, className, arguments)
        }
        return buildPtrcallBody(method, className, arguments = arguments)
    }

    // ── Property bodies ───────────────────────────────────────────────────────

    context(_: Context)
    fun buildPropertyGetterBody(getter: EngineClass.ClassMethod, cls: ResolvedEngineClass): CodeBlock {
        if (getter.isVirtual) logger.warning { "Found virtual getter: $getter in $cls" }
        return buildPtrcallBody(getter, cls.name)
    }

    context(_: Context)
    fun buildPropertySetterBody(setter: EngineClass.ClassMethod, cls: ResolvedEngineClass): CodeBlock {
        if (setter.isVirtual) logger.warning { "Found virtual setter: $setter in $cls" }
        return buildPtrcallBody(setter, cls.name, true)
    }

    // ── ptrcall body ───────────────────────────────────────────────

    /**
     * A ptrcall goes through a `kogot_ptrcall_*` C function, which keeps the argument and return slots on the C stack:
     * the generated method allocates nothing, unless the return type needs memory of its own.
     */
    context(ctx: Context)
    private fun buildPtrcallBody(
        method: EngineClass.ClassMethod,
        className: String,
        setterMode: Boolean = false,
        arguments: List<MethodArg> = method.arguments,
    ): CodeBlock {
        val rv = method.returnValue
        val returnType = rv?.type?.takeIf { it != "void" }
        val resolvedReturn = returnType?.let { typeResolver.resolve(rv) }
            ?.let { if ("$className.${method.name}" in NULLABLE_RETURNS) it.copy(nullable = true) else it }

        val kind = when {
            returnType == null || resolvedReturn == null -> ReturnKind.VOID

            // Only the single precision value builtin fits the slot: with doubles it is a pointer backed class.
            returnType in VALUE_BUILTINS -> if (ctx.isDoublePrecision) ReturnKind.BUFFER else ReturnKind.SLOT

            isBuiltinInstance(returnType, resolvedReturn) -> ReturnKind.INSTANCE

            // No method of the supported API versions does this. Returning one needs a decision on who owns and
            // frees the copy, so fail here instead of handing out memory that is already released.
            ctx.isNativeStructure(returnType) && !resolvedReturn.isNativePointer() ->
                error("$className.${method.name} returns the native structure '$returnType' by value")

            else -> ReturnKind.SLOT
        }
        val slots = arguments.map { argumentSlot(it) }
        val pObject = if (method.isStatic) "null" else "rawPtr"
        val call = buildCodeBlock {
            add("%M(\n", implPackageRegistry.ptrcallFunction(kind == ReturnKind.SLOT, arguments.size))
            withIndent {
                add("%M,\n", implPackageRegistry.memberNameForOrDefault("objectMethodBindPtrcall"))
                add("%N,\n", methodBindName(className, method))
                add("%L,\n", pObject)
                when (kind) {
                    ReturnKind.VOID -> add("null,\n")
                    ReturnKind.INSTANCE -> add("retPtr.rawPtr,\n")
                    ReturnKind.BUFFER -> add("retPtr,\n")
                    ReturnKind.SLOT -> Unit
                }
                if (slots.isNotEmpty()) {
                    // Bit i: argument i is already the address of its value.
                    val mask = slots.foldIndexed(0) { i, acc, slot -> if (slot.isAddress) acc or (1 shl i) else acc }
                    add("%Lu,\n", mask)
                    slots.forEach { add("%L,\n", it.value) }
                }
            }
            add(")")
        }

        return buildCodeBlock {
            if (returnType == null || resolvedReturn == null) {
                add("%L\n", call)
                return@buildCodeBlock
            }
            when (kind) {
                ReturnKind.INSTANCE -> {
                    add(buildReturnAlloc(returnType, implPackageRegistry, resolvedReturn))
                    add("%L\n", call)
                }

                // The value is read out of the buffer before its scope ends.
                ReturnKind.BUFFER -> {
                    add("return ")
                    beginControlFlow("%M", memScoped)
                    add(buildReturnAlloc(returnType, implPackageRegistry, resolvedReturn))
                    add("%L\n", call)
                    addStatement("%T.readFrom(retPtr)", resolvedReturn)
                    endControlFlow()
                    return@buildCodeBlock
                }

                else -> add("val retSlot = %L\n", call)
            }

            add(buildResult(method, className, returnType, resolvedReturn, kind, setterMode))
        }
    }

    /** What follows the call: the value of a getter or method, or the check of a setter's result. */
    context(ctx: Context)
    private fun buildResult(
        method: EngineClass.ClassMethod,
        className: String,
        returnType: String,
        resolvedReturn: TypeName,
        kind: ReturnKind,
        setterMode: Boolean,
    ): CodeBlock {
        val rawValue = if (kind == ReturnKind.SLOT) slotValue(returnType, resolvedReturn) else null
        fun read(asStatement: Boolean): CodeBlock = when {
            rawValue != null && returnType in VALUE_BUILTINS ->
                CodeBlock.ofStatement(
                    "${if (asStatement) "" else "return "}%T.fromPtrcallSlot(retSlot)",
                    resolvedReturn,
                )

            // The engine writes a bool as one byte of the slot.
            rawValue != null && resolvedReturn == BOOLEAN ->
                CodeBlock.ofStatement("${if (asStatement) "" else "return "}retSlot.toByte() != 0.toByte()")

            else -> buildReturnRead(
                returnType,
                implPackageRegistry,
                resolvedReturn,
                asStatement,
                adoptRefCounted = true,
                rawValue = rawValue ?: CodeBlock.of("retPtr.%M", cinteropValue),
            )
        }

        if (!setterMode) return read(false)

        val contextInfo = "$className.${method.name}"
        return buildCodeBlock {
            when (resolvedReturn) {
                ctx.classNameForOrDefault("Error") -> {
                    addStatement("%M(", implPackageRegistry.memberNameForOrDefault("checkGodotError"))
                    withIndent {
                        addStatement("%S,", contextInfo)
                        add("%L", rawValue ?: CodeBlock.of("retPtr.%M", cinteropValue))
                    }
                    addStatement(")")
                }

                BOOLEAN -> {
                    addStatement("check(")
                    withIndent { add(read(true)) }
                    addStatement(")·{♢%S♢}", "$contextInfo doesn't return true")
                }

                else -> add(read(true))
            }
        }
    }

    /** How `retSlot`, the 8 bytes the engine wrote, reads as the value [buildReturnRead] converts. */
    private fun slotValue(returnType: String, resolvedReturn: TypeName): CodeBlock = when {
        resolvedReturn == FLOAT || resolvedReturn == DOUBLE -> CodeBlock.of("%T.fromBits(retSlot)", DOUBLE)

        resolvedReturn == U_LONG -> CodeBlock.of("retSlot.toULong()")

        returnType.startsWith("enum::") || returnType.startsWith("bitfield::") ||
            primitiveKotlinToCVar(resolvedReturn) != null -> CodeBlock.of("retSlot")

        // Everything left is a pointer: an object, or a raw pointer type.
        resolvedReturn is ParameterizedTypeName && resolvedReturn.rawType == C_POINTER ->
            CodeBlock.of("retSlot.%M<%T>()", cinteropToCPointer, resolvedReturn.typeArguments.single())

        else -> CodeBlock.of("retSlot.%M<%T>()", cinteropToCPointer, cinteropCPointed)
    }

    /** A builtin or container return: the engine assigns into an instance built before the call. */
    context(ctx: Context)
    private fun isBuiltinInstance(returnType: String, resolvedReturn: TypeName): Boolean =
        primitiveKotlinToCVar(resolvedReturn) == null &&
            (
                ctx.isBuiltin(returnType) ||
                    returnType.startsWith("array") ||
                    returnType.startsWith("dictionary") ||
                    returnType.startsWith("typeddictionary") ||
                    returnType.startsWith("typedarray")
                )

    /**
     * [value] is what travels as the `int64_t` of the argument. With [isAddress] it already is the address of the
     * argument's value; otherwise the engine reads it from the slot itself.
     */
    private class Slot(val value: CodeBlock, val isAddress: Boolean = false)

    context(ctx: Context)
    private fun argumentSlot(arg: MethodArg): Slot {
        val name = safeIdentifier(arg.name)
        val kotlinType = typeResolver.resolve(arg)
        val safeCall = if (arg.isNullable) "?" else ""

        return when {
            arg.type in VALUE_BUILTINS && !ctx.isDoublePrecision ->
                Slot(CodeBlock.of("%N.toPtrcallSlot()", name))

            kotlinType == BOOLEAN -> Slot(CodeBlock.of("if·(%N)·1L·else·0L", name))

            kotlinType == FLOAT -> Slot(CodeBlock.of("%N.toDouble().toRawBits()", name))

            kotlinType == DOUBLE -> Slot(CodeBlock.of("%N.toRawBits()", name))

            kotlinType == LONG -> Slot(CodeBlock.of("%N", name))

            primitiveKotlinToCVar(kotlinType) != null -> Slot(CodeBlock.of("%N.toLong()", name))

            kotlinType.isNativePointer() -> Slot(CodeBlock.of("%N.address", name), isAddress = true)

            kotlinType == COPAQUE_POINTER ||
                kotlinType == ctx.classNameForOrDefault("GDExtensionInitializationFunction") ||
                (kotlinType is ParameterizedTypeName && kotlinType.rawType == C_POINTER)
            -> Slot(CodeBlock.of("%N.%M()", name, cinteropPointerToLong), isAddress = true)

            ctx.isNativeStructure(arg.type) ->
                Slot(CodeBlock.of("%N.pointer.address", name), isAddress = true)

            arg.type.startsWith("enum::") || arg.type.startsWith("bitfield::") ->
                Slot(CodeBlock.of("%N.value", name))

            // The slot holds the object pointer, and the engine reads it from there.
            ctx.isEngineClass(arg.type) || ctx.isSingleton(arg.type) ->
                Slot(CodeBlock.of("%N$safeCall.rawPtr.%M()", name, cinteropPointerToLong))

            ctx.isBuiltin(arg.type) ||
                arg.type.startsWith("array") ||
                arg.type.startsWith("dictionary") ||
                arg.type.startsWith("typeddictionary") ||
                arg.type.startsWith("typedarray")
            -> Slot(CodeBlock.of("%N$safeCall.rawPtr.%M()", name, cinteropPointerToLong), isAddress = true)

            else -> error("Invalid arg type, unknown strategy to invoke: '${arg.type}' (resolved: $kotlinType)")
        }
    }

    private enum class ReturnKind {
        VOID,

        /** Fits the 8-byte slot the C function returns. */
        SLOT,

        /** A builtin or container instance the engine assigns into. */
        INSTANCE,

        /** A value builtin that does not fit the slot: written to a temporary buffer and copied out. */
        BUFFER,
    }

    // ── vararg body ───────────────────────────────────────────────

    /**
     * Generates the body for vararg methods using methodBindCall instead of methodBindPtrcallRaw.
     *
     * Vararg methods cannot use ptrcall because the argument count is not known at compile time.
     * Instead, we use methodBindCall which accepts vararg Variant pointers directly.
     *
     * Every fixed argument is wrapped in its own throwaway [io.github.kingg22.godot.api.builtin.Variant]
     * for the call (see [argVariantConstructorExpression]), and so is the `retPtr` return buffer. Each
     * one is bound to a named local and explicitly `.close()`d once it is no longer needed — an inlined
     * `Variant(x).rawPtr` would never release the copy it takes of `x` (e.g. a StringName's interned
     * entry), leaking it for the process lifetime instead of just at the call site.
     *
     * `retPtr` is always closed in a `finally`, including when [io.github.kingg22.godot.internal.binding.checkCallError]
     * throws on a non-OK call error, so it is never leaked on the error path. A method returning `Variant`
     * itself reads out a *copy* of `retPtr` (`buildReturnReadOfVariant`'s `Variant` arm) rather than
     * aliasing `retPtr` directly — aliasing it would hand the caller a handle to a buffer this function
     * closes before returning.
     */
    context(ctx: Context)
    private fun buildVarargBody(
        method: EngineClass.ClassMethod,
        className: String,
        arguments: List<MethodArg> = method.arguments,
    ): CodeBlock {
        val objectBinding = implPackageRegistry.classNameForOrDefault("ObjectBinding")
        val checkCallError = implPackageRegistry.memberNameForOrDefault("checkCallError")
        val propName = methodBindName(className, method)

        val rv = method.returnValue
        val returnType = rv?.meta ?: rv?.type
        val kotlinReturnType = if (rv != null) typeResolver.resolve(rv) else null
        val hasReturn = returnType != null && returnType != "void"

        return buildCodeBlock {
            if (hasReturn) add("return ")

            beginControlFlow("%M", memScoped)

            // Return buffer - always allocate as Variant for vararg calls
            addStatement("val retPtr = %T()", ctx.classNameForOrDefault("Variant"))

            // Materialize a named, closeable local for every fixed argument's Variant wrapper
            val fixedArgLocals = arguments.mapIndexed { index, arg ->
                val localName = "fixedArg${index}Variant"
                addStatement("val %N = %L", localName, argVariantConstructorExpression(arg))
                localName
            }

            // methodBindCall invocation
            addStatement("val error = %T.methodBindCall(", objectBinding)
            withIndent {
                addStatement("%N,", propName)
                addStatement("rawPtr,")
                // Emit fixed arg pointers
                fixedArgLocals.forEach { addStatement("%N.rawPtr,", it) }
                // Emit vararg spread
                if (method.isVararg) {
                    addStatement("*args.map·{·it.rawPtr·}.toTypedArray(),")
                }
                addStatement("rRet = retPtr.rawPtr,")
            }
            addStatement(")")

            fixedArgLocals.forEach { addStatement("%N.close()", it) }

            // retPtr must be closed on every path, including checkCallError throwing on a bad call
            // error, so the read (and the return, when there is one) both happen inside the try.
            beginControlFlow("try")
            addStatement("%M(%S, error)", checkCallError, "${method.name} of $className")

            // Return value handling - use Variant converter methods for vararg return
            if (hasReturn && kotlinReturnType != null) {
                addStatement(
                    "val result = %L",
                    buildReturnReadOfVariant(returnType, kotlinReturnType, setterMode = true),
                )
                addStatement("return result")
            }
            nextControlFlow("finally")
            addStatement("retPtr.close()")
            endControlFlow()

            endControlFlow()
        }
    }

    // ── Naming ────────────────────────────────────────────────────────────────

    fun methodBindName(className: String, method: EngineClass.ClassMethod): String = "method$className" +
        safeIdentifier(method.name).replaceFirstChar(Char::uppercase) + "_Bind"
}
