package io.github.kingg22.godot.codegen.extensionapi.impl.knative.impl

import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.CodeBlock
import com.squareup.kotlinpoet.FunSpec
import com.squareup.kotlinpoet.KModifier
import com.squareup.kotlinpoet.ParameterizedTypeName.Companion.parameterizedBy
import com.squareup.kotlinpoet.PropertySpec
import com.squareup.kotlinpoet.TypeName
import io.github.kingg22.godot.codegen.extensionapi.Context
import io.github.kingg22.godot.codegen.models.extensionapi.domain.ResolvedBuiltinClass
import io.github.kingg22.godot.codegen.types.BYTE_VAR
import io.github.kingg22.godot.codegen.types.C_POINTER
import io.github.kingg22.godot.codegen.types.LONG_VAR
import io.github.kingg22.godot.codegen.types.cinteropPointed
import io.github.kingg22.godot.codegen.types.cinteropReinterpret
import io.github.kingg22.godot.codegen.types.cinteropValue

/** A 64-bit id, which is all the value holds: `bits` is the id itself. */
internal object SingleId : ValueStorage {
    context(context: Context)
    override fun properties(builtinClass: ResolvedBuiltinClass): List<PropertySpec> = emptyList()

    override fun delegation(godotName: String, argumentTypes: List<String>): CodeBlock? = when (argumentTypes) {
        emptyList<String>() -> CodeBlock.of("0L")
        listOf(godotName) -> CodeBlock.of("from.bits")
        else -> null
    }

    context(context: Context)
    override fun writer(body: BuiltinClassImplGen, builtinClass: ResolvedBuiltinClass): FunSpec = FunSpec
        .builder("writeTo")
        .addModifiers(KModifier.INTERNAL)
        .addKdoc("Writes this value into [target], which has the engine's layout for this type.")
        .addParameter("target", bytes)
        .addStatement("target.%M<%T>().%M.%M = bits", cinteropReinterpret, LONG_VAR, cinteropPointed, cinteropValue)
        .build()

    context(context: Context)
    override fun reader(body: BuiltinClassImplGen, builtinClass: ResolvedBuiltinClass): FunSpec {
        val type = context.classNameForOrDefault(builtinClass.name)
        return FunSpec
            .builder("readFrom")
            .addModifiers(KModifier.INTERNAL)
            .addKdoc("Copies a value out of [source], which has the engine's layout for this type.")
            .addParameter("source", bytes)
            .returns(type)
            .addStatement(
                "return %T(source.%M<%T>().%M.%M)",
                type,
                cinteropReinterpret,
                LONG_VAR,
                cinteropPointed,
                cinteropValue,
            )
            .build()
    }

    override val toSlot: CodeBlock = CodeBlock.of("return bits\n")
    override val toSlotKdoc: String = "This value as the 8 bytes the engine reads."

    override fun fromSlot(type: ClassName): CodeBlock = CodeBlock.of("return %T(slot)\n", type)

    private val bytes: TypeName = C_POINTER.parameterizedBy(BYTE_VAR)
}
