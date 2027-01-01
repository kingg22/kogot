package io.github.kingg22.godot.codegen.extensionapi.impl.knative.impl

import com.squareup.kotlinpoet.*
import com.squareup.kotlinpoet.ParameterizedTypeName.Companion.parameterizedBy
import io.github.kingg22.godot.codegen.extensionapi.Context
import io.github.kingg22.godot.codegen.extensionapi.TypeResolver
import io.github.kingg22.godot.codegen.impl.ofStatement
import io.github.kingg22.godot.codegen.impl.safeIdentifier
import io.github.kingg22.godot.codegen.models.extensionapi.MethodArg
import io.github.kingg22.godot.codegen.models.extensionapi.domain.ResolvedBuiltinLayout
import io.github.kingg22.godot.codegen.types.*

fun buildLayoutConstants(layout: ResolvedBuiltinLayout): List<PropertySpec> =
    layout.memberOffsets.map { (member, offset) ->
        PropertySpec
            .builder("OFFSET_${member.uppercase()}", INT, KModifier.CONST)
            .initializer("%L", offset)
            .addKdoc(
                "Byte offset of member `%L` for build configuration `%L`.",
                member,
                layout.buildConfiguration.jsonName,
            )
            .build()
    }

/**
 * Maps a member_offsets [meta] to the StructMemory function name and the Kotlin type
 * that corresponds to the physical storage.
 *
 * This mapping is INDEPENDENT of build configuration — meta="float" always means
 * C float (32-bit), never real_t. The build-config-dependent widening (Float→Double
 * in float_64) is handled separately via [storageToPropertyConv].
 */
fun metaToStorageInfo(meta: String, type: String): Pair<String, TypeName>? {
    check(type == "set" || type == "get")
    return when (meta.lowercase()) {
        "float" -> "${type}Float" to FLOAT
        "double" -> "${type}Double" to DOUBLE
        "int32" -> "${type}Int" to INT
        "int64" -> "${type}Long" to LONG
        "uint32" -> "${type}UInt" to U_INT
        "uint64" -> "${type}ULong" to U_LONG
        "int8" -> "${type}Byte" to BYTE
        "uint8" -> "${type}UByte" to U_BYTE
        "int16" -> "${type}Short" to SHORT
        "uint16" -> "${type}UShort" to U_SHORT
        else -> null // compound (Vector2, Vector3, …) — caller falls back to todoGetter
    }
}

/** Widening conversion from physical storage type to API property type. */
fun storageToPropertyConv(storage: TypeName, property: TypeName): String? = when (storage) {
    FLOAT if property == DOUBLE -> ".toDouble()"
    DOUBLE if property == FLOAT -> ".toFloat()"
    INT if property == LONG -> ".toLong()"
    LONG if property == INT -> ".toInt()"
    U_INT if property == U_LONG -> ".toULong()"
    U_LONG if property == U_INT -> ".toUInt()"
    U_INT if property == INT -> ".toInt()"
    U_LONG if property == LONG -> ".toLong()"
    LONG if property == U_INT -> ".toUInt()"
    LONG if property == U_LONG -> ".toULong()"
    else -> null
}

/** Narrowing conversion from API property type to physical storage type (setter path). */
fun propertyToStorageConv(property: TypeName, storage: TypeName) = storageToPropertyConv(property, storage)

/** Maps a Kotlin primitive TypeName to its CVar equivalent for stack allocation, or null for builtin classes. */
fun primitiveKotlinToCVar(type: TypeName): TypeName? = when (type) {
    BOOLEAN -> U_BYTE_VAR
    FLOAT -> FLOAT_VAR
    DOUBLE -> DOUBLE_VAR
    INT -> INT_VAR
    LONG -> LONG_VAR
    BYTE -> BYTE_VAR
    SHORT -> SHORT_VAR
    U_BYTE -> U_BYTE_VAR
    U_SHORT -> U_SHORT_VAR
    U_INT -> U_INT_VAR
    U_LONG -> U_LONG_VAR
    else -> null // builtin class
}

// ── ptrcall encoding ───────────────────────────────────────────────────────
//
// A ptrcall never passes a primitive at its own width: Godot's `PtrToArg<T>::EncodeT` is `double` for `float`, and
// `int64_t` for every integer narrower than 64 bits (`core/variant/method_ptrcall.h`). A narrower slot yields garbage
// floats and lets the engine write past the buffer. These map a Kotlin primitive to what actually crosses.

private val NARROW_INTEGERS = setOf(BYTE, SHORT, INT, U_BYTE, U_SHORT, U_INT)

/** CVar to allocate, or reinterpret an engine pointer as, for a primitive of [type]; null if not a primitive. */
fun ptrcallCVar(type: TypeName): TypeName? = when (type) {
    FLOAT -> DOUBLE_VAR
    in NARROW_INTEGERS -> LONG_VAR
    else -> primitiveKotlinToCVar(type)
}

/** Suffix converting a value of [type] to what its [ptrcallCVar] holds. */
fun ptrcallEncodeSuffix(type: TypeName): String = when (type) {
    FLOAT -> ".toDouble()"
    in NARROW_INTEGERS -> ".toLong()"
    else -> ""
}

/** Suffix converting what a [ptrcallCVar] holds back to [type]. */
fun ptrcallDecodeSuffix(type: TypeName): String = when (type) {
    FLOAT, BYTE, SHORT, INT, U_BYTE, U_SHORT, U_INT -> ".to${(type as ClassName).simpleName}()"
    else -> ""
}

// ── Shared duplication helpers for method/function generators ───────────────

/**
 * Allocates a CVar stack variable for a method/function argument.
 * Works for engine methods (typeResolver-based), builtin methods (string-based),
 * and utility functions (primitive-only).
 *
 * When typeResolver is null, uses string-based dispatch:
 * - Godot primitives (float/double/int/bool) → alloc
 * - enum/bitfield → alloc LongVar
 * - engine class / singleton → alloc COpaquePointerVar
 * - builtin classes → no alloc (rawPtr passed directly)
 */
context(ctx: Context)
fun buildArgAlloc(
    arg: MethodArg,
    implPackageRegistry: ImplementationPackageRegistry,
    typeResolver: TypeResolver,
): CodeBlock {
    val name = safeIdentifier(arg.name)
    val varName = "${name}Var"

    val kotlinType = typeResolver.resolve(arg)
    val cVarType = ptrcallCVar(kotlinType)
    return buildCodeBlock {
        when {
            arg.type in VALUE_BUILTINS -> {
                addStatement("val %N = %L", varName, valueBuiltinBuffer(arg.type))
                addStatement("%N.writeTo(%N)", name, varName)
            }

            kotlinType == BOOLEAN -> addStatement(
                "val %N = %M(%N)",
                varName,
                implPackageRegistry.memberNameForOrDefault("allocGdBool"),
                name,
            )

            cVarType != null -> {
                addStatement("val %N = %M<%T>()", varName, cinteropAlloc, cVarType)
                addStatement("%N.%M = %N%L", varName, cinteropValue, name, ptrcallEncodeSuffix(kotlinType))
            }

            arg.type.startsWith("enum::") || arg.type.startsWith("bitfield::") -> {
                addStatement("val %N = %M<%T>()", varName, cinteropAlloc, LONG_VAR)
                addStatement("%N.%M = %N.value", varName, cinteropValue, name)
            }

            ctx.isEngineClass(arg.type) || ctx.isSingleton(arg.type) -> {
                addStatement("val %N = %M<%T>()", varName, cinteropAlloc, C_OPAQUE_POINTER_VAR)
                addStatement(
                    "%N.%M = %N${if (arg.isNullable) "?" else ""}.rawPtr",
                    varName,
                    cinteropValue,
                    name,
                )
            }
        }
    }
}

/**
 * Produces the pointer expression for an argument passed to a FFI invoke call.
 * Must be called AFTER [buildArgAlloc] — consumes the same type decisions.
 */
context(ctx: Context)
fun argPointerExpression(
    arg: MethodArg,
    implPackageRegistry: ImplementationPackageRegistry,
    typeResolver: TypeResolver,
): CodeBlock {
    val _ = implPackageRegistry
    val name = safeIdentifier(arg.name)
    val varName = "${name}Var"

    val kotlinType = typeResolver.resolve(arg)
    val cVarType = primitiveKotlinToCVar(kotlinType)

    return when {
        arg.type in VALUE_BUILTINS -> CodeBlock.ofStatement("%N,", varName)

        kotlinType == BOOLEAN -> CodeBlock.ofStatement("%L,", varName)

        kotlinType == COPAQUE_POINTER ||
            kotlinType == ctx.classNameForOrDefault("GDExtensionInitializationFunction") ||
            (kotlinType is ParameterizedTypeName && kotlinType.rawType == C_POINTER)
        -> CodeBlock.ofStatement("%N,", name)

        cVarType != null -> CodeBlock.ofStatement("%N.%M,", varName, cinteropPtr)

        ctx.isNativeStructure(arg.type) -> error("Unsupported native structure by value: $arg")

        arg.type.startsWith("enum::") || arg.type.startsWith("bitfield::") ->
            CodeBlock.ofStatement("%N.%M,", varName, cinteropPtr)

        ctx.isEngineClass(arg.type) || ctx.isSingleton(arg.type) ->
            CodeBlock.ofStatement("%N.%M,", varName, cinteropPtr)

        ctx.isBuiltin(arg.type) ||
            arg.type.startsWith("array") ||
            arg.type.startsWith("dictionary") ||
            arg.type.startsWith("typeddictionary") ||
            arg.type.startsWith("typedarray")
        -> CodeBlock.ofStatement("%N${if (arg.isNullable) "?" else ""}.rawPtr,", name)

        else -> error("Invalid arg type, unknown strategy to invoke: '${arg.type}' (resolved: $kotlinType)")
    }
}

/**
 * Produces the **Variant constructor** expression (bare, no `.rawPtr`/trailing comma) for a fixed
 * argument to a vararg method call.
 *
 * The caller is responsible for binding this to a local `val` and calling `.close()` on it once the
 * `methodBindCall` has run: this [Variant] takes its own copy of the wrapped value (e.g. a
 * [io.github.kingg22.godot.api.builtin.StringName]'s interned entry), and leaving it unclosed leaks
 * that copy for the process lifetime — never inline `Variant(x).rawPtr` directly in a call argument
 * list.
 *
 * @throws IllegalStateException if the argument is an native structure
 */
context(ctx: Context)
fun argVariantConstructorExpression(arg: MethodArg): CodeBlock {
    val name = safeIdentifier(arg.name)
    val variantClass = ctx.classNameForOrDefault("Variant")

    return when {
        arg.type.startsWith("enum::") || arg.type.startsWith("bitfield::") ->
            CodeBlock.of("%T(%N.value)", variantClass, name)

        ctx.isNativeStructure(arg.meta ?: arg.type) -> error("Unsupported native structure as Variant arg: $arg")

        else -> CodeBlock.of("%T(%N)", variantClass, name)
    }
}

/**
 * Allocates the return buffer for a method/function invocation.
 * Works for engine methods (typeResolver-based), builtin methods (string-based),
 * and utility functions (primitive-only).
 *
 * When typeResolver is null, uses string-based dispatch:
 * - Godot primitives → alloc CVar
 * - enum/bitfield → alloc LongVar
 * - engine class → alloc COpaquePointerVar
 * - builtin classes → construct directly
 */
context(ctx: Context)
fun buildReturnAlloc(
    returnType: String,
    implPackageRegistry: ImplementationPackageRegistry,
    kotlinType: TypeName,
): CodeBlock {
    val cVarType = ptrcallCVar(kotlinType)

    return buildCodeBlock {
        when {
            returnType in VALUE_BUILTINS -> addStatement("val retPtr = %L", valueBuiltinBuffer(returnType))

            kotlinType == BOOLEAN -> addStatement(
                "val retPtr = %M()",
                implPackageRegistry.memberNameForOrDefault("allocGdBool"),
            )

            cVarType != null -> addStatement("val retPtr = %M<%T>()", cinteropAlloc, cVarType)

            ctx.isNativeStructure(returnType) -> error("Unsupported native structure return by value: $returnType")

            returnType.startsWith("enum::") || returnType.startsWith("bitfield::") ->
                addStatement("val retPtr = %M<%T>()", cinteropAlloc, LONG_VAR)

            // Builtin value types (Vector2i, Vector2, Color, Transform2D, ...) are structs: ptrcall
            // writes the raw struct bytes directly into the destination, so the destination must be
            // the type's own correctly-sized/aligned native storage, not a pointer-sized slot. The
            // wrapper's no-arg constructor already allocates that storage (see e.g. generated
            // Vector2i(rawPtr = null) -> nativeHeap.alloc(size, align)); mirrors buildOperatorBody.
            ctx.isBuiltin(returnType) -> addStatement("val retPtr = %T()", kotlinType)

            // Array/Dictionary/TypedArray/TypedDictionary are Variant-compatible builtins too, just
            // spelled with lowercase/compound type strings ("array", "typedarray::Node", ...) that
            // never satisfy ctx.isBuiltin's exact-name check. Godot's ptrcall performs a real
            // assignment into the destination (releasing/retaining the internal refcounted pointer),
            // not a raw pointer write — the destination must be an already-constructed, valid empty
            // container. Same fix pattern as the scalar builtins above.
            // A typed return is built over an untyped buffer: the engine's assignment replaces it with its own
            // typed array, which `checkedFromEngine` verifies after the call (see buildReturnRead).
            (returnType.startsWith("typedarray") || returnType.startsWith("typeddictionary")) &&
                kotlinType is ParameterizedTypeName -> {
                val codecs = kotlinType.typeArguments
                    .map { CodeBlock.of("%T.of<%T>()", ctx.classNameForOrDefault("ElementCodec"), it) }
                    .joinToCode()
                addStatement("val retPtr = %T(%L)", kotlinType, codecs)
            }

            returnType.startsWith("array") ||
                returnType.startsWith("dictionary") ||
                returnType.startsWith("typeddictionary") ||
                returnType.startsWith("typedarray") ->
                addStatement("val retPtr = %T()", kotlinType)

            kotlinType == COPAQUE_POINTER || ctx.isEngineClass(returnType) ->
                addStatement("val retPtr = %M<%T>()", cinteropAlloc, C_OPAQUE_POINTER_VAR)

            kotlinType is ParameterizedTypeName && kotlinType.rawType == C_POINTER -> addStatement(
                "val retPtr = %M<%T>()",
                cinteropAlloc,
                C_POINTER_VAR.parameterizedBy(kotlinType.typeArguments),
            )

            else -> error("Invalid return type, unknown strategy: '$returnType' (resolved: $kotlinType)")
        }
    }
}

/**
 * Reads the return value from the allocated return buffer after a FFI invoke call.
 * Must be called AFTER [buildReturnAlloc] — consumes the same type decisions.
 *
 * With [adoptRefCounted], a return type that is `RefCounted` or a descendant is wrapped in
 * `adoptReturnedReference(...)`: the ptrcall returned a `Ref<T>`, which transfers one owned engine
 * reference to the caller, and that call is what makes the Kotlin wrapper own it and give it back when it
 * is collected (issue #114). Only valid where the buffer holds a fresh ptrcall return — the engine-class
 * methods and property getters — never for a pointer that was merely read out of somewhere.
 */
context(ctx: Context)
fun buildReturnRead(
    returnType: String,
    implPackageRegistry: ImplementationPackageRegistry,
    kotlinType: TypeName,
    setterMode: Boolean = false,
    adoptRefCounted: Boolean = false,
    rawValue: CodeBlock = CodeBlock.of("retPtr.%M", cinteropValue),
): CodeBlock {
    val cVarType = primitiveKotlinToCVar(kotlinType)
    val preAppendReturn = if (setterMode) "" else "return "

    return when {
        returnType in VALUE_BUILTINS -> CodeBlock.ofStatement("$preAppendReturn%T.readFrom(retPtr)", kotlinType)

        kotlinType == BOOLEAN -> CodeBlock.ofStatement(
            "${preAppendReturn}retPtr.%M()",
            implPackageRegistry.memberNameForOrDefault("readGdBool"),
        )

        cVarType != null -> CodeBlock.ofStatement(
            "$preAppendReturn%L%L",
            rawValue,
            ptrcallDecodeSuffix(kotlinType),
        )

        kotlinType == COPAQUE_POINTER ||
            (kotlinType is ParameterizedTypeName && kotlinType.rawType == C_POINTER) -> {
            CodeBlock
                .builder()
                .addStatement("$preAppendReturn%M(%L) {", K_REQUIRE_NOT_NULL, rawValue)
                .indent()
                .addStatement(
                    "%S",
                    "${returnType.removePrefix("const ").removeSuffix("*").trim()} pointer value was null",
                )
                .endControlFlow()
                .build()
        }

        returnType.startsWith("enum::") -> {
            CodeBlock.ofStatement("$preAppendReturn%T.fromValue(%L)", kotlinType, rawValue)
        }

        returnType.startsWith("bitfield::") ->
            CodeBlock.ofStatement("$preAppendReturn%T(%L)", kotlinType, rawValue)

        // retPtr is already the constructed builtin instance (see buildReturnAlloc) — ptrcall wrote
        // straight into its own native storage, so there's no pointer to dereference or null-check.
        ctx.isBuiltin(returnType) -> CodeBlock.ofStatement("${preAppendReturn}retPtr")

        // retPtr is already the constructed container instance (see buildReturnAlloc) — ptrcall
        // assigned straight into it, so there's no pointer to dereference or null-check either.
        // A typed array/dictionary the engine returned is checked against the type the API declares.
        returnType.startsWith("typeddictionary") || returnType.startsWith("typedarray") ->
            CodeBlock.ofStatement(
                "${preAppendReturn}retPtr.%M()",
                implPackageRegistry.memberNameForOrDefault("checkedFromEngine", isExtension = true),
            )

        returnType.startsWith("array") ||
            returnType.startsWith("dictionary") -> CodeBlock.ofStatement("${preAppendReturn}retPtr")

        // The declared class is only a lower bound: the object may be a subclass, and the one canonical wrapper
        // of its most derived known class is what the identity slot holds (issue #206). A `Ref<T>` return hands
        // over one owned engine reference, which the wrapper keeps (or gives back if it already owns one).
        ctx.isEngineClass(returnType) -> {
            val adopt = adoptRefCounted && ctx.isRefCounted(returnType)
            val resolve = implPackageRegistry.memberNameForOrDefault(if (adopt) "adoptedWrapperOf" else "wrapperOf")
            if (kotlinType.isNullable) {
                return CodeBlock.ofStatement(
                    "$preAppendReturn%L?.let·{·%M(it)·as·%T·}",
                    rawValue,
                    resolve,
                    kotlinType.copy(nullable = false),
                )
            }
            CodeBlock
                .builder()
                .addStatement("$preAppendReturn%M(", resolve)
                .indent()
                .addStatement("%M(%L) {", K_REQUIRE_NOT_NULL, rawValue)
                .withIndent { addStatement("%S", "$returnType pointer value was null") }
                .withIndent { endControlFlow() }
                .apply {
                    // wrapperOf already returns a GodotObject: casting to the same type is a warning.
                    if (returnType == "Object") addStatement(")") else addStatement(") as %T", kotlinType)
                }
                .build()
        }

        else -> CodeBlock.ofStatement("${preAppendReturn}retPtr")
    }
}

/**
 * generates Variant converter calls (`toInt(), toBool()`, etc.)
 * instead of CVar value access. Use this when the return buffer is a Variant
 * object returned from methodBindCall.
 *
 * The `Variant`-typed return case reads out a *copy* of `retPtr` (via the `Variant(COpaquePointer)`
 * copy constructor) rather than the bare `retPtr` identifier: callers of this function (see
 * `buildVarargBody`) close `retPtr` once the read is done, so returning `retPtr` itself would hand the
 * caller a handle to an already-closed buffer.
 *
 * When [setterMode] is `true` this returns a **bare expression** (`CodeBlock.of`, no `return` prefix,
 * no statement markers) meant to be embedded into a larger statement via `%L` — e.g.
 * `addStatement("val result = %L", buildReturnReadOfVariant(..., setterMode = true))`. Passing the
 * default (`false`) instead produces a self-contained `return <expr>` statement
 * (`CodeBlock.ofStatement`) meant to be spliced in directly with `add(...)`; nesting that form inside
 * another `addStatement` call fails at generation time ("current statement is closed") because both
 * would open their own `«`/`»` markers.
 */
context(ctx: Context)
fun buildReturnReadOfVariant(returnType: String, kotlinType: TypeName, setterMode: Boolean = false): CodeBlock {
    fun emit(format: String, vararg args: Any?): CodeBlock =
        if (setterMode) CodeBlock.of(format, *args) else CodeBlock.ofStatement("return $format", *args)

    // Variant return path - use Variant converter methods
    return when {
        kotlinType == BOOLEAN -> emit("retPtr.toBool()")

        kotlinType == INT -> emit("retPtr.toInt().toInt()")

        kotlinType == LONG -> emit("retPtr.toInt()")

        kotlinType == DOUBLE -> emit("retPtr.toFloat()")

        kotlinType == FLOAT -> emit("retPtr.toFloat().toFloat()")

        kotlinType == STRING -> emit("retPtr.toString().toKString()")

        returnType.startsWith("enum::") -> {
            emit("%T.fromValue(retPtr.toInt())", kotlinType)
        }

        returnType.startsWith("bitfield::") -> emit("%T(retPtr.toLont())", kotlinType)

        kotlinType == ctx.classNameForOrDefault("Variant") -> emit("%T(retPtr.rawPtr)", kotlinType)

        ctx.isBuiltin(returnType) -> {
            val converterName = "to${returnType.removePrefix("builtin::").replaceFirstChar(Char::uppercase)}"
            emit("%T(retPtr.$converterName())", kotlinType)
        }

        else -> emit("retPtr.getValue<%T>()", kotlinType)
    }
}

/**
 * Holds the return argument expression for FFI invoke calls, with explicit flag
 * to determine how to emit in the invoke call.
 *
 * ## Usage in invoke call
 *
 * BuiltinMethodImplGen uses a special pattern where for CVar types and engine/builtin
 * types, the invoke call needs `retPtr.%M` (the pointer itself) instead of a CodeBlock
 * expression. This is because the FFI function expects a pointer-sized `r_return` argument:
 *
 * ```
 * invoke(p_base, p_args, retPtr.%M, argCount)  // when needsPtrInInvoke = true
 * invoke(p_base, p_args, rReturnCodeBlock, argCount)  // when needsPtrInInvoke = false
 * ```
 *
 * ## needsPtrInInvoke flag
 *
 * When `true`: emit `retPtr.%M` directly in the invoke call (cinteropPtr extension).
 * This is needed for:
 * - CVar types (IntVar, LongVar, FloatVar, etc.) - need pointer to stack-allocated var
 * - Engine classes, builtins, collections - need pointer to allocated COpaquePointerVar
 *
 * When `false`: use `asCodeBlock` directly in the invoke call.
 * This is for:
 * - void/null - passes `null`
 * - bool - passes `retPtr` (the GdBool instance, not a pointer)
 * - enums, bitfields - passes `retPtr` (the LongVar, not a pointer)
 *
 * ## asCodeBlock field
 *
 * The CodeBlock expression that represents the return argument in the generated code.
 * For use in non-ptr positions (e.g., when the return needs reinterpret()).
 */
data class ReturnArgInfo(
    val asCodeBlock: CodeBlock,
    /**
     * When true: emit `retPtr.%M` directly in the invoke call.
     * When false: use `asCodeBlock` directly.
     */
    val needsPtrInInvoke: Boolean,
)

/**
 * Builds the r_return expression to pass to an FFI invoke call.
 *
 * ## Parameters
 * - [returnType]: The Godot return type string (e.g., "void", "int", "Sprite2D")
 * - [kotlinType]: The resolved Kotlin TypeName
 * - [forBuiltinInvoke]: When true, includes .reinterpret() for engine/builtin types (for
 *   BuiltinMethodImplGen's GDExtensionPtrBuiltInMethod.invoke). When false, uses simpler
 *   retPtr.%M form (for EngineMethodImplGen's methodBindPtrcallRaw).
 *
 * ## BuiltinMethodImplGen invoke signature
 * `GDExtensionPtrBuiltInMethod.invoke(p_base, p_args, r_return, argument_count)`
 * - r_return: COpaquePointer - the raw pointer to return buffer
 * - For engine/builtin types: pass retPtr.%M (pointer), then construct type via reinterpret()
 *   after the call completes
 *
 * ## EngineMethodImplGen methodBindPtrcallRaw signature
 * `ObjectBinding.methodBindPtrcallRaw(bind, p_object, p_args, r_ret)`
 * - r_ret: COpaquePointer? - just needs the pointer, no reinterpret needed
 * - For engine/builtin types: pass retPtr.%M (the pointer to COpaquePointerVar.value)
 *
 * ## Return type mapping
 * - `void`/`null` → needsPtrInInvoke=false, asCodeBlock="null"
 * - `bool` → needsPtrInInvoke=false, asCodeBlock="retPtr" (GdBool instance, not pointer)
 * - CVar types (Int, Long, Float, Double, etc.) → needsPtrInInvoke=true, asCodeBlock="retPtr.%M" (cinteropPtr)
 * - COPAQUE_POINTER, enums, bitfields, C_POINTER → needsPtrInInvoke=false, asCodeBlock="retPtr.%M" (cinteropPtr)
 * - Builtins, arrays, dicts, typed dicts, typed arrays → needsPtrInInvoke=false, asCodeBlock="retPtr.rawPtr"
 *   (retPtr is the constructed instance from [buildReturnAlloc]; its own rawPtr is already the
 *   correctly-sized destination — a struct for builtins, an already-constructed container for
 *   arrays/dicts — no reinterpret needed)
 * - Engine classes:
 *   - forBuiltinInvoke=true → needsPtrInInvoke=true, asCodeBlock="retPtr.%M.%M()" (cinteropPtr.reinterpret())
 *   - forBuiltinInvoke=false → needsPtrInInvoke=true, asCodeBlock="retPtr.%M" (cinteropPtr)
 * - Fallback → needsPtrInInvoke=false, asCodeBlock="retPtr"
 */
context(ctx: Context)
fun returnArgExpression(returnType: String?, kotlinType: TypeName, forBuiltinInvoke: Boolean = false): ReturnArgInfo {
    val cVarType = primitiveKotlinToCVar(kotlinType)

    // Builtin value types: retPtr is the constructed wrapper instance itself (buildReturnAlloc),
    // so its own rawPtr is already the correctly-sized/aligned destination for the raw struct bytes.
    // Excludes scalar builtins (int/float/bool/...) that already have a dedicated CVar mapping —
    // Godot's own builtin_classes list includes those alongside Vector2i/Color/etc.
    val isBuiltinReturn = returnType != null && cVarType == null && ctx.isBuiltin(returnType)

    // Array/Dictionary/TypedArray/TypedDictionary: same "already constructed instance" pattern as
    // isBuiltinReturn above (see buildReturnAlloc) — these lowercase/compound type strings never
    // satisfy ctx.isBuiltin's exact-name check, so they need their own explicit condition here.
    val isCollectionReturn = returnType != null && (
        returnType.startsWith("array") ||
            returnType.startsWith("dictionary") ||
            returnType.startsWith("typeddictionary") ||
            returnType.startsWith("typedarray")
        )

    // Engine classes: need raw pointer for the invoke call.
    // The type is constructed via reinterpret() after the call (BuiltinMethodImplGen path).
    val isEngineReturn = returnType != null && ctx.findEngineClass(returnType) != null

    // CVar types (IntVar, LongVar, etc.): need pointer to stack-allocated variable.
    val isCVar = cVarType != null

    return when {
        returnType == null || returnType == "void" ->
            ReturnArgInfo(CodeBlock.of("null"), needsPtrInInvoke = false)

        kotlinType == BOOLEAN ->
            // bool: passes GdBool instance directly (not pointer). Value read via readGdBool().
            ReturnArgInfo(CodeBlock.of("retPtr"), needsPtrInInvoke = false)

        // A value builtin's return buffer is already the destination pointer.
        returnType in VALUE_BUILTINS -> ReturnArgInfo(CodeBlock.of("retPtr"), needsPtrInInvoke = false)

        isBuiltinReturn -> ReturnArgInfo(CodeBlock.of("retPtr.rawPtr"), needsPtrInInvoke = false)

        isCollectionReturn -> ReturnArgInfo(CodeBlock.of("retPtr.rawPtr"), needsPtrInInvoke = false)

        isEngineReturn ->
            // Engine types: invoke needs retPtr.%M (the raw pointer).
            // asCodeBlock differs based on context:
            // - forBuiltinInvoke=true: include .reinterpret() for post-call type construction
            // - forBuiltinInvoke=false: just retPtr.%M for methodBindPtrcallRaw
            ReturnArgInfo(
                if (forBuiltinInvoke) {
                    CodeBlock.of("retPtr.%M.%M()", cinteropPtr, cinteropReinterpret)
                } else {
                    CodeBlock.of("retPtr.%M", cinteropPtr)
                },
                needsPtrInInvoke = true,
            )

        isCVar || kotlinType == COPAQUE_POINTER ||
            returnType.startsWith("enum::") ||
            returnType.startsWith("bitfield::") ||
            (kotlinType is ParameterizedTypeName && kotlinType.rawType == C_POINTER)
        -> ReturnArgInfo(CodeBlock.of("retPtr.%M", cinteropPtr), needsPtrInInvoke = false)

        else ->
            ReturnArgInfo(CodeBlock.of("retPtr"), needsPtrInInvoke = false)
    }
}
