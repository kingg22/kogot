package io.github.kingg22.godot.codegen.extensionapi.impl.knative.generators

import com.squareup.kotlinpoet.*
import com.squareup.kotlinpoet.ParameterizedTypeName.Companion.parameterizedBy
import io.github.kingg22.godot.codegen.extensionapi.Context
import io.github.kingg22.godot.codegen.extensionapi.TypeResolver
import io.github.kingg22.godot.codegen.extensionapi.impl.knative.impl.KNativeImplGen
import io.github.kingg22.godot.codegen.extensionapi.impl.knative.impl.KNativeImplGen.FieldKind
import io.github.kingg22.godot.codegen.extensionapi.resolver.NativeStructureParser.NativeStructureField
import io.github.kingg22.godot.codegen.extensionapi.resolver.experimentalApiAnnotation
import io.github.kingg22.godot.codegen.impl.createFile
import io.github.kingg22.godot.codegen.impl.renameGodotClass
import io.github.kingg22.godot.codegen.impl.safeIdentifier
import io.github.kingg22.godot.codegen.impl.sanitizeTypeName
import io.github.kingg22.godot.codegen.models.extensionapi.domain.ResolvedNativeStructure
import io.github.kingg22.godot.codegen.models.extensioninterface.GDExtensionInterface
import io.github.kingg22.godot.codegen.types.BYTE_VAR
import io.github.kingg22.godot.codegen.types.COPAQUE_POINTER
import io.github.kingg22.godot.codegen.types.C_POINTER
import io.github.kingg22.godot.codegen.types.NATIVE_ARRAY_CLASS
import io.github.kingg22.godot.codegen.types.NATIVE_ELEMENT_POINTER
import io.github.kingg22.godot.codegen.types.NATIVE_POINTER_CLASS
import io.github.kingg22.godot.codegen.types.NATIVE_STRUCT
import io.github.kingg22.godot.codegen.types.NATIVE_STRUCT_TYPE
import io.github.kingg22.godot.codegen.utils.error
import io.github.kingg22.godot.codegen.utils.logger

private val primitiveKotlinTypes = setOf(BOOLEAN, BYTE, U_BYTE, SHORT, U_SHORT, INT, U_INT, LONG, U_LONG, FLOAT, DOUBLE)

class KNativeStructureGenerator(private val typeResolver: TypeResolver, private val bodyImpl: KNativeImplGen) {
    private val logger = logger()
    private data class FieldLayout(val name: String, val offset: Int, val size: Int, val align: Int)
    private data class StructLayout(val size: Int, val align: Int, val fields: List<FieldLayout>)

    context(context: Context, _: GDExtensionInterface?)
    fun generateFile(ns: ResolvedNativeStructure): FileSpec {
        val spec = generateSpec(ns)
        val packageName = context.packageForOrDefault(spec.name!!)
        return createFile(spec, spec.name!!, packageName) {
            val struct = ClassName(packageName, spec.name!!)
            addProperty(pointedProperty(ns, struct))
            addFunction(getOperator(ns, struct))
        }
    }

    /**
     * A value class over the address of the structure: a view of memory, with the size of the structure in its
     * companion, which is what the generic functions of `NativeStruct.kt` work with.
     */
    context(context: Context, _: GDExtensionInterface?)
    fun generateSpec(ns: ResolvedNativeStructure): TypeSpec {
        val fields = ns.fields
        val className = sanitizeTypeName(ns.name.renameGodotClass())
        val struct = ClassName(context.packageForOrDefault(className), className)
        val layout = calculateStructLayout(context, ns.name, fields)
        val pointerType = NATIVE_POINTER_CLASS.parameterizedBy(struct)

        return TypeSpec
            .classBuilder(className)
            .addModifiers(KModifier.VALUE)
            .experimentalApiAnnotation(ns.name)
            .addKdoc("View of the native structure `%L`: it reads and writes the memory [pointer] points at.", ns.name)
            .primaryConstructor(
                FunSpec
                    .constructorBuilder()
                    .addParameter("pointer", pointerType)
                    .build(),
            )
            .addSuperinterface(NATIVE_STRUCT)
            .addProperty(
                PropertySpec
                    .builder("pointer", pointerType, KModifier.OVERRIDE)
                    .initializer("pointer")
                    .build(),
            )
            .addProperty(
                PropertySpec
                    .builder("sizeBytes", INT, KModifier.OVERRIDE)
                    .getter(FunSpec.getterBuilder().addStatement("return Companion.sizeBytes").build())
                    .build(),
            )
            .addProperty(
                PropertySpec
                    .builder("storage", C_POINTER.parameterizedBy(BYTE_VAR), KModifier.INTERNAL)
                    .addAnnotation(ClassName("kotlin", "PublishedApi"))
                    .getter(
                        FunSpec
                            .getterBuilder()
                            .addModifiers(KModifier.INLINE)
                            .addStatement(
                                "return %M(pointer.address)",
                                bodyImpl.runtimeMember("bytesAt"),
                            )
                            .build(),
                    )
                    .build(),
            )
            .addProperties(fields.map { field -> generateField(field, layout) })
            .addType(
                TypeSpec
                    .companionObjectBuilder()
                    .addSuperinterface(NATIVE_STRUCT_TYPE.parameterizedBy(struct))
                    // A constant for the generated accessors: reading it through the interface costs a call.
                    .addProperty(
                        PropertySpec
                            .builder("SIZE_BYTES", INT, KModifier.CONST)
                            .initializer("%L", layout.size)
                            .build(),
                    )
                    .addProperty(
                        PropertySpec
                            .builder("sizeBytes", INT, KModifier.OVERRIDE)
                            .getter(FunSpec.getterBuilder().addStatement("return SIZE_BYTES").build())
                            .build(),
                    )
                    .addFunction(
                        FunSpec
                            .builder("wrap")
                            .addModifiers(KModifier.OVERRIDE)
                            .addParameter("pointer", pointerType)
                            .returns(struct)
                            .addStatement("return %T(pointer)", struct)
                            .build(),
                    )
                    .build(),
            )
            .build()
    }

    /** `pointer.pointed`, as for a cinterop pointer. */
    context(_: Context)
    private fun pointedProperty(ns: ResolvedNativeStructure, struct: ClassName): PropertySpec = PropertySpec
        .builder("pointed", struct)
        .receiver(NATIVE_POINTER_CLASS.parameterizedBy(struct))
        .experimentalApiAnnotation(ns.name)
        .addKdoc("The structure this points at. A NULL pointer throws.")
        .getter(
            FunSpec
                .getterBuilder()
                .addModifiers(KModifier.INLINE)
                .addStatement("return %T(%M(0, %T.SIZE_BYTES))", struct, NATIVE_ELEMENT_POINTER, struct)
                .build(),
        )
        .build()

    /** `array[index]`. It builds the value class directly, so it does not allocate as `NativeStructType.at` may. */
    context(_: Context)
    private fun getOperator(ns: ResolvedNativeStructure, struct: ClassName): FunSpec = FunSpec
        .builder("get")
        .addModifiers(KModifier.INLINE, KModifier.OPERATOR)
        .receiver(NATIVE_POINTER_CLASS.parameterizedBy(struct))
        .addParameter("index", INT)
        .returns(struct)
        .experimentalApiAnnotation(ns.name)
        .addKdoc("The structure [index] of the array this points at. As in C, nothing checks the bounds.")
        .addStatement("return %T(%M(index, %T.SIZE_BYTES))", struct, NATIVE_ELEMENT_POINTER, struct)
        .build()

    context(context: Context, _: GDExtensionInterface?)
    private fun generateField(field: NativeStructureField, layout: StructLayout): PropertySpec {
        // These are C declarations: `int` and `float` are 4 bytes here, not Godot's 8 byte int and float.
        val type = when (field.type) {
            "int" -> INT
            "float" -> FLOAT
            else -> typeResolver.resolve(field.type)
        }
        val resolvedType = if (field.arraySize != null) NATIVE_ARRAY_CLASS.parameterizedBy(type) else type
        val fieldLayout = layout.fields.first { it.name == field.name }

        val kind = classifyField(field, resolvedType, fieldLayout.size)
        val publicType = fieldPublicType(kind, resolvedType)
        val kotlinName = safeIdentifier(field.name)

        return PropertySpec
            .builder(kotlinName, publicType)
            .getter(bodyImpl.generateOffsetGetter(kind, publicType, fieldLayout.offset).inlinedFor(kind))
            .apply {
                // An array is part of the structure: its elements are written, it is not replaced.
                if (kind !is FieldKind.StructArray) {
                    mutable(true)
                    setter(bodyImpl.generateOffsetSetter(kind, publicType, fieldLayout.offset).inlinedFor(kind))
                }
                if (kotlinName != field.name) addKdoc("Original name: `%S`", field.name)

                if (field.arraySize != null) {
                    addKdoc("\n\nArray size: %L, type: `%T`", field.arraySize!!, type)
                } else {
                    addKdoc("\n\nOriginal type: `%S`", field.type)
                }

                addKdoc(
                    "\n\nLayout: offset=%L, size=%L, align=%L",
                    fieldLayout.offset,
                    fieldLayout.size,
                    fieldLayout.align,
                )

                if (kind is FieldKind.OwningBuiltin) {
                    addKdoc(
                        "\n\nReading it gives a copy to close. The field holds a reference: in a structure from " +
                            "`allocate`, assign an empty value before freeing it.",
                    )
                }

                if (field.defaultValue != null) {
                    addKdoc("\n\nDefault value: `%L`", field.defaultValue!!)
                }
            }
            .build()
    }

    // HELPERS
    // Only a primitive accessor can be inline: the others call functions that are not public.
    private fun FunSpec.inlinedFor(kind: FieldKind): FunSpec =
        if (kind is FieldKind.Primitive) toBuilder().addModifiers(KModifier.INLINE).build() else this

    context(ctx: Context, extensionInterface: GDExtensionInterface?)
    private fun isKnownNativeType(type: String): Boolean {
        // Tipos que sabemos que son seguros para CStructVar
        // (otros structs nativos que ya fueron generados)
        return ctx.nativeStructureTypes.contains(type) ||
            extensionInterface?.types?.any { it.name == type } == true ||
            extensionInterface?.interfaces?.any { it.name == type || it.legacyTypeName == type } == true
    }

    context(context: Context, _: GDExtensionInterface?)
    private fun classifyField(field: NativeStructureField, resolvedType: TypeName, fieldSizeBytes: Int): FieldKind {
        val clean = field.type.removePrefix("const ").trim()

        if (field.arraySize != null) {
            if (clean in context.nativeStructureTypes) return FieldKind.StructArray(resolvedType)
            logger.error { "Unsupported array of '$clean' in ${field.name}" }
            return FieldKind.Unimplemented
        }

        if (clean.replace(" ", "") == "Object*") return FieldKind.ObjectPointer

        // Raw pointer
        if (clean.endsWith("*")) return FieldKind.OpaquePointer

        // Enum / bitfield — check prefix on the raw type string
        if (clean.startsWith("enum::")) {
            return FieldKind.GodotEnumKind(resolvedType)
        }

        if (clean.startsWith("bitfield::")) {
            check(resolvedType is ParameterizedTypeName) {
                "Bitfield type must be parameterized of EnumMask: $resolvedType"
            }
            return FieldKind.BitfieldKind(innerType = resolvedType.rawType, maskType = resolvedType)
        }

        // Scalar C primitives
        if (resolvedType in primitiveKotlinTypes) return FieldKind.Primitive(resolvedType)

        // Godot builtin class — has a known layout size in extension_api.json
        if (context.model.builtins.firstOrNull { it.name == clean }?.hasDestructor == true) {
            return FieldKind.OwningBuiltin(resolvedType, fieldSizeBytes)
        }

        if (context.isBuiltin(clean)) {
            return FieldKind.Builtin(kotlinType = resolvedType, sizeBytes = fieldSizeBytes)
        }

        if (isKnownNativeType(clean)) return FieldKind.NativeStruct(resolvedType, fieldSizeBytes)

        logger.error { "Unknown native struct field type '$clean' in ${field.name}" }
        return FieldKind.Unimplemented
    }

    private fun calculateStructLayout(
        context: Context,
        structName: String,
        fields: List<NativeStructureField>,
    ): StructLayout {
        fun alignUp(value: Int, align: Int): Int {
            if (align <= 1) return value
            val rem = value % align
            return if (rem == 0) value else value + (align - rem)
        }

        fun pointerLayout(): Pair<Int, Int> = 8 to 8 // Kotlin/Native targets for Godot are 64-bit today.

        fun primitiveLayout(type: String): Pair<Int, Int>? = when (type) {
            "bool" -> 1 to 1
            "char" -> 1 to 1
            "int8_t" -> 1 to 1
            "uint8_t" -> 1 to 1
            "int16_t" -> 2 to 2
            "uint16_t" -> 2 to 2
            "short" -> 2 to 2
            "int32_t" -> 4 to 4
            "uint32_t" -> 4 to 4
            "int" -> 4 to 4
            "float" -> 4 to 4
            "int64_t" -> 8 to 8
            "uint64_t" -> 8 to 8
            "double" -> 8 to 8
            "real_t" -> if (context.isDoublePrecision) 8 to 8 else 4 to 4
            "ObjectID" -> 8 to 8
            else -> null
        }

        fun lookupLayout(type: String): Pair<Int, Int> {
            val clean = type.removePrefix("const ").trim()
            if (clean.endsWith("*")) return pointerLayout()

            primitiveLayout(clean)?.let { return it }

            // A C++ enum in these structures is an `int`; a `BitField<T>` holds an `int64_t`.
            if (clean.startsWith("enum::")) return 4 to 4
            if (clean.startsWith("bitfield::")) return 8 to 8

            // Builtins: exact name in extension_api.json (e.g. "Vector2", "RID", "StringName")
            // Alignment comes from the members, not from the size: a `Vector3` is 12 bytes aligned to 4.
            context.model.builtins.firstOrNull { it.name == clean }?.layout?.let { return it.size to it.align }

            // Nested native structures (value fields).
            context.model.nativeStructures.firstOrNull { it.name == clean }?.let { nested ->
                val nestedFields = nested.fields
                val nestedLayout = calculateStructLayout(context, nested.name, nestedFields)
                return nestedLayout.size to nestedLayout.align
            }

            // Fallback: treat as pointer to keep generator running (but warn loudly).
            logger.error { "Unknown native struct field type '$clean' in $structName; treating as pointer." }
            return pointerLayout()
        }

        var offset = 0
        var structAlign = 1
        val out = ArrayList<FieldLayout>(fields.size)

        for (f in fields) {
            val clean = f.type.removePrefix("const ").trim()
            val (elemSize, fieldAlign) = lookupLayout(clean)

            val fieldSize = if (f.arraySize != null) elemSize * f.arraySize!! else elemSize
            structAlign = maxOf(structAlign, fieldAlign)

            offset = alignUp(offset, fieldAlign)
            out += FieldLayout(name = f.name, offset = offset, size = fieldSize, align = fieldAlign)
            offset += fieldSize
        }

        val size = alignUp(offset, structAlign)
        return StructLayout(size = size, align = structAlign, fields = out)
    }

    // ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
    // Signatures — public property type visible to callers
    // ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━

    /** Returns the Kotlin [TypeName] that should appear in the property declaration. */
    context(context: Context)
    private fun fieldPublicType(kind: FieldKind, fallback: TypeName): TypeName = when (kind) {
        is FieldKind.Primitive -> kind.kotlinType
        is FieldKind.OpaquePointer -> COPAQUE_POINTER
        is FieldKind.ObjectPointer -> context.classNameForOrDefault("GodotObject").copy(nullable = true)
        is FieldKind.Builtin -> kind.kotlinType
        is FieldKind.OwningBuiltin -> kind.kotlinType
        is FieldKind.NativeStruct -> kind.kotlinType
        is FieldKind.StructArray -> kind.arrayType
        is FieldKind.GodotEnumKind -> kind.kotlinType
        is FieldKind.BitfieldKind -> kind.maskType
        FieldKind.Unimplemented -> fallback
    }
}
