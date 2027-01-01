package io.github.kingg22.godot.codegen.extensionapi.impl.knative.impl

import com.squareup.kotlinpoet.*
import io.github.kingg22.godot.codegen.extensionapi.Context
import io.github.kingg22.godot.codegen.types.NATIVE_POINTER_CLASS

class KNativeImplGen {
    // Field classification
    sealed interface FieldKind {
        /** Scalar C primitives: bool, int*, uint*, float, double, real_t, ObjectID */
        data class Primitive(val kotlinType: TypeName) : FieldKind

        /** Raw C pointer — maps to COpaquePointer */
        data object OpaquePointer : FieldKind

        /** `Object*` — a borrowed engine object, exposed as its wrapper or `null`. */
        data object ObjectPointer : FieldKind

        /**
         * Godot builtin class (RID, Vector2, Color, …).
         * [sizeBytes] is the builtin's physical size from extension_api.json.
         * [kotlinType] is the generated class ClassName.
         */
        data class Builtin(val kotlinType: TypeName, val sizeBytes: Int) : FieldKind

        /**
         * A builtin with a destructor, such as `StringName`: its bytes hold a reference, so it is read and written
         * as a copy that owns a reference of its own, never byte by byte.
         */
        data class OwningBuiltin(val kotlinType: TypeName, val sizeBytes: Int) : FieldKind

        /** Godot native struct (e.g. `ObjectID`). */
        data class NativeStruct(val kotlinType: TypeName, val sizeBytes: Int) : FieldKind

        /**
         * Godot enum (`enum::ClassName.EnumName`).
         * Stored as Long; read via the enum `fromValue()`.
         */
        data class GodotEnumKind(val kotlinType: TypeName) : FieldKind

        /**
         * Godot bitfield (`bitfield::ClassName.FlagName`).
         * Stored as Long; read as `EnumMask<T>(value)`.
         * Setter uses `.value` (EnumMask implements GodotEnum).
         */
        data class BitfieldKind(val innerType: TypeName, val maskType: TypeName) : FieldKind

        /** A C array of native structures inside the structure, exposed as a pointer to its first element. */
        data class StructArray(val arrayType: TypeName) : FieldKind

        /** Anything not yet implemented. */
        data object Unimplemented : FieldKind
    }

    private lateinit var implPackageRegistry: ImplementationPackageRegistry

    fun initialize(implementationPackageRegistry: ImplementationPackageRegistry) {
        this.implPackageRegistry = implementationPackageRegistry
    }

    /** A function of the runtime module, which the generated code reads memory with. */
    fun runtimeMember(name: String): MemberName = implPackageRegistry.memberNameForOrDefault(name)

    context(context: Context)
    fun generateOffsetGetter(kind: FieldKind, publicType: TypeName, offsetBytes: Int): FunSpec = when (kind) {
        // ── primitive scalar ──────────────────────────────────────────
        is FieldKind.Primitive -> {
            val fnName = primitiveGetterName(kind.kotlinType)
                ?: error("Missing primitive getter helper for $publicType")
            FunSpec
                .getterBuilder()
                .addStatement(
                    "return %M(storage, %L)",
                    implPackageRegistry.memberNameForOrDefault(fnName),
                    offsetBytes,
                )
                .build()
        }

        // ── raw pointer ───────────────────────────────────────────────
        FieldKind.OpaquePointer ->
            FunSpec
                .getterBuilder()
                .addStatement(
                    "return %M(storage, %L)",
                    implPackageRegistry.memberNameForOrDefault("getPointer"),
                    offsetBytes,
                )
                .build()

        // ── engine object — the canonical wrapper of the pointer ──────
        FieldKind.ObjectPointer ->
            FunSpec
                .getterBuilder()
                .addStatement(
                    "return %M(storage, %L)?.let { %M(it) }",
                    implPackageRegistry.memberNameForOrDefault("getPointerOrNull"),
                    offsetBytes,
                    implPackageRegistry.memberNameForOrDefault("wrapperOf"),
                )
                .build()

        // ── builtin class — memcpy into a fresh default instance ──────
        is FieldKind.Builtin if valueBuiltinName(kind.kotlinType) != null ->
            FunSpec
                .getterBuilder()
                .addStatement("return %T.readFrom(storage.%M(%L)!!)", kind.kotlinType, cinteropPointerPlus, offsetBytes)
                .build()

        is FieldKind.OwningBuiltin ->
            FunSpec
                .getterBuilder()
                .addComment("A copy, which the caller closes. The borrowed view of the field is never destroyed.")
                .addStatement(
                    "return %1T(from = %1T(rawPtr = storage.%2M(%3L)))",
                    kind.kotlinType,
                    cinteropPointerPlus,
                    offsetBytes,
                )
                .build()

        is FieldKind.Builtin ->
            FunSpec
                .getterBuilder()
                .addStatement("val result = %T()", kind.kotlinType)
                .addStatement(
                    "%M(storage, %L, result.rawPtr, %L)",
                    implPackageRegistry.memberNameForOrDefault("getBuiltin"),
                    offsetBytes,
                    kind.sizeBytes,
                )
                .addStatement("return result")
                .build()

        // ── native struct — a view of the memory inside this one ──────
        is FieldKind.NativeStruct ->
            FunSpec
                .getterBuilder()
                .addStatement(
                    "return %T(%T(pointer.address + %L))",
                    kind.kotlinType,
                    NATIVE_POINTER_CLASS,
                    offsetBytes,
                )
                .build()

        is FieldKind.StructArray ->
            FunSpec
                .getterBuilder()
                .addStatement("return %T(pointer.address + %L)", NATIVE_POINTER_CLASS, offsetBytes)
                .build()

        // ── enum — read a C int, convert via the enum fromValue() ────
        is FieldKind.GodotEnumKind -> {
            FunSpec
                .getterBuilder()
                .addStatement(
                    "return %T.fromValue(%M(storage, %L).toLong())",
                    kind.kotlinType,
                    implPackageRegistry.memberNameForOrDefault("getInt"),
                    offsetBytes,
                )
                .build()
        }

        // ── bitfield — read Long, wrap in EnumMask<T> ────────────────
        is FieldKind.BitfieldKind ->
            FunSpec
                .getterBuilder()
                .addStatement(
                    "return %T(%M(storage, %L))",
                    kind.maskType,
                    implPackageRegistry.memberNameForOrDefault("getLong"),
                    offsetBytes,
                )
                .build()

        FieldKind.Unimplemented -> error("Unimplemented field type getter: $publicType")
    }

    fun generateOffsetSetter(kind: FieldKind, publicType: TypeName, offsetBytes: Int): FunSpec = when (kind) {
        // ── primitive scalar ──────────────────────────────────────────
        is FieldKind.Primitive -> {
            val fnName = primitiveSetterName(kind.kotlinType)
                ?: error("Missing primitive setter helper for $publicType")
            FunSpec
                .setterBuilder()
                .addParameter("value", publicType)
                .addStatement(
                    "%M(storage, %L, value)",
                    implPackageRegistry.memberNameForOrDefault(fnName),
                    offsetBytes,
                )
                .build()
        }

        // ── raw pointer ───────────────────────────────────────────────
        FieldKind.OpaquePointer ->
            FunSpec
                .setterBuilder()
                .addParameter("value", publicType)
                .addStatement(
                    "%M(storage, %L, value)",
                    implPackageRegistry.memberNameForOrDefault("setPointer"),
                    offsetBytes,
                )
                .build()

        FieldKind.ObjectPointer ->
            FunSpec
                .setterBuilder()
                .addParameter("value", publicType)
                .addStatement(
                    "%M(storage, %L, value?.rawPtr)",
                    implPackageRegistry.memberNameForOrDefault("setPointer"),
                    offsetBytes,
                )
                .build()

        // ── builtin class — memcpy from value.rawPtr into struct ──────
        is FieldKind.Builtin if valueBuiltinName(kind.kotlinType) != null ->
            FunSpec
                .setterBuilder()
                .addParameter("value", publicType)
                .addStatement("value.writeTo(storage.%M(%L)!!)", cinteropPointerPlus, offsetBytes)
                .build()

        // The field takes the reference of a copy, and closing the copy releases what the field held before.
        is FieldKind.OwningBuiltin ->
            FunSpec
                .setterBuilder()
                .addParameter("value", publicType)
                .beginControlFlow("%T(from = value).use", kind.kotlinType)
                .addStatement(
                    "%M(storage, %L, it.rawPtr, %L)",
                    implPackageRegistry.memberNameForOrDefault("swapBuiltin"),
                    offsetBytes,
                    kind.sizeBytes,
                )
                .endControlFlow()
                .build()

        is FieldKind.Builtin ->
            FunSpec
                .setterBuilder()
                .addParameter("value", publicType)
                .addStatement(
                    "%M(storage, %L, value.rawPtr, %L)",
                    implPackageRegistry.memberNameForOrDefault("setBuiltin"),
                    offsetBytes,
                    kind.sizeBytes,
                )
                .build()

        // ── native struct — copy the bytes of the other view ──────
        is FieldKind.NativeStruct ->
            FunSpec
                .setterBuilder()
                .addParameter("value", publicType)
                .addStatement(
                    "%M(storage, %L, %M(value.pointer.address), %L)",
                    implPackageRegistry.memberNameForOrDefault("setBuiltin"),
                    offsetBytes,
                    implPackageRegistry.memberNameForOrDefault("bytesAt"),
                    kind.sizeBytes,
                )
                .build()

        is FieldKind.StructArray -> error("An array field has no setter: $publicType")

        // ── enum — a C int; the Long value of GodotEnum is narrowed ──
        is FieldKind.GodotEnumKind ->
            FunSpec
                .setterBuilder()
                .addParameter("value", publicType)
                .addStatement(
                    "%M(storage, %L, value.value.toInt())",
                    implPackageRegistry.memberNameForOrDefault("setInt"),
                    offsetBytes,
                )
                .build()

        // ── bitfield — Long, use .value ───────────────────────────────
        is FieldKind.BitfieldKind ->
            FunSpec
                .setterBuilder()
                .addParameter("value", publicType)
                .addStatement(
                    "%M(storage, %L, value.value)",
                    implPackageRegistry.memberNameForOrDefault("setLong"),
                    offsetBytes,
                )
                .build()

        FieldKind.Unimplemented -> error("Unimplemented field type setter: $publicType")
    }

    // Primitive name helpers
    private fun primitiveGetterName(kotlinType: TypeName): String? = when (kotlinType) {
        BOOLEAN -> "getBoolean"
        BYTE -> "getByte"
        U_BYTE -> "getUByte"
        SHORT -> "getShort"
        U_SHORT -> "getUShort"
        INT -> "getInt"
        U_INT -> "getUInt"
        LONG -> "getLong"
        U_LONG -> "getULong"
        FLOAT -> "getFloat"
        DOUBLE -> "getDouble"
        else -> null
    }

    private fun primitiveSetterName(kotlinType: TypeName): String? = when (kotlinType) {
        BOOLEAN -> "setBoolean"
        BYTE -> "setByte"
        U_BYTE -> "setUByte"
        SHORT -> "setShort"
        U_SHORT -> "setUShort"
        INT -> "setInt"
        U_INT -> "setUInt"
        LONG -> "setLong"
        U_LONG -> "setULong"
        FLOAT -> "setFloat"
        DOUBLE -> "setDouble"
        else -> null
    }
}
